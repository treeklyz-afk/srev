package com.idz

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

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
data class StreamFormatRow(
    val formatId: String, val ext: String, val label: String, val fps: Int, val sizeText: String,
    val acodec: String, val category: MediaTypeTag, val directUrl: String = "", val height: Int = 0
)
data class FetchedMediaBundle(
    val title: String, val uploader: String, val durationText: String,
    val thumbnailUrl: String, val sourceUrl: String, val formats: List<StreamFormatRow>
)

private enum class AppScreen(val label: String) { EXTRACT("Extract"), FORMATS("Formats"), QUALITY("Quality"), MANAGER("Downloads") }

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "Size unknown"
    val mb = bytes / 1024.0 / 1024.0
    return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb) else String.format(Locale.US, "%.1f KB", bytes / 1024.0)
}

internal object StorageHub {
    fun initIdzFolders(): Map<MediaTypeTag, File> {
        val root = File(android.os.Environment.getExternalStorageDirectory(), "Idz")
        val folders = mapOf(MediaTypeTag.VIDEO to File(root, "Video"), MediaTypeTag.AUDIO to File(root, "Audio"), MediaTypeTag.IMAGE to File(root, "Image"), MediaTypeTag.OTHER to File(root, "Files"))
        folders.values.forEach { it.mkdirs() }
        return folders
    }
    fun folderFor(tag: MediaTypeTag): File = initIdzFolders()[tag] ?: initIdzFolders()[MediaTypeTag.OTHER]!!
    fun refreshGallery(context: Context, file: File) = android.media.MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
}

private class DynamicMetadataController(private val context: Context) {
    @Volatile private var ready = false
    fun statusLine() = if (ready) "yt-dlp · Python · QuickJS · FFmpeg ready" else "Android media tools bundled"
    private fun initialize() {
        if (ready) return
        YoutubeDL.getInstance().init(context.applicationContext)
        FFmpeg.getInstance().init(context.applicationContext)
        ready = true
    }
    suspend fun inspectUrl(url: String, onLog: (String) -> Unit): Result<FetchedMediaBundle> = withContext(Dispatchers.IO) {
        try {
            val lower = url.lowercase(Locale.ROOT)
            if (lower.matches(Regex(".*\\.(jpg|jpeg|png|webp|gif)(\\?.*)?$"))) {
                val ext = lower.substringAfterLast('.').substringBefore('?')
                return@withContext Result.success(FetchedMediaBundle("Image_${System.currentTimeMillis()}", "Direct media", "Image", url, url, listOf(StreamFormatRow("img_direct", ext, "Original ${ext.uppercase()}", 0, "Original", "none", MediaTypeTag.IMAGE, url))))
            }
            initialize(); onLog("Reading media information and available formats…")
            val info = YoutubeDL.getInstance().getInfo(YoutubeDLRequest(url).addOption("--no-playlist"))
            val formats = info.formats.orEmpty().mapNotNull { f ->
                val id = f.formatId ?: return@mapNotNull null
                val ext = f.ext ?: "mp4"
                if (ext == "mhtml") return@mapNotNull null
                val vcodec = f.vcodec ?: "none"
                val acodec = f.acodec ?: "none"
                val category = when { vcodec == "none" && acodec != "none" -> MediaTypeTag.AUDIO; ext in listOf("jpg", "jpeg", "png", "webp") -> MediaTypeTag.IMAGE; vcodec != "none" -> MediaTypeTag.VIDEO; else -> MediaTypeTag.OTHER }
                val label = when (category) { MediaTypeTag.VIDEO -> if (f.height > 0) "${f.height}p ${ext.uppercase()}" else "Video ${ext.uppercase()}"; MediaTypeTag.AUDIO -> "${if (f.abr > 0) f.abr else 128} kbps ${ext.uppercase()}"; else -> ext.uppercase() }
                val size = if (f.fileSize > 0L) f.fileSize else f.fileSizeApproximate
                StreamFormatRow(id, ext, label, f.fps, if (size > 0L) formatBytes(size) else "Auto", acodec, category, f.url ?: "", f.height)
            }.sortedWith(compareBy<StreamFormatRow> { it.category.ordinal }.thenByDescending { it.height }.thenBy { it.label }).toMutableList()
            formats.add(StreamFormatRow("bestaudio", "mp3", "Best Audio · MP3", 0, "Auto", "mp3", MediaTypeTag.AUDIO))
            val duration = info.duration
            Result.success(FetchedMediaBundle(info.title ?: "IDZ Media", info.uploader ?: "Media source", if (duration > 0) "${duration / 60}m ${duration % 60}s" else "Duration unknown", info.thumbnail ?: "", url, formats))
        } catch (e: Exception) { Result.failure(e) }
    }
}

@Composable
fun NetScreen(hasStorageAccess: Boolean, onRequestStorageAccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember { DynamicMetadataController(context) }
    var screen by remember { mutableStateOf(AppScreen.EXTRACT) }
    var urlInput by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf(controller.statusLine()) }
    var extracting by remember { mutableStateOf(false) }
    var extractLog by remember { mutableStateOf("") }
    var bundle by remember { mutableStateOf<FetchedMediaBundle?>(null) }
    var filter by remember { mutableStateOf(MediaTypeTag.ALL) }
    var selectedFormat by remember { mutableStateOf<StreamFormatRow?>(null) }
    var jobs by remember { mutableStateOf(DownloadRepository.all(context)) }
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(hasStorageAccess) { if (hasStorageAccess) StorageHub.initIdzFolders() }
    LaunchedEffect(screen) { while (true) { jobs = DownloadRepository.all(context); delay(900) } }
    fun extract() {
        val clean = urlInput.trim()
        if (clean.isBlank()) { Toast.makeText(context, "Pehle media URL paste karein", Toast.LENGTH_SHORT).show(); return }
        scope.launch {
            extracting = true; bundle = null; extractLog = "Starting analysis…"
            val result = controller.inspectUrl(clean) { extractLog = it }
            extracting = false
            result.onSuccess { bundle = it; filter = MediaTypeTag.ALL; screen = AppScreen.FORMATS; statusText = controller.statusLine() }
                .onFailure { extractLog = "Analysis failed"; Toast.makeText(context, "Extract failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    fun addDownload(format: StreamFormatRow) {
        if (!hasStorageAccess) { onRequestStorageAccess(); Toast.makeText(context, "Storage permission allow karke dobara start karein", Toast.LENGTH_LONG).show(); return }
        val media = bundle ?: return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        val job = DownloadJob(title = media.title, formatLabel = format.label, category = format.category, sourceUrl = media.sourceUrl, formatId = format.formatId, extension = format.ext, audioCodec = format.acodec, directUrl = format.directUrl, height = format.height)
        DownloadRepository.enqueue(context, job)
        jobs = DownloadRepository.all(context); Toast.makeText(context, "Download added to manager", Toast.LENGTH_SHORT).show(); screen = AppScreen.MANAGER
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().background(IosBlack).statusBarsPadding(), containerColor = IosBlack,
        bottomBar = { NavigationBar(containerColor = IosCard, modifier = Modifier.navigationBarsPadding()) {
            AppScreen.entries.forEach { tab ->
                val icon = when (tab) { AppScreen.EXTRACT -> Icons.Rounded.Analytics; AppScreen.FORMATS -> Icons.Rounded.VideoLibrary; AppScreen.QUALITY -> Icons.Rounded.Download; AppScreen.MANAGER -> Icons.Rounded.QueuePlayNext }
                NavigationBarItem(selected = screen == tab, onClick = { screen = tab }, icon = { Icon(icon, contentDescription = null) }, label = { Text(tab.label, fontSize = 10.sp) })
            }
        } }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) { Text("IDZ Studio", color = IosTextPrimary, fontSize = 25.sp, fontWeight = FontWeight.Bold); Text(statusText, color = IosTextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (!hasStorageAccess) IconButton(onClick = onRequestStorageAccess) { Icon(Icons.Rounded.FolderOpen, contentDescription = "Allow storage access", tint = IosOrange) }
            }
            when (screen) {
                AppScreen.EXTRACT -> ExtractScreen(urlInput, { urlInput = it }, extracting, extractLog, bundle, hasStorageAccess, onRequestStorageAccess, { extract() })
                AppScreen.FORMATS -> FormatScreen(bundle, filter, { filter = it }, { format -> selectedFormat = format; screen = AppScreen.QUALITY }, { screen = AppScreen.EXTRACT })
                AppScreen.QUALITY -> QualityScreen(bundle, selectedFormat, { selectedFormat = it }, { selectedFormat?.let(::addDownload) }, { screen = AppScreen.FORMATS })
                AppScreen.MANAGER -> DownloadManagerScreen(jobs,
                    onPause = { DownloadRepository.pause(context, it); jobs = DownloadRepository.all(context) },
                    onResume = { DownloadRepository.resume(context, it); jobs = DownloadRepository.all(context) },
                    onCancel = { DownloadRepository.cancel(context, it); jobs = DownloadRepository.all(context) },
                    onRemove = { DownloadRepository.remove(context, it); jobs = DownloadRepository.all(context) })
            }
        }
    }
}

@Composable
private fun ExtractScreen(url: String, onUrl: (String) -> Unit, extracting: Boolean, log: String, bundle: FetchedMediaBundle?, hasStorageAccess: Boolean, requestStorage: () -> Unit, onExtract: () -> Unit) {
    val context = LocalContext.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(IosCard).border(1.dp, IosBorder, RoundedCornerShape(22.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Extract & analyze", color = IosTextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text("Paste a supported video, audio or image URL. IDZ inspects available formats before download.", color = IosTextSecondary, fontSize = 13.sp)
                OutlinedTextField(value = url, onValueChange = onUrl, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp), placeholder = { Text("Paste media URL", color = IosTextSecondary) }, leadingIcon = { Icon(Icons.Rounded.Link, null, tint = IosBlue) }, trailingIcon = {
                    IconButton(onClick = { val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.text?.toString(); if (!clip.isNullOrBlank()) onUrl(clip.trim()) }) { Icon(Icons.Rounded.ContentPaste, "Paste URL", tint = IosBlue) }
                }, colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = IosElevated, unfocusedContainerColor = IosElevated, focusedBorderColor = IosBlue, unfocusedBorderColor = Color.Transparent, focusedTextColor = IosTextPrimary, unfocusedTextColor = IosTextPrimary, cursorColor = IosBlue))
                Button(onClick = onExtract, enabled = !extracting, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = IosBlue)) { Icon(Icons.Rounded.Search, null); Spacer(Modifier.width(8.dp)); Text(if (extracting) "Analyzing…" else "Analyze media", fontWeight = FontWeight.SemiBold) }
            }
        }
        if (extracting) item { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(IosCard).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { LinearProgressIndicator(Modifier.fillMaxWidth(), color = IosBlue); Text(log.ifBlank { "Reading media information…" }, color = IosTextSecondary, fontSize = 12.sp) } }
        if (!hasStorageAccess) item { Surface(onClick = requestStorage, shape = RoundedCornerShape(18.dp), color = IosCard) { Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.FolderOpen, null, tint = IosOrange); Spacer(Modifier.width(10.dp)); Column { Text("Allow download storage", color = IosTextPrimary, fontWeight = FontWeight.SemiBold); Text("Needed to save media under Idz/", color = IosTextSecondary, fontSize = 12.sp) } } } }
        bundle?.let { media -> item { MediaSummary(media) } }
    }
}

@Composable
private fun MediaSummary(media: FetchedMediaBundle) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(IosCard).padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        if (media.thumbnailUrl.isNotBlank()) AsyncImage(model = media.thumbnailUrl, contentDescription = "Thumbnail", modifier = Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp)))
        Text(media.title, color = IosTextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("${media.uploader}  ·  ${media.durationText}", color = IosTextSecondary, fontSize = 13.sp)
        Text("${media.formats.size} formats available", color = IosGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FormatScreen(bundle: FetchedMediaBundle?, filter: MediaTypeTag, onFilter: (MediaTypeTag) -> Unit, onChoose: (StreamFormatRow) -> Unit, onBack: () -> Unit) {
    if (bundle == null) { EmptyScreen("No analyzed media yet", "Go to Extract and analyze a URL first.", onBack); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Choose a format", color = IosTextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold); Text(bundle.title, color = IosTextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        item { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { MediaTypeTag.entries.forEach { tag -> FilterChip(selected = filter == tag, onClick = { onFilter(tag) }, label = { Text(tag.name, fontSize = 11.sp) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = IosBlue, selectedLabelColor = Color.White, containerColor = IosCard, labelColor = IosTextSecondary), border = null) } } }
        val formats = if (filter == MediaTypeTag.ALL) bundle.formats else bundle.formats.filter { it.category == filter }
        items(formats, key = { "${it.formatId}_${it.ext}_${it.label}" }) { format -> FormatCard(format, onClick = { onChoose(format) }) }
    }
}

@Composable
private fun FormatCard(format: StreamFormatRow, onClick: () -> Unit) {
    val (icon, accent) = when (format.category) { MediaTypeTag.VIDEO -> Icons.Rounded.Videocam to IosBlue; MediaTypeTag.AUDIO -> Icons.Rounded.Audiotrack to IosOrange; MediaTypeTag.IMAGE -> Icons.Rounded.Image to IosGreen; else -> Icons.Rounded.InsertDriveFile to IosTextSecondary }
    Surface(onClick = onClick, shape = RoundedCornerShape(17.dp), color = IosCard) {
        Row(Modifier.fillMaxWidth().border(1.dp, IosBorder, RoundedCornerShape(17.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(IosElevated), contentAlignment = Alignment.Center) { Icon(icon, null, tint = accent) }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) { Text(format.label, color = IosTextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${format.ext.uppercase()}  ·  ${format.sizeText}${if (format.fps > 30) "  ·  ${format.fps} fps" else ""}", color = IosTextSecondary, fontSize = 12.sp) }
            Icon(Icons.Rounded.CheckCircle, "Choose format", tint = IosBlue, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun QualityScreen(bundle: FetchedMediaBundle?, chosen: StreamFormatRow?, onChooseQuality: (StreamFormatRow) -> Unit, onStart: () -> Unit, onBack: () -> Unit) {
    if (bundle == null || chosen == null) { EmptyScreen("Pick a format first", "Select one from the Formats screen to continue.", onBack); return }
    val videoQualities = bundle.formats.filter { it.category == chosen.category && it.height > 0 }.distinctBy { it.height }.sortedByDescending { it.height }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(IosCard).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("Download quality", color = IosTextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold); Text("${bundle.title}\n${chosen.label} · ${chosen.ext.uppercase()} · ${chosen.sizeText}", color = IosTextSecondary, fontSize = 13.sp) } }
        if (videoQualities.isNotEmpty()) {
            item { Text("Available video qualities", color = IosTextPrimary, fontWeight = FontWeight.SemiBold) }
            items(videoQualities, key = { "q${it.height}_${it.formatId}" }) { format ->
                val selected = chosen.formatId == format.formatId
                Surface(onClick = { onChooseQuality(format) }, shape = RoundedCornerShape(16.dp), color = if (selected) IosBlue.copy(alpha = .2f) else IosCard) {
                    Row(Modifier.fillMaxWidth().border(1.dp, if (selected) IosBlue else IosBorder, RoundedCornerShape(16.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { Column { Text("${format.height}p", color = IosTextPrimary, fontWeight = FontWeight.Bold); Text("${format.ext.uppercase()} · ${format.sizeText}", color = IosTextSecondary, fontSize = 12.sp) }; if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = IosBlue) }
                }
            }
        }
        item { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IosCard).padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { Text("Save location", color = IosTextPrimary, fontWeight = FontWeight.SemiBold); Text("Idz/${when (chosen.category) { MediaTypeTag.VIDEO -> "Video"; MediaTypeTag.AUDIO -> "Audio"; MediaTypeTag.IMAGE -> "Image"; else -> "Files"}}/", color = IosGreen, fontSize = 13.sp); Text("Downloads show a foreground notification and can resume from partial files.", color = IosTextSecondary, fontSize = 12.sp) } }
        item { Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = IosBlue)) { Icon(Icons.Rounded.Download, null); Spacer(Modifier.width(8.dp)); Text("Start download", fontWeight = FontWeight.Bold) } }
    }
}

@Composable
private fun DownloadManagerScreen(jobs: List<DownloadJob>, onPause: (String) -> Unit, onResume: (String) -> Unit, onCancel: (String) -> Unit, onRemove: (String) -> Unit) {
    if (jobs.isEmpty()) { EmptyScreen("No downloads yet", "Choose a format, review its quality, then start a download."); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item { Text("Download manager", color = IosTextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold); Text("Job state is saved on this device. Downloads continue after leaving or swiping away the app.", color = IosTextSecondary, fontSize = 12.sp) }
        items(jobs, key = { it.id }) { job ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IosCard).border(1.dp, IosBorder, RoundedCornerShape(18.dp)).padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(job.title, color = IosTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${job.formatLabel} · ${job.status}", color = when (job.status) { "Completed" -> IosGreen; "Failed" -> IosRed; "Downloading" -> IosBlue; else -> IosTextSecondary }, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    IconButton(onClick = { when (job.status) { "Downloading", "Queued" -> onPause(job.id); "Paused", "Failed" -> onResume(job.id); else -> onRemove(job.id) } }) { Icon(when (job.status) { "Downloading", "Queued" -> Icons.Rounded.Pause; "Paused", "Failed" -> Icons.Rounded.PlayArrow; else -> Icons.Rounded.Close }, contentDescription = "Pause, resume or remove", tint = IosBlue) }
                    if (job.status in listOf("Downloading", "Queued", "Paused")) IconButton(onClick = { onCancel(job.id) }) { Icon(Icons.Rounded.Close, "Cancel download", tint = IosRed) }
                }
                if (job.status in listOf("Downloading", "Paused", "Queued")) { LinearProgressIndicator(progress = { job.progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)), color = IosBlue, trackColor = IosElevated); Text(if (job.status == "Queued") "Waiting for worker…" else job.progressText, color = IosTextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (job.status == "Failed") Text(job.error, color = IosRed, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (job.status == "Completed") Text(job.savedPath.substringAfterLast('/'), color = IosGreen, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun EmptyScreen(title: String, message: String, onBack: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize().padding(26.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.Download, null, tint = IosBlue, modifier = Modifier.size(42.dp)); Spacer(Modifier.height(12.dp))
        Text(title, color = IosTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold); Text(message, color = IosTextSecondary, fontSize = 13.sp)
        if (onBack != null) TextButton(onClick = onBack) { Text("Back", color = IosBlue) }
    }
}
