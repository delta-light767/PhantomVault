package com.phantomvault.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.phantomvault.appmanager.ApkInstaller
import com.phantomvault.appmanager.InstallEvent
import com.phantomvault.appmanager.InstallEvents
import com.phantomvault.appmanager.Validation
import com.phantomvault.appmanager.ApkManager
import com.phantomvault.authentication.AuthRepository
import com.phantomvault.database.VaultDatabase
import com.phantomvault.gallery.DocPreview
import com.phantomvault.gallery.ThumbnailLoader
import com.phantomvault.security.BrowserCache
import com.phantomvault.security.SessionManager
import com.phantomvault.security.TempFiles
import com.phantomvault.settings.AppSettings
import com.phantomvault.storage.StorageInfo
import com.phantomvault.vault.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

const val TAB_CODING_PLUS = 0
const val TAB_HOME = 1
const val TAB_FILES = 2
const val TAB_GALLERY = 3
const val TAB_APPS = 4
const val TAB_BROWSER = 5
const val TAB_SETTINGS = 6

sealed class ViewerContent(val file: VaultFile) {
    class Image(file: VaultFile, val bitmap: ImageBitmap) : ViewerContent(file)
    class Video(file: VaultFile, val path: String) : ViewerContent(file)
    class Audio(file: VaultFile, val path: String) : ViewerContent(file)
    class Pdf(file: VaultFile, val path: String) : ViewerContent(file)
    class Text(file: VaultFile, val text: String, val isDocx: Boolean) : ViewerContent(file)
}

class InstallPrompt(val file: VaultFile, val temp: File, val validation: Validation)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app
    val auth = AuthRepository(app)
    private val settings = AppSettings(app)
    private val dao = VaultDatabase.get(app).dao()
    val repo = VaultRepository(app, dao)
    val thumbs = ThumbnailLoader(repo)
    private val backup = BackupManager(app, repo, dao)

    // ---- state ----
    var setUp by mutableStateOf(auth.isSetUp())
    var autoLockMs by mutableLongStateOf(settings.autoLockMs)
    var deleteOriginals by mutableStateOf(settings.deleteOriginals)
    var biometricEnabled by mutableStateOf(auth.biometricEnabled)

    var files by mutableStateOf<List<VaultFile>>(emptyList())
    var folders by mutableStateOf<List<VaultFolder>>(emptyList())
    var storage by mutableStateOf(StorageInfo())

    var tab by mutableIntStateOf(TAB_CODING_PLUS)
    var currentFolder by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    var sort by mutableStateOf(SortMode.NAME)
    var busy by mutableStateOf<String?>(null)

    var viewer by mutableStateOf<ViewerContent?>(null)
    private var viewerTemp: File? = null
    var installPrompt by mutableStateOf<InstallPrompt?>(null)
    var installedRefresh by mutableIntStateOf(0)

    var showChangeGesture by mutableStateOf(false)
    var pendingExportId: String? = null
    var pendingBackupPassword: CharArray? = null
    var restoreUri by mutableStateOf<Uri?>(null)

    val messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    fun toast(msg: String) { messages.tryEmit(msg) }

    init {
        viewModelScope.launch {
            SessionManager.unlocked.collectLatest { unlocked ->
                if (unlocked) {
                    combine(repo.files, repo.folders) { f, d -> f to d }.collect { (f, d) ->
                        files = f
                        folders = d
                        refreshStorage()
                    }
                } else {
                    resetSensitiveState()
                }
            }
        }
        viewModelScope.launch {
            InstallEvents.flow.collect { e ->
                installedRefresh++
                when (e) {
                    is InstallEvent.Success -> toast("Installation finished${e.packageName?.let { " ($it)" } ?: ""}.")
                    is InstallEvent.Cancelled -> toast("Installation cancelled. Temporary files were removed.")
                    is InstallEvent.Failed -> toast("Installation failed: ${e.reason}")
                }
            }
        }
    }

    private fun resetSensitiveState() {
        files = emptyList(); folders = emptyList()
        thumbs.clear(); repo.clearCache()
        viewer = null
        viewerTemp?.delete(); viewerTemp = null
        installPrompt?.temp?.delete(); installPrompt = null
        currentFolder = null; query = ""; tab = TAB_CODING_PLUS
        pendingBackupPassword?.fill('\u0000'); pendingBackupPassword = null
        pendingExportId = null; restoreUri = null; showChangeGesture = false
    }

    private inline fun launchOp(busyText: String?, crossinline block: suspend () -> Unit) {
        viewModelScope.launch {
            if (busyText != null) busy = busyText
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(e.userMessage())
            } catch (e: OutOfMemoryError) {
                toast(e.userMessage())
            } finally {
                if (busyText != null) busy = null
            }
        }
    }

    fun refreshStorage() {
        viewModelScope.launch {
            storage = withContext(Dispatchers.IO) {
                StorageInfo(repo.vaultBytes(), ctx.filesDir.usableSpace, ctx.filesDir.totalSpace, TempFiles.size(ctx))
            }
        }
    }

    // ---- settings ----
    fun setAutoLock(ms: Long) { settings.autoLockMs = ms; autoLockMs = ms }
    fun updateDeleteOriginals(v: Boolean) { settings.deleteOriginals = v; deleteOriginals = v }
    fun setBiometric(v: Boolean) { auth.biometricEnabled = v; biometricEnabled = v }

    fun clearTemp() {
        val before = TempFiles.size(ctx)
        TempFiles.clear(ctx)
        BrowserCache.clear(ctx)
        refreshStorage()
        toast("Temporary files and browser cache cleared (${formatSize(before)}).")
    }

    // ---- import / file operations ----
    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val target = if (tab == TAB_FILES) currentFolder else null
        launchOp("Encrypting…") {
            var ok = 0
            var removed = 0
            val errors = mutableListOf<String>()
            uris.forEachIndexed { i, u ->
                busy = "Encrypting file ${i + 1} of ${uris.size}…"
                try {
                    val r = repo.import(u, target, deleteOriginals)
                    ok++
                    if (r.originalDeleted == true) removed++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errors += e.userMessage()
                }
            }
            val sb = StringBuilder()
            if (ok > 0) sb.append("Encrypted $ok file(s).")
            if (deleteOriginals && ok > 0) sb.append(" Originals removed: $removed.")
            if (errors.isNotEmpty()) sb.append(" ").append(errors.first())
            toast(sb.toString().trim())
        }
    }

    fun createFolder(name: String) = launchOp(null) { repo.createFolder(name, currentFolder) }
    fun renameFile(f: VaultFile, name: String) = launchOp(null) { repo.renameFile(f.id, name) }
    fun renameFolder(f: VaultFolder, name: String) = launchOp(null) { repo.renameFolder(f.id, name) }
    fun moveFile(f: VaultFile, folderId: String?) = launchOp(null) { repo.moveFile(f.id, folderId) }
    fun deleteFile(f: VaultFile) = launchOp("Deleting…") { repo.deleteFile(f.id); toast("Deleted ${f.name}.") }
    fun deleteFolder(f: VaultFolder) = launchOp("Deleting…") {
        repo.deleteFolderTree(f.id)
        if (currentFolder == f.id) currentFolder = f.parentId
    }

    fun folderPath(id: String?): String {
        if (id == null) return "Vault"
        val parts = mutableListOf<String>()
        var cur: String? = id
        var guard = 0
        while (cur != null && guard++ < 32) {
            val f = folders.firstOrNull { it.id == cur } ?: break
            parts.add(0, f.name)
            cur = f.parentId
        }
        return "Vault / " + parts.joinToString(" / ")
    }

    fun finishExportFile(uri: Uri?) {
        val id = pendingExportId
        pendingExportId = null
        if (uri == null || id == null) return
        launchOp("Decrypting and exporting…") {
            repo.exportTo(id, uri)
            toast("Exported. That copy is stored unencrypted at the location you chose.")
        }
    }

    // ---- viewer ----
    fun open(f: VaultFile) {
        if (f.kind == FileKind.APK) {
            tab = TAB_APPS
            prepareInstall(f)
            return
        }
        launchOp("Decrypting…") {
            val ext = f.name.substringAfterLast('.', "bin")
            when (f.kind) {
                FileKind.PHOTO -> {
                    val bmp = withContext(Dispatchers.IO) { repo.decodeBitmap(f.id, 2400) }
                        ?: throw VaultException("This image cannot be previewed. Use Export to open it elsewhere.")
                    viewer = ViewerContent.Image(f, bmp.asImageBitmap())
                }
                FileKind.VIDEO, FileKind.AUDIO, FileKind.PDF -> {
                    val tmp = repo.decryptToTemp(f.id, ".$ext")
                    viewerTemp = tmp
                    viewer = when (f.kind) {
                        FileKind.VIDEO -> ViewerContent.Video(f, tmp.absolutePath)
                        FileKind.AUDIO -> ViewerContent.Audio(f, tmp.absolutePath)
                        else -> ViewerContent.Pdf(f, tmp.absolutePath)
                    }
                }
                FileKind.TEXT -> {
                    val t = withContext(Dispatchers.IO) { repo.openStream(f.id).use { DocPreview.readText(it) } }
                    viewer = ViewerContent.Text(f, t, false)
                }
                FileKind.DOCX -> {
                    val t = withContext(Dispatchers.IO) { repo.openStream(f.id).use { DocPreview.docxText(it) } }
                    viewer = ViewerContent.Text(f, t.ifBlank { "(This document has no text content.)" }, true)
                }
                else -> toast("No built-in preview for this file type. Use Export to open it elsewhere.")
            }
        }
    }

    fun closeViewer() {
        viewer = null
        viewerTemp?.delete()
        viewerTemp = null
    }

    // ---- APK manager ----
    fun prepareInstall(f: VaultFile) {
        launchOp("Decrypting and validating APK…") {
            val tmp = repo.decryptToTemp(f.id, ".apk")
            val v = try {
                withContext(Dispatchers.Default) { ApkManager.validate(ctx, tmp, f.meta) }
            } catch (e: Throwable) {
                tmp.delete(); throw e
            }
            installPrompt = InstallPrompt(f, tmp, v)
        }
    }

    fun cancelInstall() {
        installPrompt?.temp?.delete()
        installPrompt = null
    }

    fun confirmInstall(onNeedPermission: () -> Unit) {
        val p = installPrompt ?: return
        val meta = p.validation.meta
        if (!p.validation.ok || meta == null) return
        if (!ApkInstaller.canInstall(ctx)) {
            toast("Allow Phantom Vault to install apps in the next screen, then tap Install again.")
            onNeedPermission()
            return
        }
        viewModelScope.launch {
            busy = "Starting Android installer…"
            try {
                SessionManager.beginExternalUi()
                withContext(Dispatchers.IO) { ApkInstaller.startInstall(ctx, p.temp, meta.packageName) }
            } catch (e: Exception) {
                toast("Could not start the installer: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                p.temp.delete()
                installPrompt = null
                busy = null
            }
        }
    }

    // ---- backup ----
    fun finishExportBackup(uri: Uri?) {
        val pw = pendingBackupPassword
        pendingBackupPassword = null
        if (uri == null || pw == null) { pw?.fill('\u0000'); return }
        launchOp("Creating encrypted backup…") {
            try {
                val n = backup.export(uri, pw)
                toast("Backup created with $n file(s). Keep the backup password safe — it cannot be recovered.")
            } finally {
                pw.fill('\u0000')
            }
        }
    }

    fun beginRestore(uri: Uri?) { restoreUri = uri }

    fun restore(pw: CharArray) {
        val uri = restoreUri ?: return
        restoreUri = null
        launchOp("Restoring backup…") {
            try {
                val r = backup.restore(uri, pw)
                toast("Restored ${r.restored} file(s); ${r.skipped} already present.")
            } finally {
                pw.fill('\u0000')
            }
        }
    }
}
