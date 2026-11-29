@file:OptIn(ExperimentalMaterial3Api::class)

package com.phantomvault.ui

import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.phantomvault.security.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ViewerScreen(content: ViewerContent, onClose: () -> Unit, onExport: () -> Unit) {
    BackHandler(onBack = onClose)
    LaunchedEffect(content) {
        // Keep the session alive while media is playing without touches.
        while (content is ViewerContent.Video || content is ViewerContent.Audio) {
            SessionManager.touch()
            delay(5000)
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.ArrowBack, "Close", tint = Cyan) }
            Text(content.file.name, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = onExport) { Icon(Icons.Filled.Download, "Export decrypted copy", tint = Cyan) }
        }
        Box(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()) {
            when (content) {
                is ViewerContent.Image -> ZoomableImage(content.bitmap)
                is ViewerContent.Video -> VideoPlayer(content.path)
                is ViewerContent.Audio -> AudioPlayer(content.path, content.file.name)
                is ViewerContent.Pdf -> PdfViewer(content.path)
                is ViewerContent.Text -> TextViewer(content.text, !content.isDocx)
            }
        }
    }
}

@Composable
private fun ZoomableImage(bitmap: ImageBitmap) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Image(
        bitmap = bitmap, contentDescription = null, contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 6f)
                    offset = if (scale == 1f) Offset.Zero else offset + pan
                }
            }
            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)
    )
}

@Composable
private fun VideoPlayer(path: String) {
    var view by remember { mutableStateOf<VideoView?>(null) }
    DisposableEffect(path) { onDispose { view?.stopPlayback() } }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            VideoView(c).apply {
                val mc = MediaController(c)
                mc.setAnchorView(this)
                setMediaController(mc)
                setVideoPath(path)
                setOnPreparedListener { start() }
                view = this
            }
        }
    )
}

@Composable
private fun AudioPlayer(path: String, title: String) {
    val player = remember(path) {
        runCatching { MediaPlayer().apply { setDataSource(path); prepare() } }.getOrNull()
    }
    DisposableEffect(player) { onDispose { player?.release() } }
    if (player == null) {
        EmptyState("This audio file cannot be played.")
        return
    }
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableIntStateOf(0) }
    val dur = remember(player) { player.duration.coerceAtLeast(1) }
    LaunchedEffect(player) {
        player.setOnCompletionListener { playing = false; pos = 0 }
        while (true) {
            runCatching { pos = player.currentPosition; playing = player.isPlaying }
            delay(300)
        }
    }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.Audiotrack, null, tint = Cyan, modifier = Modifier.size(96.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, color = TextPrimary, textAlign = TextAlign.Center, maxLines = 2)
        Slider(
            value = pos.toFloat(), valueRange = 0f..dur.toFloat(),
            onValueChange = { pos = it.toInt(); player.seekTo(it.toInt()) }
        )
        Text("${formatCountdown(pos.toLong())} / ${formatCountdown(dur.toLong())}", color = TextMuted)
        Spacer(Modifier.height(12.dp))
        Button(onClick = { if (player.isPlaying) { player.pause(); playing = false } else { player.start(); playing = true } }) {
            Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
            Spacer(Modifier.width(6.dp))
            Text(if (playing) "Pause" else "Play")
        }
    }
}

@Composable
private fun PdfViewer(path: String) {
    val renderer = remember(path) {
        runCatching { PdfRenderer(ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY)) }.getOrNull()
    }
    DisposableEffect(renderer) { onDispose { runCatching { renderer?.close() } } }
    if (renderer == null) {
        EmptyState("This PDF cannot be displayed (it may be damaged or password-protected).")
        return
    }
    val mutex = remember { Mutex() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }.toInt().coerceIn(200, 1400)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(renderer.pageCount) { i ->
                val bmp by produceState<ImageBitmap?>(null, i) {
                    value = mutex.withLock {
                        withContext(Dispatchers.Default) { runCatching { renderPage(renderer, i, widthPx) }.getOrNull() }
                    }
                }
                val b = bmp
                if (b != null) Image(b, "Page ${i + 1}", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                else Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Cyan) }
            }
        }
    }
}

private fun renderPage(r: PdfRenderer, index: Int, widthPx: Int): ImageBitmap {
    val page = r.openPage(index)
    try {
        val h = (widthPx.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(AColor.WHITE)
        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bmp.asImageBitmap()
    } finally {
        page.close()
    }
}

@Composable
private fun TextViewer(text: String, mono: Boolean) {
    val lines = remember(text) { text.split('\n') }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        items(lines) { l ->
            Text(
                l.ifEmpty { " " }, color = TextPrimary,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
