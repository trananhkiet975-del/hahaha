package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.firebase.configureAppCheck
import com.example.ui.screens.AutoPlayScreen
import com.example.ui.screens.FootballCoachScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightBg
import com.example.ui.theme.OnCyan
import com.example.ui.theme.PlayForgeTheme
import com.example.ui.theme.SurfaceSlate
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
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

        // PlayForge is a dark-only experience: always use light system-bar icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        setContent {
            PlayForgeTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MidnightBg) {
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
            currentUserId = "offline_player",
            isSignedIn = false,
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
    key(user?.uid ?: "offline_player") {
        AuthenticatedShell(
            currentUserId = user?.uid ?: "offline_player",
            isSignedIn = user != null,
        )
    }
}

@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    isSignedIn: Boolean,
) {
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

                val db: FirebaseFirestore? = if (!isSignedIn) {
                    null
                } else {
                    try {
                        if (FirebaseApp.getApps(app).isEmpty()) {
                            null
                        } else if (databaseId.isNotEmpty() && databaseId != "(default)") {
                            FirebaseFirestore.getInstance(databaseId)
                        } else {
                            FirebaseFirestore.getInstance()
                        }
                    } catch (e: Exception) {
                        Log.w("MainActivity", "Chạy Offline không dùng Firestore: ${e.message}")
                        null
                    }
                }

                MainViewModel.create(app, db, currentUserId)
            }
        },
    )

    LaunchedEffect(mainViewModel) { mainViewModel.activate() }

    val currentTab by mainViewModel.currentTab.collectAsStateWithLifecycle()
    val statusBanner by mainViewModel.statusBanner.collectAsStateWithLifecycle()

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
            Triple(AppTab.COACH, Icons.Filled.EmojiEvents, Icons.Outlined.EmojiEvents),
        )
    }

    val configuration = LocalConfiguration.current
    val useRail = configuration.screenWidthDp >= 700

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MidnightBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!useRail) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceSlate.copy(alpha = 0.98f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        ElectricCyan.copy(alpha = 0.65f),
                                        EmeraldMint.copy(alpha = 0.65f),
                                        Color.Transparent,
                                    ),
                                ),
                            ),
                    )
                    NavigationBar(
                        containerColor = Color.Transparent,
                        tonalElevation = 0.dp,
                    ) {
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
                                label = {
                                    Text(
                                        text = tab.labelVi,
                                        maxLines = 1,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = OnCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextMuted,
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                            )
                        }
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
                    header = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Brush.linearGradient(listOf(ElectricCyan, EmeraldMint))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SportsSoccer,
                                    contentDescription = "PlayForge",
                                    tint = OnCyan,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "PLAYFORGE",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.4.sp,
                            )
                        }
                    },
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
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = OnCyan,
                                selectedTextColor = ElectricCyan,
                                indicatorColor = ElectricCyan,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextMuted,
                            ),
                            modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Crossfade(targetState = currentTab, label = "mainTab") { tab ->
                    when (tab) {
                        AppTab.AUTOPLAY -> AutoPlayScreen(
                            onOpenCoach = { mainViewModel.selectTab(AppTab.COACH) },
                            onSyncCloudNow = { mainViewModel.syncCareerNow() },
                        )
                        AppTab.COACH -> FootballCoachScreen()
                    }
                }
            }
        }
    }
}
