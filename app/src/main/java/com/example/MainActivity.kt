package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.autoplay.AutoPlayController
import com.example.firebase.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.AutoPlayScreen
import com.example.ui.screens.FootballCoachScreen
import com.example.ui.screens.SandboxScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.VideoPipelineScreen
import com.example.ui.theme.PlayForgeTheme
import com.example.ui.theme.SurfaceSlate
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
            configureAppCheck(this, intent)
        }.onFailure { t ->
            Log.w("MainActivity", "Chạy ở chế độ Offline do chưa cấu hình Firebase: ${t.message}")
        }

        enableEdgeToEdge()

        setContent {
            PlayForgeTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppContent()
                }
            }
        }
    }
}

@Composable
private fun AppContent() {
    val authInstance = remember {
        runCatching { Firebase.auth }.getOrNull()
    }

    if (authInstance == null) {
        AuthenticatedShell(
            currentUserId = "offline_local_user",
            userEmail = "offline@playforge.local",
        )
        return
    }

    var currentUser by remember { mutableStateOf(authInstance.currentUser) }
    DisposableEffect(authInstance) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        authInstance.addAuthStateListener(listener)
        onDispose { authInstance.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = authInstance.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedShell(
                currentUserId = user.uid,
                userEmail = user.email,
            )
        }
    }
}

@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    userEmail: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    // Gọi viewModel() trực tiếp bên ngoài try-catch để đúng chuẩn Jetpack Compose
    val mainViewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = runCatching {
                    app.getString(R.string.firestore_database_id).trim()
                }.getOrDefault("")

                val db = try {
                    if (databaseId.isNotEmpty() && databaseId != "(default)") {
                        FirebaseFirestore.getInstance(databaseId)
                    } else {
                        FirebaseFirestore.getInstance()
                    }
                } catch (e: Exception) {
                    Log.w("MainActivity", "Lỗi Firestore ($databaseId), thử fallback mặc định", e)
                    FirebaseFirestore.getInstance()
                }

                MainViewModel.create(app, db, currentUserId)
            }
        },
    )

    val currentTab by mainViewModel.currentTab.collectAsStateWithLifecycle()
    val blueprintsState by mainViewModel.blueprintsState.collectAsStateWithLifecycle()
    val pipelineState by mainViewModel.pipelineState.collectAsStateWithLifecycle()
    val activeBlueprint by mainViewModel.activeBlueprint.collectAsStateWithLifecycle()
    val statusBanner by mainViewModel.statusBanner.collectAsStateWithLifecycle()
    val isSaving by mainViewModel.isSaving.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainViewModel.clearBanner()
    }

    BackHandler(enabled = currentTab != AppTab.AUTOPLAY) {
        mainViewModel.selectTab(AppTab.AUTOPLAY)
    }

    val navItems = remember {
        listOf(
            Triple(AppTab.AUTOPLAY, Icons.Filled.AutoMode, Icons.Outlined.AutoMode),
            Triple(AppTab.COACH, Icons.Filled.SportsSoccer, Icons.Outlined.SportsSoccer),
            Triple(AppTab.PIPELINE, Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary),
            Triple(AppTab.SANDBOX, Icons.Filled.BugReport, Icons.Outlined.BugReport),
            Triple(AppTab.STUDIO, Icons.Filled.Home, Icons.Outlined.Home),
        )
    }

    val configuration = LocalConfiguration.current
    val useRail = configuration.screenWidthDp >= 700

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!useRail) {
                NavigationBar(containerColor = SurfaceSlate) {
                    navItems.forEach { (tab, filled, outlined) ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { mainViewModel.selectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) filled else outlined,
                                    contentDescription = tab.labelVi,
                                )
                            },
                            label = { Text(tab.labelVi, maxLines = 1) },
                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (useRail) {
                NavigationRail(
                    containerColor = SurfaceSlate,
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    navItems.forEach { (tab, filled, outlined) ->
                        val selected = currentTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { mainViewModel.selectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) filled else outlined,
                                    contentDescription = tab.labelVi,
                                )
                            },
                            label = { Text(tab.labelVi, maxLines = 1) },
                            modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when (currentTab) {
                    AppTab.AUTOPLAY -> AutoPlayScreen(
                        onOpenCoach = { mainViewModel.selectTab(AppTab.COACH) },
                    )
                    AppTab.COACH -> FootballCoachScreen(
                        onLoadPresetToSandbox = { preset -> mainViewModel.openInSandbox(preset) },
                        onAnalyzeFootballVideo = { mainViewModel.selectTab(AppTab.PIPELINE) },
                        onApplyToAutoPlay = { situation, solution ->
                            AutoPlayController.applyShotSolution(context, situation, solution)
                            mainViewModel.selectTab(AppTab.AUTOPLAY)
                        },
                        onSync3DToAutoPlay = { powerPct, curvePct, label ->
                            AutoPlayController.updateConfig(context) { cfg ->
                                cfg.copy(powerPercent = powerPct, curvePercent = curvePct, enableSpinSwipe = true)
                            }
                            AutoPlayController.recordLog("Đồng bộ từ Lab 3D", "$label • Lực $powerPct% • Xoáy $curvePct%", false)
                            mainViewModel.selectTab(AppTab.AUTOPLAY)
                        },
                    )
                    AppTab.STUDIO -> StudioScreen(
                        blueprintsState = blueprintsState,
                        userEmail = userEmail,
                        onCreateFromVideo = { mainViewModel.selectTab(AppTab.PIPELINE) },
                        onOpenBlueprint = { mainViewModel.openInSandbox(it) },
                        onDeleteBlueprint = { mainViewModel.deleteBlueprint(it) },
                        onSignOut = {
                            runCatching { signOutUser(credentialManager, scope) }
                        },
                    )
                    AppTab.PIPELINE -> VideoPipelineScreen(
                        state = pipelineState,
                        onVideoPicked = { mainViewModel.onVideoSelected(it) },
                        onPromptChange = { mainViewModel.updateUserPrompt(it) },
                        onStartAnalysis = { mainViewModel.runVideoPipeline(openSandboxWhenReady = false) },
                        onOpenGeneratedInSandbox = { mainViewModel.openInSandbox(it) },
                        onReset = { mainViewModel.resetPipeline() },
                    )
                    AppTab.SANDBOX -> SandboxScreen(
                        blueprint = activeBlueprint,
                        isSaving = isSaving,
                        onBlueprintChange = { mainViewModel.updateActiveBlueprintLive(it) },
                        onSaveTuning = { mainViewModel.saveActiveBlueprintTuning() },
                        onResetToOriginal = { mainViewModel.resetActiveBlueprintToOriginal() },
                        onRunEnded = { id, score, mode -> mainViewModel.reportRunScore(id, score, mode) },
                        onGoToPipeline = { mainViewModel.selectTab(AppTab.PIPELINE) },
                    )
                }
            }
        }
    }
}
