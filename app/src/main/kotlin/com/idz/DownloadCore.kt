package com.idz

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.UUID

private const val JOB_PREFS = "idz_download_jobs"
private const val JOBS_KEY = "jobs"
private const val CHANNEL_ID = "idz_downloads"
private const val CHANNEL_NAME = "Downloads"
private const val NOTIFICATION_ID_BASE = 4100
internal const val EMBEDDED_YTDLP_VERSION = "2026.11.23"

internal object AdultAccess {
    private const val PREFS = "idz_privacy_settings"
    private const val CONSENT = "adult_access_consented"
    fun isGranted(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(CONSENT, false)
    fun setGranted(context: Context, granted: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(CONSENT, granted).putLong("adult_consent_updated_at", System.currentTimeMillis()).apply()
    }
    fun isAdultUrl(url: String): Boolean {
        val host = runCatching { Uri.parse(url).host?.lowercase(Locale.ROOT)?.trimEnd('.') }.getOrNull() ?: return false
        return host.matches(Regex("(?:(?:[a-z0-9-]+)\\.)*xnxx\\d*\\.com")) ||
            host.matches(Regex("(?:(?:[a-z0-9-]+)\\.)*xhamster\\d*\\.(?:com|one|desi)"))
    }
}

internal object MediaRuntime {
    @Volatile private var initialized = false

    fun displayedVersion(context: Context): String {
        val installed = YoutubeDL.version(context.applicationContext)
        return if (installed != null && compareTags(installed, EMBEDDED_YTDLP_VERSION) > 0) installed
        else EMBEDDED_YTDLP_VERSION
    }

    @Synchronized
    fun initialize(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        val savedVersion = YoutubeDL.version(appContext)
        val cachedBinary = File(
            appContext.noBackupFilesDir,
            "${YoutubeDL.baseName}/${YoutubeDL.ytdlpDirName}/${YoutubeDL.ytdlpBin}"
        )
        if (savedVersion.isNullOrBlank() || compareTags(savedVersion, EMBEDDED_YTDLP_VERSION) <= 0) {
            cachedBinary.delete()
        }
        YoutubeDL.getInstance().init(appContext)
        FFmpeg.getInstance().init(appContext)
        // The packaged script is usable offline; this best-effort update also refreshes existing installations.
        runCatching { YoutubeDL.getInstance().updateYoutubeDL(appContext, YoutubeDL.UpdateChannel.STABLE) }
        initialized = true
    }

    private fun compareTags(first: String, second: String): Int {
        val left = Regex("\\d+").findAll(first).map { it.value.toIntOrNull() ?: 0 }.toList()
        val right = Regex("\\d+").findAll(second).map { it.value.toIntOrNull() ?: 0 }.toList()
        for (index in 0 until maxOf(left.size, right.size)) {
            val comparison = (left.getOrElse(index) { 0 }).compareTo(right.getOrElse(index) { 0 })
            if (comparison != 0) return comparison
        }
        return 0
    }
}

/** Persisted download-engine preferences. Fragment parallelism applies to segmented HLS/DASH sources. */
internal object DownloadPreferences {
    private const val PREFS = "idz_download_settings"
    private const val MAX_FRAGMENTS = "max_fragments"
    private const val AUTO_DELETE_ADULT = "auto_delete_adult_after_24h"
    private const val SHOW_XHAMSTER_HOME = "show_xhamster_home_feed"
    fun maxFragments(context: Context): Int = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(MAX_FRAGMENTS, 8).coerceIn(1, 16)
    fun setMaxFragments(context: Context, value: Int) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(MAX_FRAGMENTS, value.coerceIn(1, 16)).apply()
    }
    fun autoDeleteAdultMedia(context: Context): Boolean = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(AUTO_DELETE_ADULT, true)
    fun setAutoDeleteAdultMedia(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(AUTO_DELETE_ADULT, enabled).apply()
    }
    fun showXhamsterHomeFeed(context: Context): Boolean = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(SHOW_XHAMSTER_HOME, false)
    fun setShowXhamsterHomeFeed(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(SHOW_XHAMSTER_HOME, enabled).apply()
    }
}

internal data class DownloadJob(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val formatLabel: String,
    val category: MediaTypeTag,
    val sourceUrl: String,
    val formatId: String,
    val extension: String,
    val audioCodec: String,
    val directUrl: String,
    val height: Int,
    val status: String = "Queued",
    val progress: Float = 0f,
    val progressText: String = "Waiting to start",
    val savedPath: String = "",
    val error: String = ""
)

internal object DownloadRepository {
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(JOB_PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun all(context: Context): List<DownloadJob> {
        val array = try { JSONArray(prefs(context).getString(JOBS_KEY, "[]")) } catch (_: Exception) { JSONArray() }
        return (0 until array.length()).mapNotNull { index ->
            try {
                val item = array.getJSONObject(index)
                DownloadJob(
                    id = item.getString("id"), title = item.getString("title"),
                    formatLabel = item.getString("formatLabel"),
                    category = runCatching { MediaTypeTag.valueOf(item.getString("category")) }.getOrDefault(MediaTypeTag.OTHER),
                    sourceUrl = item.getString("sourceUrl"), formatId = item.getString("formatId"),
                    extension = item.getString("extension"), audioCodec = item.optString("audioCodec"),
                    directUrl = item.optString("directUrl"), height = item.optInt("height"),
                    status = item.optString("status", "Queued"), progress = item.optDouble("progress", 0.0).toFloat(),
                    progressText = item.optString("progressText", "Waiting to start"),
                    savedPath = item.optString("savedPath"), error = item.optString("error")
                )
            } catch (_: Exception) { null }
        }.sortedByDescending { it.id }
    }

    fun get(context: Context, id: String): DownloadJob? = all(context).firstOrNull { it.id == id }

    @Synchronized
    fun put(context: Context, job: DownloadJob) {
        val current = all(context).filterNot { it.id == job.id }.toMutableList()
        current.add(job)
        val array = JSONArray()
        current.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id); put("title", item.title); put("formatLabel", item.formatLabel)
                put("category", item.category.name); put("sourceUrl", item.sourceUrl); put("formatId", item.formatId)
                put("extension", item.extension); put("audioCodec", item.audioCodec); put("directUrl", item.directUrl)
                put("height", item.height); put("status", item.status); put("progress", item.progress.toDouble())
                put("progressText", item.progressText); put("savedPath", item.savedPath); put("error", item.error)
            })
        }
        prefs(context).edit().putString(JOBS_KEY, array.toString()).apply()
    }

    fun update(context: Context, id: String, transform: (DownloadJob) -> DownloadJob) {
        val job = get(context, id) ?: return
        put(context, transform(job))
    }

    fun enqueue(context: Context, job: DownloadJob) {
        put(context, job.copy(status = "Queued", progressText = "Waiting to start", error = ""))
        val request = androidx.work.OneTimeWorkRequestBuilder<MediaDownloadWorker>()
            .setInputData(androidx.work.workDataOf(MediaDownloadWorker.KEY_JOB_ID to job.id))
            .addTag("idz_download_${job.id}")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName(job.id), androidx.work.ExistingWorkPolicy.REPLACE, request)
    }

    fun pause(context: Context, id: String) {
        update(context, id) { it.copy(status = "Paused", progressText = "Paused · partial file kept") }
        YoutubeDL.destroyProcessById(id)
        WorkManager.getInstance(context).cancelUniqueWork(workName(id))
    }

    fun resume(context: Context, id: String) {
        val job = get(context, id) ?: return
        enqueue(context, job.copy(status = "Queued", error = ""))
    }

    fun cancel(context: Context, id: String) {
        update(context, id) { it.copy(status = "Cancelled", progressText = "Cancelled", error = "") }
        YoutubeDL.destroyProcessById(id)
        WorkManager.getInstance(context).cancelUniqueWork(workName(id))
    }

    fun cancelAdultJobs(context: Context) {
        all(context).filter { AdultAccess.isAdultUrl(it.sourceUrl) && it.status in listOf("Queued", "Downloading", "Paused") }
            .forEach { cancel(context, it.id) }
    }

    fun remove(context: Context, id: String) {
        val job = get(context, id) ?: return
        if (job.status in listOf("Queued", "Downloading", "Pausing")) cancel(context, id)
        val remaining = all(context).filterNot { it.id == id }
        val array = JSONArray()
        remaining.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id); put("title", item.title); put("formatLabel", item.formatLabel)
                put("category", item.category.name); put("sourceUrl", item.sourceUrl); put("formatId", item.formatId)
                put("extension", item.extension); put("audioCodec", item.audioCodec); put("directUrl", item.directUrl)
                put("height", item.height); put("status", item.status); put("progress", item.progress.toDouble())
                put("progressText", item.progressText); put("savedPath", item.savedPath); put("error", item.error)
            })
        }
        prefs(context).edit().putString(JOBS_KEY, array.toString()).apply()
    }

    fun workName(id: String) = "idz_download_$id"
}

internal class MediaDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val jobId = inputData.getString(KEY_JOB_ID).orEmpty()
    private val appContext = context.applicationContext

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val job = DownloadRepository.get(appContext, jobId) ?: return@withContext Result.failure()
        val adultSource = AdultAccess.isAdultUrl(job.sourceUrl)
        if (adultSource && !AdultAccess.isGranted(appContext)) {
            DownloadRepository.update(appContext, jobId) { it.copy(status = "Failed", error = "Adult access consent is off", progressText = "Blocked by consent setting") }
            return@withContext Result.failure()
        }
        try {
            DownloadRepository.update(appContext, jobId) { it.copy(status = "Downloading", progressText = "Starting download", error = "") }
            setForeground(createForegroundInfo(job, "Starting download", 0))
            MediaRuntime.initialize(appContext)
            val folder = if (adultSource) StorageHub.adultFolder(appContext) else StorageHub.folderFor(job.category)
            val outputStem = if (adultSource) "media_${job.id.take(8)}" else "${safeFilename(job.title).take(32).ifBlank { "IDZ_Media" }}_${job.id.take(8)}_"
            val start = System.currentTimeMillis()
            if (job.category == MediaTypeTag.IMAGE && job.directUrl.isNotBlank()) {
                val target = File(folder, if (adultSource) "$outputStem.${job.extension}" else "${outputStem.removeSuffix("_")}.${job.extension}")
                val connection = java.net.URL(job.directUrl).openConnection()
                connection.connectTimeout = 20000; connection.readTimeout = 30000
                connection.getInputStream().use { input -> target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024); var count: Int; var total = 0L
                    while (input.read(buffer).also { count = it } >= 0) {
                        if (isStopped) throw InterruptedException("Download cancelled")
                        output.write(buffer, 0, count); total += count
                        DownloadRepository.update(appContext, jobId) { it.copy(progressText = "${total / 1024} KB") }
                    }
                } }
                if (!adultSource) StorageHub.refreshGallery(appContext, target)
                DownloadRepository.update(appContext, jobId) { it.copy(status = "Completed", progress = 1f, progressText = "Saved", savedPath = target.absolutePath) }
                return@withContext Result.success()
            }
            val template = if (adultSource) "${folder.absolutePath}/$outputStem.%(ext)s"
            else "${folder.absolutePath}/${outputStem}%(title).50s.%(ext)s"
            val request = YoutubeDLRequest(job.sourceUrl).addOption("--no-playlist").addOption("--newline").addOption("--continue")
                .addOption("--concurrent-fragments", DownloadPreferences.maxFragments(appContext).toString())
                .addOption("-o", template)
            when {
                job.formatId == "bestaudio" -> request.addOption("-x").addOption("--audio-format", "mp3").addOption("--audio-quality", "0")
                job.category == MediaTypeTag.VIDEO && job.audioCodec == "none" -> request.addOption("-f", "${job.formatId}+bestaudio/best").addOption("--merge-output-format", "mp4")
                else -> request.addOption("-f", job.formatId)
            }
            val response = YoutubeDL.getInstance().execute(request, jobId) { progress, eta, line ->
                val percent = progress.coerceIn(0f, 100f)
                val message = if (progress > 0f) "${percent.toInt()}% · ${eta}s remaining" else line.take(70)
                DownloadRepository.update(appContext, jobId) { it.copy(progress = percent / 100f, progressText = message) }
                setForegroundAsync(createForegroundInfo(job, message, percent.toInt()))
            }
            if (response.exitCode != 0) throw IllegalStateException(response.err.ifBlank { "yt-dlp exited with code ${response.exitCode}" })
            val saved = folder.listFiles()?.filter { it.name.startsWith(outputStem) && it.lastModified() >= start - 2000L && !it.name.endsWith(".part") }
                ?.maxByOrNull { it.lastModified() }
            if (saved == null) throw IllegalStateException("Download finished, but the saved file was not found")
            if (!adultSource) StorageHub.refreshGallery(appContext, saved)
            DownloadRepository.update(appContext, jobId) { it.copy(status = "Completed", progress = 1f, progressText = "Saved · ${saved.name}", savedPath = saved.absolutePath, error = "") }
            Result.success()
        } catch (e: Exception) {
            val current = DownloadRepository.get(appContext, jobId)
            if (current?.status == "Paused" || current?.status == "Cancelled" || isStopped) {
                if (current?.status != "Cancelled" && current?.status != "Queued" && current?.status != "Completed") DownloadRepository.update(appContext, jobId) { it.copy(status = "Paused", progressText = "Paused · partial file kept") }
                Result.success()
            } else {
                DownloadRepository.update(appContext, jobId) { it.copy(status = "Failed", error = e.message ?: "Download failed", progressText = "Failed") }
                Result.failure()
            }
        }
    }

    private fun createForegroundInfo(job: DownloadJob, message: String, percent: Int): ForegroundInfo {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW))
        }
        val notificationId = NOTIFICATION_ID_BASE + (job.id.hashCode().and(0x7fffffff) % 1000)
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(job.title.take(55))
            .setContentText(message)
            .setProgress(100, percent.coerceIn(0, 100), percent <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else ForegroundInfo(notificationId, notification)
    }

    private fun safeFilename(value: String) = value.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    companion object { const val KEY_JOB_ID = "job_id" }
}

internal class AdultMediaCleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            StorageHub.cleanExpiredAdultFiles(applicationContext)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "idz_adult_media_cleanup_24h"
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AdultMediaCleanupWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request
            )
        }
    }
}
