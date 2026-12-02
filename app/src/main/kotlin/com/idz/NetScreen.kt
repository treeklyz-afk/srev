package com.idz

import android.app.Activity
import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.viewinterop.AndroidView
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
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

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

private data class HomeVideo(
    val title: String,
    val uploader: String,
    val url: String,
    val thumbnail: String,
    val durationSeconds: Int
)

private data class ActivePlayback(val title: String, val url: String, val headers: Map<String, String>)

private enum class AppScreen(val label: String) { HOME("Home"), EXTRACT("Extract"), FORMATS("Formats"), QUALITY("Quality"), MANAGER("Downloads"), ADULT("Adult"), SETTINGS("Settings") }

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "Size unknown"
    val mb = bytes / 1024.0 / 1024.0
    return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb) else String.format(Locale.US, "%.1f KB", bytes / 1024.0)
}

internal object StorageHub {
    private fun adultFolderPath() = File(android.os.Environment.getExternalStorageDirectory(), ".xoo")

    fun initIdzFolders(): Map<MediaTypeTag, File> {
        val root = File(android.os.Environment.getExternalStorageDirectory(), "Idz")
        val folders = mapOf(MediaTypeTag.VIDEO to File(root, "Video"), MediaTypeTag.AUDIO to File(root, "Audio"), MediaTypeTag.IMAGE to File(root, "Image"), MediaTypeTag.OTHER to File(root, "Files"))
        folders.values.forEach { it.mkdirs() }
        return folders
    }
    fun folderFor(tag: MediaTypeTag): File = initIdzFolders()[tag] ?: initIdzFolders()[MediaTypeTag.OTHER]!!
    fun refreshGallery(context: Context, file: File) = android.media.MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
    fun adultFolder(context: Context): File {
        val folder = adultFolderPath()
        folder.mkdirs()
        runCatching { File(folder, ".nomedia").createNewFile() }
        cleanExpiredAdultFiles(context)
        return folder
    }
    fun cleanExpiredAdultFiles(context: Context): Int {
        if (!DownloadPreferences.autoDeleteAdultMedia(context)) return 0
        val folder = adultFolderPath()
        if (!folder.isDirectory) return 0
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        return folder.listFiles().orEmpty().filter { it.isFile && it.name != ".nomedia" && it.lastModified() in 1 until cutoff }
            .count { it.delete() }
    }
    fun offlineMediaFiles(context: Context): List<File> {
        val mediaExtensions = setOf("mp4", "m4v", "mkv", "webm", "mov", "3gp", "ts", "mp3", "m4a", "aac", "opus", "ogg", "wav", "jpg", "jpeg", "png", "webp", "gif")
        cleanExpiredAdultFiles(context)
        val folders = initIdzFolders().values.toMutableList()
        if (adultFolderPath().isDirectory) folders.add(adultFolderPath())
        return folders.flatMap { folder ->
            folder.listFiles().orEmpty().filter { it.isFile && it.extension.lowercase(Locale.ROOT) in mediaExtensions }
        }.sortedByDescending { it.lastModified() }
    }
}

private class DynamicMetadataController(private val context: Context) {
    fun statusLine() = "yt-dlp ${MediaRuntime.displayedVersion(context)} · Python · QuickJS · FFmpeg"
    private fun initialize() = MediaRuntime.initialize(context)
    suspend fun inspectUrl(url: String, onLog: (String) -> Unit): Result<FetchedMediaBundle> = withContext(Dispatchers.IO) {
        try {
            val lower = url.lowercase(Locale.ROOT)
            if (lower.matches(Regex(".*\\.(jpg|jpeg|png|webp|gif)(\\?.*)?$"))) {
                val ext = lower.substringAfterLast('.').substringBefore('?')
                return@withContext Result.success(FetchedMediaBundle("Image_${System.currentTimeMillis()}", "Direct media", "Image", url, url, listOf(StreamFormatRow("img_direct", ext, "Original ${ext.uppercase()}", 0, "Original", "none", MediaTypeTag.IMAGE, url))))
            }
            onLog("Checking yt-dlp update and analyzing media…")
            initialize()
            // XNXX/xHamster direct links use yt-dlp's built-in extractors; no unofficial scraper/API client is embedded.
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

@OptIn(UnstableApi::class)
@Composable
fun NetScreen(hasStorageAccess: Boolean, onRequestStorageAccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember { DynamicMetadataController(context) }
    var screen by remember { mutableStateOf(AppScreen.HOME) }
    var adultConsent by remember { mutableStateOf(AdultAccess.isGranted(context)) }
    var urlInput by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf(controller.statusLine()) }
    var extracting by remember { mutableStateOf(false) }
    var extractLog by remember { mutableStateOf("") }
    var bundle by remember { mutableStateOf<FetchedMediaBundle?>(null) }
    var filter by remember { mutableStateOf(MediaTypeTag.ALL) }
    var selectedFormat by remember { mutableStateOf<StreamFormatRow?>(null) }
    var jobs by remember { mutableStateOf(DownloadRepository.all(context)) }
    var homeQuery by remember { mutableStateOf("popular videos") }
    var homeVideos by remember { mutableStateOf(emptyList<HomeVideo>()) }
    var homeLoading by remember { mutableStateOf(false) }
    var homeMessage by remember { mutableStateOf("Loading videos from YouTube search…") }
    var activePlayback by remember { mutableStateOf<ActivePlayback?>(null) }
    var showXhamsterHomeFeed by remember { mutableStateOf(AdultAccess.isGranted(context) && DownloadPreferences.showXhamsterHomeFeed(context)) }
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(hasStorageAccess) {
        if (hasStorageAccess) {
            StorageHub.initIdzFolders()
            withContext(Dispatchers.IO) { StorageHub.cleanExpiredAdultFiles(context) }
        }
    }
    LaunchedEffect(screen) { while (true) { jobs = DownloadRepository.all(context); delay(900) } }
    fun extract() {
        val clean = urlInput.trim()
        if (clean.isBlank()) { Toast.makeText(context, "Pehle media URL paste karein", Toast.LENGTH_SHORT).show(); return }
        if (AdultAccess.isAdultUrl(clean) && !adultConsent) {
            screen = AppScreen.ADULT
            Toast.makeText(context, "Adult link analyze karne se pehle Settings/Adult consent allow karein", Toast.LENGTH_LONG).show()
            return
        }
        scope.launch {
            extracting = true; bundle = null; extractLog = "Starting analysis…"
            val result = controller.inspectUrl(clean) { extractLog = it }
            extracting = false
            result.onSuccess { bundle = it; filter = MediaTypeTag.ALL; screen = AppScreen.FORMATS; statusText = controller.statusLine() }
                .onFailure { extractLog = "Analysis failed"; Toast.makeText(context, "Extract failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    fun searchHome(rawQuery: String = homeQuery) {
        val query = rawQuery.trim()
        if (query.isBlank()) return
        homeQuery = query
        if (query.startsWith("http://", true) || query.startsWith("https://", true)) {
            if (AdultAccess.isAdultUrl(query) && !adultConsent) {
                screen = AppScreen.ADULT
                Toast.makeText(context, "Adult URL use karne se pehle consent enable karein", Toast.LENGTH_LONG).show()
                return
            }
            scope.launch {
                homeLoading = true
                homeMessage = "Checking this link with yt-dlp…"
                val result = controller.inspectUrl(query) { homeMessage = it }
                homeLoading = false
                result.onSuccess { media ->
                    homeVideos = listOf(HomeVideo(media.title, media.uploader, media.sourceUrl, media.thumbnailUrl, 0))
                    homeMessage = "Link supported. Tap its card to try in-app playback."
                }.onFailure { error -> homeMessage = "yt-dlp couldn't extract this link: ${error.message ?: "unsupported or unavailable"}" }
            }
            return
        }
        scope.launch {
            homeLoading = true
            homeMessage = "Searching YouTube with yt-dlp…"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    MediaRuntime.initialize(context)
                    val request = YoutubeDLRequest("ytsearch12:$query")
                        .addOption("--flat-playlist").addOption("--dump-json")
                        .addOption("--skip-download").addOption("--no-warnings")
                    val response = YoutubeDL.getInstance().execute(request)
                    if (response.exitCode != 0) error(response.err.ifBlank { "yt-dlp exited with code ${response.exitCode}" })
                    response.out.lineSequence().mapNotNull { line -> runCatching {
                        val item = org.json.JSONObject(line)
                        val id = item.optString("id")
                        val url = item.optString("webpage_url").ifBlank {
                            item.optString("url").let { candidate ->
                                if (candidate.startsWith("http")) candidate else if (id.isNotBlank()) "https://www.youtube.com/watch?v=$id" else ""
                            }
                        }
                        if (url.isBlank()) return@runCatching null
                        val thumbs = item.optJSONArray("thumbnails")
                        val thumb = item.optString("thumbnail").ifBlank {
                            thumbs?.let { values -> if (values.length() > 0) values.optJSONObject(values.length() - 1)?.optString("url").orEmpty() else "" }.orEmpty()
                        }
                        HomeVideo(item.optString("title").ifBlank { "Untitled video" }, item.optString("uploader").ifBlank { item.optString("channel", "YouTube") }, url, thumb, item.optDouble("duration", 0.0).toInt().coerceAtLeast(0))
                    }.getOrNull() }.toList()
                }
            }
            homeLoading = false
            result.onSuccess { videos ->
                homeVideos = videos
                homeMessage = if (videos.isEmpty()) "No videos found. Try another search or paste a supported video link." else "${videos.size} results · tap a card to play"
            }.onFailure { error ->
                homeMessage = "Search failed: ${error.message ?: "check internet or try a video link"}"
                Toast.makeText(context, homeMessage, Toast.LENGTH_LONG).show()
            }
        }
    }
    fun playHomeVideo(video: HomeVideo) {
        if (AdultAccess.isAdultUrl(video.url) && !adultConsent) {
            screen = AppScreen.ADULT
            Toast.makeText(context, "Adult playback se pehle consent enable karein", Toast.LENGTH_LONG).show()
            return
        }
        scope.launch {
            homeMessage = "Preparing playable stream with yt-dlp…"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    MediaRuntime.initialize(context)
                    val info = YoutubeDL.getInstance().getInfo(YoutubeDLRequest(video.url).addOption("--no-playlist"))
                    val playable = info.formats.orEmpty()
                        .filter { !it.url.isNullOrBlank() && it.vcodec != "none" && it.acodec != "none" }
                        .maxByOrNull { it.height }
                        ?: error("This source has no single audio+video stream supported by the in-app player")
                    ActivePlayback(video.title, playable.url!!, playable.httpHeaders ?: info.httpHeaders.orEmpty())
                }
            }
            result.onSuccess { activePlayback = it; homeMessage = "Playing ${video.title}" }
                .onFailure { error ->
                    homeMessage = "Playback unavailable: ${error.message ?: "unsupported stream"}"
                    Toast.makeText(context, homeMessage, Toast.LENGTH_LONG).show()
                }
        }
    }
    LaunchedEffect(Unit) { searchHome("popular videos") }
    fun addDownload(format: StreamFormatRow) {
        if (!hasStorageAccess) { onRequestStorageAccess(); Toast.makeText(context, "Storage permission allow karke dobara start karein", Toast.LENGTH_LONG).show(); return }
        val media = bundle ?: return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        val job = DownloadJob(title = media.title, formatLabel = format.label, category = format.category, sourceUrl = media.sourceUrl, formatId = format.formatId, extension = format.ext, audioCodec = format.acodec, directUrl = format.directUrl, height = format.height)
        DownloadRepository.enqueue(context, job)
        jobs = DownloadRepository.all(context); Toast.makeText(context, "Download added to manager", Toast.LENGTH_SHORT).show(); screen = AppScreen.MANAGER
    }
    fun openProvider(url: String) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (_: Exception) { Toast.makeText(context, "Browser app nahi mila", Toast.LENGTH_SHORT).show() }
    }
    fun openXhamsterActivity() {
        if (!adultConsent || !showXhamsterHomeFeed) {
            Toast.makeText(context, "Adult consent aur Home feed setting pehle enable karein", Toast.LENGTH_LONG).show()
            return
        }
        runCatching { context.startActivity(Intent(context, XHamsterActivity::class.java)) }
            .onFailure { Toast.makeText(context, "xHamster page open nahi hua", Toast.LENGTH_SHORT).show() }
    }
    fun openOfflineFile(file: File) {
        if (!file.isFile) { Toast.makeText(context, "Offline file ab available nahi hai", Toast.LENGTH_SHORT).show(); return }
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val mime = when (file.extension.lowercase(Locale.ROOT)) {
                "mp3", "m4a", "aac", "opus", "ogg", "wav" -> "audio/*"
                "jpg", "jpeg", "png", "webp", "gif" -> "image/*"
                else -> "video/*"
            }
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (_: Exception) { Toast.makeText(context, "Compatible offline player nahi mila", Toast.LENGTH_SHORT).show() }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().background(IosBlack).statusBarsPadding(), containerColor = IosBlack,
        bottomBar = { NavigationBar(containerColor = IosCard, modifier = Modifier.navigationBarsPadding()) {
            listOf(AppScreen.HOME, AppScreen.EXTRACT, AppScreen.MANAGER, AppScreen.ADULT, AppScreen.SETTINGS).forEach { tab ->
                val icon = when (tab) { AppScreen.HOME -> Icons.Rounded.Home; AppScreen.EXTRACT -> Icons.Rounded.Analytics; AppScreen.MANAGER -> Icons.Rounded.QueuePlayNext; AppScreen.ADULT -> Icons.Rounded.Shield; AppScreen.SETTINGS -> Icons.Rounded.Settings; else -> Icons.Rounded.Download }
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
                AppScreen.HOME -> HomeScreen(
                    query = homeQuery,
                    onQuery = { homeQuery = it },
                    videos = homeVideos,
                    loading = homeLoading,
                    message = homeMessage,
                    onSearch = { searchHome() },
                    onPlay = { playHomeVideo(it) },
                    showXhamsterFeed = adultConsent && showXhamsterHomeFeed,
                    onOpenXhamster = ::openXhamsterActivity
                )
                AppScreen.EXTRACT -> ExtractScreen(urlInput, { urlInput = it }, extracting, extractLog, bundle, hasStorageAccess, onRequestStorageAccess, { extract() })
                AppScreen.FORMATS -> FormatScreen(bundle, filter, { filter = it }, { format -> selectedFormat = format; screen = AppScreen.QUALITY }, { screen = AppScreen.EXTRACT })
                AppScreen.QUALITY -> QualityScreen(bundle, selectedFormat, { selectedFormat = it }, { selectedFormat?.let(::addDownload) }, { screen = AppScreen.FORMATS })
                AppScreen.MANAGER -> DownloadManagerScreen(jobs,
                    onPause = { DownloadRepository.pause(context, it); jobs = DownloadRepository.all(context) },
                    onResume = { DownloadRepository.resume(context, it); jobs = DownloadRepository.all(context) },
                    onCancel = { DownloadRepository.cancel(context, it); jobs = DownloadRepository.all(context) },
                    onRemove = { DownloadRepository.remove(context, it); jobs = DownloadRepository.all(context) })
                AppScreen.ADULT -> if (adultConsent) AdultHubScreen(
                    onOpenProvider = ::openProvider,
                    hasStorageAccess = hasStorageAccess,
                    onRequestStorageAccess = onRequestStorageAccess,
                    onPlayOffline = ::openOfflineFile,
                    onAnalyzeClipboard = {
                        val text = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.text?.toString()?.trim().orEmpty()
                        if (text.startsWith("https://") || text.startsWith("http://")) { urlInput = text; screen = AppScreen.EXTRACT }
                        else Toast.makeText(context, "Pehle browser se video link copy karein", Toast.LENGTH_SHORT).show()
                    }
                ) else AdultConsentScreen(
                    onConsent = { AdultAccess.setGranted(context, true); adultConsent = true },
                    onDecline = { screen = AppScreen.EXTRACT }
                )
                AppScreen.SETTINGS -> SettingsScreen(
                    adultConsent = adultConsent,
                    runtimeText = controller.statusLine(),
                    onEnableAdult = { screen = AppScreen.ADULT },
                    onRevokeConsent = {
                        AdultAccess.setGranted(context, false)
                        DownloadRepository.cancelAdultJobs(context)
                        DownloadPreferences.setShowXhamsterHomeFeed(context, false)
                        showXhamsterHomeFeed = false
                        adultConsent = false
                        screen = AppScreen.EXTRACT
                    },
                    showXhamsterHomeFeed = showXhamsterHomeFeed,
                    onXhamsterHomeFeedChange = { enabled ->
                        showXhamsterHomeFeed = enabled && adultConsent
                        DownloadPreferences.setShowXhamsterHomeFeed(context, showXhamsterHomeFeed)
                    },
                    onClearHistory = {
                        DownloadRepository.all(context).filter { it.status !in listOf("Downloading", "Queued", "Paused") }.forEach { DownloadRepository.remove(context, it.id) }
                        jobs = DownloadRepository.all(context)
                    }
                )
            }
        }
    }
    activePlayback?.let { playback -> HomePlayerDialog(playback, onClose = { activePlayback = null }) }
}

@Composable
private fun HomeScreen(
    query: String,
    onQuery: (String) -> Unit,
    videos: List<HomeVideo>,
    loading: Boolean,
    message: String,
    onSearch: () -> Unit,
    onPlay: (HomeVideo) -> Unit,
    showXhamsterFeed: Boolean,
    onOpenXhamster: () -> Unit
) {
    val context = LocalContext.current
    val providerWebView = remember(context, showXhamsterFeed) {
        if (showXhamsterFeed) XHamsterWebPolicy.createInlineWebView(context) else null
    }
    DisposableEffect(providerWebView) {
        onDispose {
            providerWebView?.stopLoading()
            providerWebView?.webChromeClient = null
            providerWebView?.webViewClient = android.webkit.WebViewClient()
            providerWebView?.destroy()
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(IosCard).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Discover videos", color = IosTextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text("Search YouTube via yt-dlp, or paste a video-page URL from a supported site. A site must expose a playable, non-DRM stream for in-app playback.", color = IosTextSecondary, fontSize = 12.sp)
                OutlinedTextField(
                    value = query,
                    onValueChange = onQuery,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search videos or paste a URL", color = IosTextSecondary) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = IosBlue) },
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = IosElevated, unfocusedContainerColor = IosElevated, focusedBorderColor = IosBlue, unfocusedBorderColor = Color.Transparent, focusedTextColor = IosTextPrimary, unfocusedTextColor = IosTextPrimary, cursorColor = IosBlue)
                )
                Button(onClick = onSearch, enabled = !loading, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = IosBlue)) {
                    Icon(Icons.Rounded.Search, null); Spacer(Modifier.width(8.dp)); Text(if (loading) "Loading videos…" else "Search / load videos")
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("For You", color = IosTextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(message, color = IosTextSecondary, fontSize = 12.sp)
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = IosBlue)
            }
        }
        if (showXhamsterFeed) item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IosCard).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("xHamster · latest from the provider", color = IosTextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("This is xHamster's own live page and player, loaded only while the Settings switch and Adult consent are on. The provider decides what is available in your region and handles any protected playback.", color = IosTextSecondary, fontSize = 12.sp)
                Button(onClick = onOpenXhamster, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = IosBlue)) {
                    Icon(Icons.Rounded.OpenInBrowser, null); Spacer(Modifier.width(8.dp)); Text("Open xHamster full screen")
                }
                if (providerWebView != null) {
                    AndroidView(factory = { providerWebView }, modifier = Modifier.fillMaxWidth().height(620.dp))
                } else {
                    Text("WebView isn't available in this preview. Use the full-screen button on your device.", color = IosTextSecondary, fontSize = 12.sp)
                }
            }
        }
        items(videos, key = { it.url }) { video ->
            Surface(onClick = { onPlay(video) }, shape = RoundedCornerShape(18.dp), color = IosCard) {
                Column(Modifier.fillMaxWidth().border(1.dp, IosBorder, RoundedCornerShape(18.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (video.thumbnail.isNotBlank()) {
                        Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(13.dp))) {
                            AsyncImage(model = video.thumbnail, contentDescription = "${video.title} thumbnail", modifier = Modifier.fillMaxSize())
                            if (video.durationSeconds > 0) {
                                val minutes = video.durationSeconds / 60
                                val seconds = video.durationSeconds % 60
                                Surface(Modifier.align(Alignment.BottomEnd).padding(7.dp), shape = RoundedCornerShape(5.dp), color = Color.Black.copy(alpha = .78f)) {
                                    Text(String.format(Locale.US, "%d:%02d", minutes, seconds), modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp), color = Color.White, fontSize = 11.sp)
                                }
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(13.dp)).background(IosElevated), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = IosBlue, modifier = Modifier.size(48.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(video.title, color = IosTextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(video.uploader, color = IosTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Rounded.PlayArrow, "Play video", tint = IosBlue, modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun HomePlayerDialog(playback: ActivePlayback, onClose: () -> Unit) {
    val context = LocalContext.current
    val player = remember(playback.url) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(playback.headers)
        val mediaFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory))
        ExoPlayer.Builder(context).setMediaSourceFactory(mediaFactory).build().apply {
            setMediaItem(MediaItem.fromUri(playback.url))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(20.dp)).background(IosCard).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(playback.title, modifier = Modifier.weight(1f), color = IosTextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = onClose) { Text("Close", color = IosBlue) }
            }
            AndroidView(
                factory = { viewContext -> PlayerView(viewContext).apply { useController = true; this.player = player } },
                modifier = Modifier.fillMaxWidth().height(230.dp),
                update = { it.player = player }
            )
            Text("Playback is streamed from the source. Some sites, formats, regions, or DRM-protected videos may not play.", color = IosTextSecondary, fontSize = 11.sp)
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
private fun AdultConsentScreen(onConsent: () -> Unit, onDecline: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.Shield, contentDescription = null, tint = IosOrange, modifier = Modifier.size(52.dp))
        Spacer(Modifier.height(14.dp))
        Text("Adult content is off by default", color = IosTextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Continue only if you are at least 18 and legally allowed to view adult material where you live. This is self-attestation, not age verification. Provider pages will not open until you explicitly consent. Your choice is stored locally on this device; each provider may apply its own age checks.", color = IosTextSecondary, fontSize = 14.sp)
        Spacer(Modifier.height(18.dp))
        Button(onClick = onConsent, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = IosBlue)) {
            Icon(Icons.Rounded.CheckCircle, null); Spacer(Modifier.width(8.dp)); Text("I am 18+ — Continue", fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = onDecline) { Text("Not now", color = IosTextSecondary) }
    }
}

@Composable
private fun AdultHubScreen(
    onOpenProvider: (String) -> Unit,
    hasStorageAccess: Boolean,
    onRequestStorageAccess: () -> Unit,
    onPlayOffline: (File) -> Unit,
    onAnalyzeClipboard: () -> Unit
) {
    val context = LocalContext.current
    var offlineFiles by remember { mutableStateOf(emptyList<File>()) }
    LaunchedEffect(hasStorageAccess) {
        offlineFiles = if (hasStorageAccess) withContext(Dispatchers.IO) { StorageHub.offlineMediaFiles(context) } else emptyList()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(IosCard).border(1.dp, IosBorder, RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Adult sources", color = IosTextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text("Consent is enabled on this device. Choose a source to open its own website in your browser. IDZ does not host, proxy, or automatically fetch an adult-content feed.", color = IosTextSecondary, fontSize = 13.sp)
        }
        Button(onClick = { onOpenProvider("https://www.xnxx.com/") }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = IosBlue)) {
            Icon(Icons.Rounded.OpenInBrowser, null); Spacer(Modifier.width(8.dp)); Text("Open XNXX website")
        }
        Button(onClick = { onOpenProvider("https://xhamster.com/") }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = IosBlue)) {
            Icon(Icons.Rounded.OpenInBrowser, null); Spacer(Modifier.width(8.dp)); Text("Open xHamster website")
        }
        Surface(onClick = onAnalyzeClipboard, shape = RoundedCornerShape(16.dp), color = IosCard) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ContentPaste, null, tint = IosGreen); Spacer(Modifier.width(10.dp))
                Column { Text("Analyze copied video link", color = IosTextPrimary, fontWeight = FontWeight.SemiBold); Text("Uses the bundled yt-dlp extractor where supported", color = IosTextSecondary, fontSize = 12.sp) }
            }
        }
        Text("Offline library", color = IosTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Adult-source downloads are stored in /storage/emulated/0/.xoo; other media is under Idz/. Files open locally without internet. Expired .xoo files are deleted after 24 hours when cleanup runs; Android may delay cleanup. Files are not encrypted. Expired items are not fetched again automatically—download them again manually with internet access.", color = IosTextSecondary, fontSize = 12.sp)
        if (!hasStorageAccess) {
            Surface(onClick = onRequestStorageAccess, shape = RoundedCornerShape(16.dp), color = IosCard) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.FolderOpen, null, tint = IosOrange); Spacer(Modifier.width(10.dp)); Text("Allow storage access to list offline media", color = IosTextPrimary, fontSize = 13.sp)
                }
            }
        } else if (offlineFiles.isEmpty()) {
            Text("No saved media found yet. Download a file first to use it offline.", color = IosTextSecondary, fontSize = 13.sp)
        } else {
            offlineFiles.take(50).forEach { file ->
                Surface(onClick = { onPlayOffline(file) }, shape = RoundedCornerShape(14.dp), color = IosCard) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VideoLibrary, null, tint = IosGreen); Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(file.name, color = IosTextPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${formatBytes(file.length())} · ${file.parentFile?.name ?: "Idz"}", color = IosTextSecondary, fontSize = 11.sp)
                        }
                        Icon(Icons.Rounded.PlayArrow, "Play offline", tint = IosBlue)
                    }
                }
            }
        }
        Text("No official public developer API was verified for these sources. Direct video URLs are handled by yt-dlp's built-in extractors when the source permits access. Respect site rules, copyright, local law, and creator rights.", color = IosTextSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun SettingsScreen(
    adultConsent: Boolean,
    showXhamsterHomeFeed: Boolean,
    onXhamsterHomeFeedChange: (Boolean) -> Unit,
    runtimeText: String,
    onEnableAdult: () -> Unit,
    onRevokeConsent: () -> Unit,
    onClearHistory: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    var maxFragments by remember { mutableStateOf(DownloadPreferences.maxFragments(context).toFloat()) }
    var autoDeleteAdult by remember { mutableStateOf(DownloadPreferences.autoDeleteAdultMedia(context)) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Settings", color = IosTextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IosCard).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Media runtime", color = IosTextPrimary, fontWeight = FontWeight.SemiBold)
            Text(runtimeText, color = IosGreen, fontSize = 13.sp)
            Text("xHamster can appear on Home inside its own provider page when its setting and Adult consent are enabled. Other provider links can still open externally.", color = IosTextSecondary, fontSize = 12.sp)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IosCard).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Adult-content access", color = IosTextPrimary, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(if (adultConsent) "Enabled" else "Disabled", color = IosTextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Enable opens the 18+ consent gate; disabling blocks provider entry again.", color = IosTextSecondary, fontSize = 12.sp)
                }
                Switch(checked = adultConsent, onCheckedChange = { enabled -> if (enabled) onEnableAdult() else onRevokeConsent() })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Show xHamster latest page on Home", color = IosTextPrimary, fontWeight = FontWeight.SemiBold)
                    Text(if (adultConsent) "Loads xHamster's own current homepage/player inside Home; no feed is fetched while off." else "Enable Adult access and complete the 18+ consent gate first.", color = IosTextSecondary, fontSize = 12.sp)
                }
                Switch(checked = showXhamsterHomeFeed, enabled = adultConsent, onCheckedChange = onXhamsterHomeFeedChange)
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IosCard).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Segmented download speed", color = IosTextPrimary, fontWeight = FontWeight.SemiBold)
            Text("${maxFragments.roundToInt()} concurrent fragments (1–16)", color = IosGreen, fontSize = 13.sp)
            Slider(
                value = maxFragments,
                onValueChange = { value -> maxFragments = value; DownloadPreferences.setMaxFragments(context, value.roundToInt()) },
                valueRange = 1f..16f,
                steps = 14
            )
            Text("Used by yt-dlp for segmented HLS/DASH media where supported. Higher values may use more bandwidth, battery, or source-server capacity; direct-file speeds are not guaranteed to change.", color = IosTextSecondary, fontSize = 12.sp)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IosCard).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Auto-delete adult files after 24 hours", color = IosTextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Removes files older than 24 hours from /storage/emulated/0/.xoo on the next cleanup run. This is primary shared storage, not a removable microSD card. Android may delay background cleanup. The folder is hidden from gallery scans, not encrypted; expired files are not fetched again automatically.", color = IosTextSecondary, fontSize = 12.sp)
                }
                Switch(checked = autoDeleteAdult, onCheckedChange = { enabled ->
                    autoDeleteAdult = enabled
                    DownloadPreferences.setAutoDeleteAdultMedia(context, enabled)
                    if (enabled) scope.launch(Dispatchers.IO) { StorageHub.cleanExpiredAdultFiles(context) }
                })
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(IosCard).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Download records", color = IosTextPrimary, fontWeight = FontWeight.SemiBold)
            Text("Clear finished, failed, cancelled, and paused records. Saved media files are not deleted.", color = IosTextSecondary, fontSize = 12.sp)
            TextButton(onClick = { confirmClear = true }) { Text("Clear inactive records", color = IosOrange) }
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Clear inactive records?") },
        text = { Text("This removes inactive entries from the download manager. Saved media files stay on your device.") },
        confirmButton = { TextButton(onClick = { onClearHistory(); confirmClear = false; Toast.makeText(context, "Inactive records cleared; saved files kept", Toast.LENGTH_SHORT).show() }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        containerColor = IosCard,
        titleContentColor = IosTextPrimary,
        textContentColor = IosTextSecondary
    )
}

@Composable
private fun EmptyScreen(title: String, message: String, onBack: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize().padding(26.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.Download, null, tint = IosBlue, modifier = Modifier.size(42.dp)); Spacer(Modifier.height(12.dp))
        Text(title, color = IosTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold); Text(message, color = IosTextSecondary, fontSize = 13.sp)
        if (onBack != null) TextButton(onClick = onBack) { Text("Back", color = IosBlue) }
    }
}
