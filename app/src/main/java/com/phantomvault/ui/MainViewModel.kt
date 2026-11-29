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

const val TAB_HOME = 0
const val TAB_FILES = 1
const val TAB_GALLERY = 2
const val TAB_APPS = 3
const val TAB_SETTINGS = 4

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

    var tab by mutableIntStateOf(TAB_HOME)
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
