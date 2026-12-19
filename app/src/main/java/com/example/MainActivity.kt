package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.SoundEffects
import com.example.core.VaultSfx
import com.example.data.UiState
import com.example.data.VaultRepository
import com.example.data.signOutUser
import com.example.ui.SoundKind
import com.example.ui.VaultEvent
import com.example.ui.VaultViewModel
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.LuaVaultScreen
import com.example.ui.screens.TutorialsScreen
import com.example.ui.screens.VaultDashboardScreen
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.VaultLoaderTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VaultLoaderTheme(darkTheme = true) {
                AppContent()
            }
        }
    }
}

private enum class VaultTab(
    val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    VAULT(R.string.nav_vault, Icons.Filled.Folder, Icons.Outlined.Folder, "nav_vault"),
    TUTORIALS(R.string.nav_videos, Icons.Filled.PlayCircle, Icons.Outlined.PlayCircle, "nav_tutorials"),
    LUA(R.string.nav_lua, Icons.Filled.Code, Icons.Outlined.Code, "nav_lua"),
    ADMIN(R.string.nav_admin, Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings, "nav_admin"),
    ACCOUNT(R.string.nav_profile, Icons.Filled.Person, Icons.Outlined.Person, "nav_account")
}

@Composable
private fun AppContent() {
    val context = LocalContext.current
    val sfx = remember(context) { SoundEffects(context) }
    DisposableEffect(sfx) {
        onDispose { sfx.release() }
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                sfx.play(VaultSfx.UPLOAD_OK)
                currentUser = Firebase.auth.currentUser
            },
            onTapFeedback = { sfx.play(VaultSfx.TAP) }
        )
    } else {
        key(user.uid) {
            VaultShell(
                firebaseUser = user,
                sfx = sfx
            )
        }
    }
}

@Composable
private fun VaultShell(
    firebaseUser: FirebaseUser,
    sfx: SoundEffects
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: VaultViewModel = viewModel(
        key = firebaseUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                VaultViewModel(VaultRepository(db), firebaseUser.uid)
            }
        }
    )

    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val filesState by viewModel.vaultFiles.collectAsStateWithLifecycle()
    val videosState by viewModel.videos.collectAsStateWithLifecycle()
    val scriptsState by viewModel.luaScripts.collectAsStateWithLifecycle()
    val historyState by viewModel.downloadHistory.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(VaultTab.VAULT) }
    var adminSubTab by remember { mutableIntStateOf(0) }
    var pendingSaveBytes by remember { mutableStateOf<ByteArray?>(null) }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val data = pendingSaveBytes
        pendingSaveBytes = null
        if (uri != null && data != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(data) }
                sfx.play(VaultSfx.DOWNLOAD_OK)
                viewModel.emitToast("Saved securely to device!")
            } catch (e: Exception) {
                sfx.play(VaultSfx.ERROR)
                viewModel.emitToast(e.message ?: "Failed to save file.", true)
            }
        }
    }

    val playSound: (SoundKind) -> Unit = remember(sfx, haptics) {
        { kind ->
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            when (kind) {
                SoundKind.TAP -> sfx.play(VaultSfx.TAP)
                SoundKind.DOWNLOAD_OK -> sfx.play(VaultSfx.DOWNLOAD_OK)
                SoundKind.UPLOAD_OK -> sfx.play(VaultSfx.UPLOAD_OK)
                SoundKind.ENCRYPT -> sfx.play(VaultSfx.ENCRYPT)
                SoundKind.ERROR -> sfx.play(VaultSfx.ERROR)
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is VaultEvent.Toast -> snackbarHostState.showSnackbar(event.message)
                is VaultEvent.Sound -> playSound(event.kind)
                is VaultEvent.SaveFileReady -> {
                    pendingSaveBytes = event.bytes
                    saveFileLauncher.launch(event.fileName)
                }
            }
        }
    }

    val visibleTabs = remember(isAdmin) {
        if (isAdmin) VaultTab.entries
        else VaultTab.entries.filter { it != VaultTab.ADMIN }
    }

    if (activeTab == VaultTab.ADMIN && !isAdmin) {
        activeTab = VaultTab.VAULT
    }

    val videoCount = (videosState as? UiState.Success)?.data?.size ?: 0
    val luaCount = (scriptsState as? UiState.Success)?.data?.size ?: 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        visibleTabs.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    playSound(SoundKind.TAP)
                                    activeTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes)
                                    )
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        visibleTabs.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    playSound(SoundKind.TAP)
                                    activeTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes)
                                    )
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                        Crossfade(
                            targetState = activeTab,
                            animationSpec = tween(220),
                            label = "tabCrossfade"
                        ) { tab ->
                            when (tab) {
                                VaultTab.VAULT -> VaultDashboardScreen(
                                    filesState = filesState,
                                    videoCount = videoCount,
                                    luaCount = luaCount,
                                    isAdmin = isAdmin,
                                    isBusy = isBusy,
                                    onDownloadInline = { file, pass, onErr, onSuccess ->
                                        viewModel.downloadInlineFile(file, pass, onErr, onSuccess)
                                    },
                                    onDownloadExternal = { file ->
                                        viewModel.recordExternalDownload(file)
                                    },
                                    onOpenAdminUpload = {
                                        adminSubTab = 0
                                        activeTab = VaultTab.ADMIN
                                    },
                                    onCopyToast = { msg -> viewModel.emitToast(msg) },
                                    onSound = playSound
                                )

                                VaultTab.TUTORIALS -> TutorialsScreen(
                                    videosState = videosState,
                                    isAdmin = isAdmin,
                                    onWatchVideo = { viewModel.recordVideoView(it) },
                                    onOpenAdminVideos = {
                                        adminSubTab = 1
                                        activeTab = VaultTab.ADMIN
                                    },
                                    onCopyToast = { msg -> viewModel.emitToast(msg) },
                                    onSound = playSound
                                )

                                VaultTab.LUA -> LuaVaultScreen(
                                    scriptsState = scriptsState,
                                    isAdmin = isAdmin,
                                    onExportScript = { script, fileName, content ->
                                        pendingSaveBytes = content.toByteArray(Charsets.UTF_8)
                                        viewModel.recordLuaExport(script)
                                        saveFileLauncher.launch(fileName)
                                    },
                                    onOpenAdminLua = {
                                        adminSubTab = 2
                                        activeTab = VaultTab.ADMIN
                                    },
                                    onCopyToast = { msg -> viewModel.emitToast(msg) },
                                    onSound = playSound
                                )

                                VaultTab.ADMIN -> AdminPanelScreen(
                                    isAdmin = isAdmin,
                                    isBusy = isBusy,
                                    initialSubTab = adminSubTab,
                                    filesState = filesState,
                                    videosState = videosState,
                                    scriptsState = scriptsState,
                                    onUploadFile = { t, fn, d, cat, v, mode, url, bytes, mime, pass, hint, pub, done ->
                                        viewModel.uploadVaultFile(t, fn, d, cat, v, mode, url, bytes, mime, pass, hint, pub, done)
                                    },
                                    onToggleFilePublished = { viewModel.toggleFilePublished(it) },
                                    onDeleteFile = { viewModel.deleteFile(it) },
                                    onPublishVideo = { t, d, cat, url, thumb, dur, steps, pub, done ->
                                        viewModel.publishVideo(t, d, cat, url, thumb, dur, steps, pub, done)
                                    },
                                    onDeleteVideo = { viewModel.deleteVideo(it) },
                                    onPublishLua = { t, d, v, code, pass, hint, pub, done ->
                                        viewModel.publishLuaScript(t, d, v, code, pass, hint, pub, done)
                                    },
                                    onDeleteLua = { viewModel.deleteLuaScript(it) },
                                    onCopyToast = { msg -> viewModel.emitToast(msg) },
                                    onSound = playSound
                                )

                                VaultTab.ACCOUNT -> AccountScreen(
                                    firebaseUser = firebaseUser,
                                    profile = profile,
                                    isAdmin = isAdmin,
                                    historyState = historyState,
                                    soundEnabled = sfx.isEnabled,
                                    onToggleSound = { enabled ->
                                        sfx.isEnabled = enabled
                                        if (enabled) sfx.play(VaultSfx.UPLOAD_OK)
                                    },
                                    onSignOut = {
                                        signOutUser(credentialManager, scope)
                                    },
                                    onCopyToast = { msg -> viewModel.emitToast(msg) },
                                    onSound = playSound
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
