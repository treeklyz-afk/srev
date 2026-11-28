package com.idz

import android.content.ClipboardManager
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.Locale
import java.util.UUID

private val IosBlack = Color(0xFF000000)
private val IosCard = Color(0xFF1C1C1E)
private val IosElevated = Color(0xFF2C2C2E)
private val IosBorder = Color(0xFF38383A)
private val IosBlue = Color(0xFF0A84FF)
private val IosGreen = Color(0xFF30D158)
private val IosOrange = Color(0xFFFF9F0A)
private val IosRed = Color(0xFFFF453A)
private val IosTextPrimary = Color(0xFFFFFFFF)
private val IosTextSecondary = Color(0xFF8E8E93)

enum class MediaTypeTag { ALL, VIDEO, AUDIO, IMAGE, OTHER }

data class RepoLibMeta(
    val realName: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

data class LibDownloadDialogState(
    val visible: Boolean = false,
    val currentLibName: String = "",
    val currentFileName: String = "",
    val sizeText: String = "",
    val progressText: String = "Preparing..."
)

data class StreamFormatRow(
    val formatId: String,
    val ext: String,
    val label: String,
    val fps: Int,
    val sizeText: String,
    val acodec: String,
    val category: MediaTypeTag,
    val directUrl: String = ""
)

data class FetchedMediaBundle(
    val title: String,
    val uploader: String,
    val durationText: String,
    val thumbnailUrl: String,
    val sourceUrl: String,
    val formats: List<StreamFormatRow>
)

data class QueueTaskItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val formatLabel: String,
    val category: MediaTypeTag,
    val sourceUrl: String,
    val format: StreamFormatRow,
    val status: String = "Queued"
)

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "Unknown size"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb)
    else String.format(Locale.US, "%.1f KB", kb)
}

private object StorageHub {
    fun initIdzFolders(): Map<MediaTypeTag, File> {
        val root = File(Environment.getExternalStorageDirectory(), "Idz")
        val map = mapOf(
            MediaTypeTag.VIDEO to File(root, "Video"),
            MediaTypeTag.AUDIO to File(root, "Audio"),
            MediaTypeTag.IMAGE to File(root, "Image"),
            MediaTypeTag.OTHER to File(root, "Files")
        )
        map.values.forEach { if (!it.exists()) it.mkdirs() }
        return map
    }

    fun folderFor(tag: MediaTypeTag): File {
        val map = initIdzFolders()
        return map[tag] ?: map[MediaTypeTag.OTHER]!!
    }

    fun refreshGallery(context: Context, file: File) {
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
    }
}

private class DynamicMetadataController(private val context: Context) {
    private val http = OkHttpClient()
    private val nativeDir: String = context.applicationInfo.nativeLibraryDir
    private val libStore = File(context.filesDir, "idz_dynamic_libs").apply { if (!exists()) mkdirs() }

    private fun resolveLib(baseName: String): File? {
        val nativeSo = File(nativeDir, "lib$baseName.so")
        if (nativeSo.exists() && nativeSo.canExecute()) return nativeSo
        val localBin = File(libStore, baseName)
        if (localBin.exists() && localBin.length() > 10_000) return localBin
        return null
    }

    fun statusLine(): String {
        val yt = if (resolveLib("ytdlp") != null || resolveLib("yt-dlp") != null) "yt-dlp:OK" else "yt-dlp:NO"
        val ff = if (resolveLib("ffmpeg") != null) "FFmpeg:OK" else "FFmpeg:NO"
        val qj = if (resolveLib("qjs") != null) "QuickJS:OK" else "QuickJS:NO"
        return "$yt • $ff • $qj"
    }

    suspend fun fetchMetadataList(metadataUrl: String): List<RepoLibMeta> =
        withContext(Dispatchers.IO) {
            val fallback = listOf(
                RepoLibMeta("yt-dlp Engine", "yt-dlp", "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp", 0L)
            )
            try {
                val req = Request.Builder().url(metadataUrl).build()
                http.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext fallback
                    val json = JSONObject(res.body?.string().orEmpty())
                    val libsArr = json.optJSONArray("libs") ?: return@withContext fallback
                    val parsed = mutableListOf<RepoLibMeta>()
                    for (i in 0 until libsArr.length()) {
                        val obj = libsArr.getJSONObject(i)
                        val url = obj.optString("url")
                        if (url.isNotBlank()) {
                            parsed.add(
                                RepoLibMeta(
                                    realName = obj.optString("name", "Library ${i + 1}"),
                                    fileName = obj.optString("file", "lib_${i + 1}"),
                                    downloadUrl = url,
                                    sizeBytes = obj.optLong("sizeBytes", 0L)
                                )
                            )
                        }
                    }
                    if (parsed.isEmpty()) fallback else parsed
                }
            } catch (_: Exception) {
                fallback
            }
        }

    suspend fun downloadSingleLib(
        meta: RepoLibMeta,
        onDialogUpdate: (LibDownloadDialogState) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(meta.downloadUrl).build()
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext false
                val body = res.body ?: return@withContext false
                val totalBytes = if (meta.sizeBytes > 0L) meta.sizeBytes else body.contentLength()
                val readableSize = formatBytes(totalBytes)

                onDialogUpdate(
                    LibDownloadDialogState(
                        visible = true,
                        currentLibName = meta.realName,
                        currentFileName = meta.fileName,
                        sizeText = readableSize,
                        progressText = "Downloading ${meta.fileName}..."
                    )
                )

                val outFile = File(libStore, meta.fileName)
                val tmpFile = File(libStore, "${meta.fileName}.tmp")
                var downloaded = 0L
                val buf = ByteArray(8192)

                body.byteStream().use { inp ->
                    tmpFile.outputStream().use { out ->
                        var read: Int
                        while (inp.read(buf).also { read = it } != -1) {
                            out.write(buf, 0, read)
                            downloaded += read
                            if (downloaded % (256 * 1024) == 0L) {
                                onDialogUpdate(
                                    LibDownloadDialogState(
                                        visible = true,
                                        currentLibName = meta.realName,
                                        currentFileName = meta.fileName,
                                        sizeText = readableSize,
                                        progressText = "Received ${formatBytes(downloaded)}"
                                    )
                                )
                            }
                        }
                    }
                }

                if (outFile.exists()) outFile.delete()
                tmpFile.renameTo(outFile)
                outFile.setExecutable(true, false)

                onDialogUpdate(
                    LibDownloadDialogState(
                        visible = true,
                        currentLibName = meta.realName,
                        currentFileName = meta.fileName,
                        sizeText = formatBytes(outFile.length()),
                        progressText = "Completed (${formatBytes(outFile.length())})"
                    )
                )
                true
            }
        } catch (e: Exception) {
            onDialogUpdate(
                LibDownloadDialogState(
                    visible = true,
                    currentLibName = meta.realName,
                    currentFileName = meta.fileName,
                    sizeText = formatBytes(meta.sizeBytes),
                    progressText = "Error: ${e.message}"
                )
            )
            false
        }
    }

    private fun buildExecCommand(args: List<String>): List<String> {
        val ytFile = resolveLib("ytdlp") ?: resolveLib("yt-dlp")
            ?: throw IllegalStateException("yt-dlp binary missing.")
        val ffFile = resolveLib("ffmpeg")
        val qjFile = resolveLib("qjs")
        val cmd = mutableListOf(ytFile.absolutePath)
        if (ffFile != null) {
            cmd.add("--ffmpeg-location")
            cmd.add(ffFile.absolutePath)
        }
        if (qjFile != null) {
            cmd.add("--js-runtimes")
            cmd.add("quickjs:${qjFile.absolutePath}")
        }
        cmd.add("--no-check-certificates")
        cmd.addAll(args)
        return cmd
    }

    private fun applyEnv(pb: ProcessBuilder) {
        val env = pb.environment()
        env["LD_LIBRARY_PATH"] = "$nativeDir:${libStore.absolutePath}"
        env["HOME"] = context.filesDir.absolutePath
        env["TMPDIR"] = context.cacheDir.absolutePath
    }

    suspend fun inspectUrl(url: String, onLog: (String) -> Unit): Result<FetchedMediaBundle> =
        withContext(Dispatchers.IO) {
            try {
                val lower = url.lowercase(Locale.ROOT)
                if (lower.matches(Regex(".*\\.(jpg|jpeg|png|webp|gif)(\\?.*)?$"))) {
                    val ext = lower.substringAfterLast('.').substringBefore('?')
                    return@withContext Result.success(
                        FetchedMediaBundle(
                            title = "Image_${System.currentTimeMillis()}",
                            uploader = "Direct Media",
                            durationText = "Image",
                            thumbnailUrl = url,
                            sourceUrl = url,
                            formats = listOf(
                                StreamFormatRow("img_direct", ext, "Original ${ext.uppercase()}", 0, "Direct", "none", MediaTypeTag.IMAGE, url)
                            )
                        )
                    )
                }
                onLog("Extracting formats...")
                val pb = ProcessBuilder(buildExecCommand(listOf("-J", "--no-playlist", url)))
                applyEnv(pb)
                val proc = pb.start()
                val out = BufferedReader(InputStreamReader(proc.inputStream)).readText()
                val err = BufferedReader(InputStreamReader(proc.errorStream)).readText()
                val code = proc.waitFor()
                if (code != 0 || out.isBlank()) {
                    return@withContext Result.failure(Exception(err.ifBlank { "Exit $code" }))
                }
                val root = JSONObject(out)
                val title = root.optString("title", "IDZ_Media_${System.currentTimeMillis()}")
                val uploader = root.optString("uploader", "Social Source")
                val dur = root.optInt("duration", 0)
                val thumb = root.optString("thumbnail", "")
                val list = mutableListOf<StreamFormatRow>()
                val arr = root.optJSONArray("formats")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val f = arr.getJSONObject(i)
                        val ext = f.optString("ext", "mp4")
                        if (ext == "mhtml") continue
                        val fmtId = f.optString("format_id")
                        val vcodec = f.optString("vcodec", "none")
                        val acodec = f.optString("acodec", "none")
                        val height = f.optInt("height", 0)
                        val fps = f.optInt("fps", 0)
                        val bytes = f.optLong("filesize", f.optLong("filesize_approx", 0L))
                        val direct = f.optString("url", "")
                        val cat = when {
                            vcodec == "none" && acodec != "none" -> MediaTypeTag.AUDIO
                            ext in listOf("jpg", "jpeg", "png", "webp") -> MediaTypeTag.IMAGE
                            vcodec != "none" -> MediaTypeTag.VIDEO
                            else -> MediaTypeTag.OTHER
                        }
                        val label = when (cat) {
                            MediaTypeTag.VIDEO -> if (height > 0) "${height}p ${ext.uppercase()}" else ext.uppercase()
                            MediaTypeTag.AUDIO -> "${f.optInt("abr", 128)}kbps ${ext.uppercase()}"
                            else -> ext.uppercase()
                        }
                        val sizeStr = if (bytes > 0L) formatBytes(bytes) else "Auto"
                        list.add(StreamFormatRow(fmtId, ext, label, fps, sizeStr, acodec, cat, direct))
                    }
                }
                list.add(0, StreamFormatRow("bestaudio", "mp3", "Best Audio MP3", 0, "Auto", "mp3", MediaTypeTag.AUDIO))
                Result.success(
                    FetchedMediaBundle(
                        title = title,
                        uploader = uploader,
                        durationText = if (dur > 0) "${dur / 60}m ${dur % 60}s" else "Media",
                        thumbnailUrl = thumb,
                        sourceUrl = url,
                        formats = list.reversed()
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun runQueueItem(task: QueueTaskItem, onStatus: (String) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val outDir = StorageHub.folderFor(task.category)
                val safePrefix = task.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(45)
                if (task.category == MediaTypeTag.IMAGE && task.format.directUrl.isNotEmpty()) {
                    onStatus("Saving image...")
                    val target = File(outDir, "${safePrefix}.${task.format.ext}")
                    val req = Request.Builder().url(task.format.directUrl).build()
                    http.newCall(req).execute().use { res ->
                        res.body?.byteStream()?.use { inp ->
                            target.outputStream().use { out -> inp.copyTo(out) }
                        }
                    }
                    StorageHub.refreshGallery(context, target)
                    return@withContext Result.success(target)
                }
                val template = "${outDir.absolutePath}/%(title).60s_%(height)sp.%(ext)s"
                val args = mutableListOf<String>()
                when {
                    task.format.formatId == "bestaudio" -> args.addAll(listOf("-x", "--audio-format", "mp3", "--audio-quality", "0"))
                    task.category == MediaTypeTag.VIDEO && task.format.acodec == "none" ->
                        args.addAll(listOf("-f", "${task.format.formatId}+bestaudio/best", "--merge-output-format", "mp4"))
                    else -> args.addAll(listOf("-f", task.format.formatId))
                }
                args.addAll(listOf("--newline", "-o", template, task.sourceUrl))
                val pb = ProcessBuilder(buildExecCommand(args))
                pb.redirectErrorStream(true)
                applyEnv(pb)
                val proc = pb.start()
                val reader = BufferedReader(InputStreamReader(proc.inputStream))
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    line?.let {
                        if (it.contains("[download]") || it.contains("[Merger]") || it.contains("[ExtractAudio]")) {
                            onStatus(it.take(55))
                        }
                    }
                }
                val code = proc.waitFor()
                if (code == 0) {
                    val newest = outDir.listFiles()?.maxByOrNull { it.lastModified() }
                    if (newest != null) {
                        StorageHub.refreshGallery(context, newest)
                        Result.success(newest)
                    } else {
                        Result.failure(Exception("Saved in Idz/${outDir.name}"))
                    }
                } else {
                    Result.failure(Exception("Exit $code"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}

@Composable
fun NetScreen(
    hasStorageAccess: Boolean,
    onRequestStorageAccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember { DynamicMetadataController(context) }
    val repoMetaUrl = remember {
        "https://raw.githubusercontent.com/${BuildConfig.APPLICATION_ID}/main/metadata.json"
    }

    var urlInput by remember { mutableStateOf("") }
    var diagText by remember { mutableStateOf(controller.statusLine()) }
    var isExtracting by remember { mutableStateOf(false) }
    var extractLog by remember { mutableStateOf("") }
    var mediaBundle by remember { mutableStateOf<FetchedMediaBundle?>(null) }
    var selectedFilter by remember { mutableStateOf(MediaTypeTag.ALL) }
    var dialogState by remember { mutableStateOf(LibDownloadDialogState()) }
    val downloadQueue = remember { mutableStateListOf<QueueTaskItem>() }
    var queueRunning by remember { mutableStateOf(false) }

    LaunchedEffect(hasStorageAccess) {
        if (hasStorageAccess) StorageHub.initIdzFolders()
        diagText = controller.statusLine()
    }

    fun startMetadataDownloadFlow() {
        scope.launch {
            dialogState = LibDownloadDialogState(
                visible = true,
                currentLibName = "Reading metadata.json",
                currentFileName = "metadata.json",
                sizeText = "Checking...",
                progressText = "Fetching library metadata..."
            )
            val libs = controller.fetchMetadataList(repoMetaUrl)
            for (item in libs) {
                controller.downloadSingleLib(item) { updated -> dialogState = updated }
            }
            diagText = controller.statusLine()
            dialogState = dialogState.copy(visible = false)
        }
    }

    fun processQueueIfIdle() {
        if (queueRunning) return
        val nextIndex = downloadQueue.indexOfFirst { it.status == "Queued" }
        if (nextIndex == -1) return
        scope.launch {
            queueRunning = true
            var idx = downloadQueue.indexOfFirst { it.status == "Queued" }
            while (idx != -1) {
                val currentTask = downloadQueue[idx]
                downloadQueue[idx] = currentTask.copy(status = "Downloading...")
                val res = controller.runQueueItem(currentTask) { live ->
                    val liveIdx = downloadQueue.indexOfFirst { it.id == currentTask.id }
                    if (liveIdx != -1) downloadQueue[liveIdx] = downloadQueue[liveIdx].copy(status = live)
                }
                val finalIdx = downloadQueue.indexOfFirst { it.id == currentTask.id }
                if (finalIdx != -1) {
                    res.onSuccess { savedFile ->
                        downloadQueue[finalIdx] = downloadQueue[finalIdx].copy(status = "Done (${savedFile.name.take(22)})")
                    }.onFailure { err ->
                        downloadQueue[finalIdx] = downloadQueue[finalIdx].copy(status = "Failed: ${err.message}")
                    }
                }
                idx = downloadQueue.indexOfFirst { it.status == "Queued" }
            }
            queueRunning = false
        }
    }

    fun enqueueFormat(format: StreamFormatRow, title: String) {
        if (!hasStorageAccess) {
            onRequestStorageAccess()
            return
        }
        val bundle = mediaBundle ?: return
        downloadQueue.add(
            QueueTaskItem(
                title = title,
                formatLabel = format.label,
                category = format.category,
                sourceUrl = bundle.sourceUrl,
                format = format,
                status = "Queued"
            )
        )
        Toast.makeText(context, "Added ${format.label} to queue", Toast.LENGTH_SHORT).show()
        processQueueIfIdle()
    }

    fun runExtract() {
        val clean = urlInput.trim()
        if (clean.isEmpty()) {
            Toast.makeText(context, "Paste a URL first", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            isExtracting = true
            mediaBundle = null
            val res = controller.inspectUrl(clean) { extractLog = it }
            isExtracting = false
            res.onSuccess {
                mediaBundle = it
                selectedFilter = MediaTypeTag.ALL
            }.onFailure {
                Toast.makeText(context, "Extract failed: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    if (dialogState.visible) {
        AlertDialog(
            onDismissRequest = { },
            containerColor = IosCard,
            title = { Text("Downloading Library", color = IosTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Name: ${dialogState.currentLibName}", color = IosTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("File: ${dialogState.currentFileName}", color = IosTextSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Text("Size: ${dialogState.sizeText}", color = IosGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                        color = IosBlue,
                        trackColor = IosElevated
                    )
                    Text(dialogState.progressText, color = IosTextSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = {
                TextButton(onClick = { dialogState = dialogState.copy(visible = false) }) {
                    Text("Hide", color = IosBlue)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(IosBlack).statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("IDZ Studio", color = IosTextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (hasStorageAccess) Icons.Rounded.CheckCircle else Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = if (hasStorageAccess) IosGreen else IosOrange,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(diagText, color = IosTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(onClick = { startMetadataDownloadFlow() }, shape = RoundedCornerShape(14.dp), color = IosElevated) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = "Meta Libs", tint = IosBlue, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Meta Libs", color = IosBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (!hasStorageAccess) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IosCard)
                        .border(1.dp, IosOrange.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = IosOrange, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Storage Access Needed", color = IosTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Creates Idz/Video, Audio, Image & Files", color = IosTextSecondary, fontSize = 12.sp)
                    }
                    Button(
                        onClick = onRequestStorageAccess,
                        colors = ButtonDefaults.buttonColors(containerColor = IosOrange),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Allow", color = IosBlack, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(IosCard)
                    .border(1.dp, IosBorder, RoundedCornerShape(22.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("Paste video, audio, or image URL", color = IosTextSecondary, fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, tint = IosBlue) },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = cm.primaryClip?.getItemAt(0)?.text?.toString()
                                if (!clip.isNullOrBlank()) urlInput = clip.trim()
                            }
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", tint = IosBlue)
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = IosElevated,
                        unfocusedContainerColor = IosElevated,
                        focusedBorderColor = IosBlue,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = IosTextPrimary,
                        unfocusedTextColor = IosTextPrimary,
                        cursorColor = IosBlue
                    )
                )
                Button(
                    onClick = { runExtract() },
                    enabled = !isExtracting,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IosBlue)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = IosTextPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Extract All Formats", color = IosTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (isExtracting) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IosCard)
                        .border(1.dp, IosBorder, RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)), color = IosBlue, trackColor = IosElevated)
                    Text(extractLog.ifEmpty { "Extracting..." }, color = IosTextSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        if (downloadQueue.isNotEmpty()) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.QueuePlayNext, contentDescription = null, tint = IosBlue, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("DOWNLOAD QUEUE (${downloadQueue.size})", color = IosTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { downloadQueue.clear() }) {
                        Text("Clear", color = IosRed, fontSize = 12.sp)
                    }
                }
            }
            items(downloadQueue, key = { it.id }) { qTask ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(IosCard)
                        .border(1.dp, IosBorder, RoundedCornerShape(16.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${qTask.formatLabel} • ${qTask.title}", color = IosTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(qTask.status, color = if (qTask.status.startsWith("Done")) IosGreen else IosTextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        mediaBundle?.let { bundle ->
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(IosCard)
                        .border(1.dp, IosBorder, RoundedCornerShape(22.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (bundle.thumbnailUrl.isNotEmpty()) {
                        AsyncImage(
                            model = bundle.thumbnailUrl,
                            contentDescription = bundle.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(16.dp)).background(IosElevated)
                        )
                    }
                    Text(bundle.title, color = IosTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${bundle.uploader} • ${bundle.durationText}", color = IosTextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (bundle.thumbnailUrl.isNotEmpty()) {
                            Surface(
                                onClick = {
                                    enqueueFormat(
                                        StreamFormatRow("thumb_jpg", "jpg", "Thumbnail", 0, "HD", "none", MediaTypeTag.IMAGE, bundle.thumbnailUrl),
                                        "${bundle.title}_thumb"
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = IosElevated
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, tint = IosGreen, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Thumbnail", color = IosGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MediaTypeTag.entries) { tag ->
                        val active = selectedFilter == tag
                        FilterChip(
                            selected = active,
                            onClick = { selectedFilter = tag },
                            label = { Text(tag.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = IosCard,
                                labelColor = IosTextSecondary,
                                selectedContainerColor = IosBlue,
                                selectedLabelColor = IosTextPrimary
                            ),
                            border = null
                        )
                    }
                }
            }

            val visibleFormats = if (selectedFilter == MediaTypeTag.ALL) bundle.formats else bundle.formats.filter { it.category == selectedFilter }
            items(visibleFormats, key = { "${it.formatId}_${it.label}_${it.sizeText}" }) { fmt ->
                val icon = when (fmt.category) {
                    MediaTypeTag.VIDEO -> Icons.Rounded.Videocam
                    MediaTypeTag.AUDIO -> Icons.Rounded.Audiotrack
                    MediaTypeTag.IMAGE -> Icons.Rounded.Image
                    else -> Icons.Rounded.InsertDriveFile
                }
                val accent = when (fmt.category) {
                    MediaTypeTag.VIDEO -> IosBlue
                    MediaTypeTag.AUDIO -> IosOrange
                    MediaTypeTag.IMAGE -> IosGreen
                    else -> IosTextSecondary
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IosCard)
                        .border(1.dp, IosBorder, RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(IosElevated), contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val fpsPart = if (fmt.fps > 30) " ${fmt.fps}fps" else ""
                        Text("${fmt.label}$fpsPart", color = IosTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${fmt.ext.uppercase()} • ${fmt.sizeText}", color = IosTextSecondary, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(onClick = { enqueueFormat(fmt, bundle.title) }, shape = RoundedCornerShape(12.dp), color = IosBlue) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Download, contentDescription = "Queue", tint = IosTextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Queue", color = IosTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
