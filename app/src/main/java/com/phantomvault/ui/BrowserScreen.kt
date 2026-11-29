@file:OptIn(ExperimentalMaterial3Api::class)

package com.phantomvault.ui

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.net.URLDecoder

@Composable
fun BrowserScreen(actions: UiActions) {
    val context = LocalContext.current
    var address by remember { mutableStateOf("https://www.google.com") }
    var displayedUrl by remember { mutableStateOf(address) }
    var loading by remember { mutableStateOf(false) }
    var pageTitle by remember { mutableStateOf("Browser") }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var downloadMessage by remember { mutableStateOf<String?>(null) }

    fun navigate(raw: String) {
        val value = raw.trim()
        if (value.isBlank()) return
        val target = when {
            value.startsWith("https://", true) || value.startsWith("http://", true) -> value
            value.contains(" ") || !value.contains(".") -> "https://www.google.com/search?q=" + Uri.encode(value)
            else -> "https://$value"
        }
        address = target
        webView?.loadUrl(target)
    }

    BackHandler(enabled = webView?.canGoBack() == true) { webView?.goBack() }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Search or enter website") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { navigate(address) })
            )
            IconButton(onClick = { navigate(address) }) { Icon(Icons.Filled.ArrowForward, "Go", tint = Cyan) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(onClick = { webView?.takeIf { it.canGoBack() }?.goBack() }) { Icon(Icons.Filled.ArrowBack, "Back", tint = Cyan) }
            IconButton(onClick = { webView?.takeIf { it.canGoForward() }?.goForward() }) { Icon(Icons.Filled.ArrowForward, "Forward", tint = Cyan) }
            IconButton(onClick = { webView?.reload() }) { Icon(Icons.Filled.Refresh, "Reload", tint = Cyan) }
            IconButton(onClick = { actions.importFiles(arrayOf("application/vnd.android.package-archive")) }) { Icon(Icons.Filled.Android, "Import downloaded APK", tint = Cyan) }
            IconButton(onClick = {
                runCatching { context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) }
                    .onFailure { downloadMessage = "Open the Android Downloads app to manage completed downloads." }
            }) { Icon(Icons.Filled.Download, "Downloads", tint = Cyan) }
            Text(if (loading) "Loading…" else pageTitle, color = TextMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Cyan)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.setSupportMultipleWindows(false)
                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = false
                        override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                            loading = true
                            if (url != null) { displayedUrl = url; address = url }
                        }
                        override fun onPageFinished(view: WebView, url: String?) {
                            loading = false
                            pageTitle = view.title?.take(40) ?: "Browser"
                            if (url != null) { displayedUrl = url; address = url }
                        }
                    }
                    webChromeClient = WebChromeClient()
                    setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                        runCatching {
                            val filename = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType)
                                .replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "download" }
                            val request = DownloadManager.Request(Uri.parse(url))
                                .setTitle(filename)
                                .setDescription("CODING PLUS browser download")
                                .setMimeType(mimeType)
                                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                .setAllowedOverMetered(true)
                                .setAllowedOverRoaming(false)
                                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
                            if (!userAgent.isNullOrBlank()) request.addRequestHeader("User-Agent", userAgent)
                            android.webkit.CookieManager.getInstance().getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
                            webView?.url?.let { request.addRequestHeader("Referer", it) }
                            val manager = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                            manager.enqueue(request)
                            downloadMessage = "Download started: $filename (check Android Downloads)."
                        }.onFailure { downloadMessage = "Download could not start: ${it.message}" }
                    })
                    webView = this
                    loadUrl(address)
                }
            },
            update = { webView = it }
        )
    }
    downloadMessage?.let { message ->
        AlertDialog(onDismissRequest = { downloadMessage = null }, title = { Text("Browser download") },
            text = { Text(message) }, confirmButton = { TextButton(onClick = { downloadMessage = null }) { Text("OK") } })
    }
}
