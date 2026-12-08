package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.signOutUser
import com.example.data.CloudProgressSource
import com.example.data.GuestProgressSource
import com.example.data.PlayerProgressRepository
import com.example.game.GameEngineViewModel
import com.example.game.ProgressUiState
import com.example.game.ScreenDestination
import com.example.ui.ArenaScreen
import com.example.ui.CommandHubScreen
import com.example.ui.WeaponShopScreen
import com.example.ui.theme.PlazaBlitzTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Immersive landscape experience
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController.hide(WindowInsetsCompat.Type.navigationBars())

        setContent {
            PlazaBlitzTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
fun AppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var sessionStarted by remember { mutableStateOf(false) }
    var isGuestMode by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser == null && !isGuestMode) {
                sessionStarted = false
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    when {
        sessionStarted && !isGuestMode && user != null -> {
            key(user.uid) {
                PlazaBlitzGameShell(
                    currentUserId = user.uid,
                    userEmail = user.email,
                    isGuest = false,
                    onExitGuestToSignIn = {
                        sessionStarted = false
                        isGuestMode = false
                    }
                )
            }
        }
        sessionStarted && isGuestMode -> {
            key(GuestProgressSource.GUEST_USER_ID) {
                PlazaBlitzGameShell(
                    currentUserId = GuestProgressSource.GUEST_USER_ID,
                    userEmail = null,
                    isGuest = true,
                    onExitGuestToSignIn = {
                        sessionStarted = false
                        isGuestMode = false
                    }
                )
            }
        }
        else -> {
            AuthScreen(
                cachedUserEmail = user?.email,
                onContinueCachedUser = {
                    if (Firebase.auth.currentUser != null) {
                        isGuestMode = false
                        sessionStarted = true
                    }
                },
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                    isGuestMode = false
                    sessionStarted = true
                },
                onPlayAsGuest = {
                    isGuestMode = true
                    sessionStarted = true
                }
            )
        }
    }
}

@Composable
private fun PlazaBlitzGameShell(
    currentUserId: String,
    userEmail: String?,
    isGuest: Boolean,
    onExitGuestToSignIn: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: GameEngineViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val progressSource = if (isGuest) {
                    GuestProgressSource(app)
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    CloudProgressSource(PlayerProgressRepository(db), currentUserId)
                }
                GameEngineViewModel(
                    progressSource = progressSource,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val progressState by viewModel.progressState.collectAsStateWithLifecycle()
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val arenaState by viewModel.arenaState.collectAsStateWithLifecycle()
    val selectedShopWeapon by viewModel.selectedShopWeapon.collectAsStateWithLifecycle()
    val shopMessage by viewModel.shopMessage.collectAsStateWithLifecycle()
    val isMuted by viewModel.isMuted.collectAsStateWithLifecycle()

    when (val state = progressState) {
        ProgressUiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Syncing Armory & Stage Progress...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is ProgressUiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Cloud Sync Error",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { viewModel.retryInitialSync() },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Retry Sync")
                    }
                }
            }
        }

        is ProgressUiState.Ready -> {
            val progress = state.progress
            when (screen) {
                ScreenDestination.HUB -> {
                    CommandHubScreen(
                        progress = progress,
                        userEmail = userEmail,
                        isGuest = isGuest,
                        onStartStage = { stageNum -> viewModel.startStage(stageNum) },
                        onOpenShop = { viewModel.openShop() },
                        onSignOut = {
                            if (isGuest) {
                                onExitGuestToSignIn()
                            } else {
                                signOutUser(credentialManager = credentialManager, scope = scope)
                            }
                        }
                    )
                }

                ScreenDestination.SHOP -> {
                    WeaponShopScreen(
                        progress = progress,
                        selectedWeapon = selectedShopWeapon,
                        shopMessage = shopMessage,
                        onSelectWeapon = { viewModel.selectShopWeapon(it) },
                        onBuyOrEquip = { viewModel.buyOrEquipWeapon(it) },
                        onUpgradeStat = { weapon, stat -> viewModel.upgradeWeaponStat(weapon, stat) },
                        onBack = { viewModel.closeShopToHub() }
                    )
                }

                ScreenDestination.ARENA -> {
                    val activeArena = arenaState
                    if (activeArena == null) {
                        CommandHubScreen(
                            progress = progress,
                            userEmail = userEmail,
                            isGuest = isGuest,
                            onStartStage = { stageNum -> viewModel.startStage(stageNum) },
                            onOpenShop = { viewModel.openShop() },
                            onSignOut = {
                                if (isGuest) {
                                    onExitGuestToSignIn()
                                } else {
                                    signOutUser(credentialManager = credentialManager, scope = scope)
                                }
                            }
                        )
                    } else {
                        ArenaScreen(
                            arenaState = activeArena,
                            progress = progress,
                            isMuted = isMuted,
                            onAimAndFire = { x, y, firing -> viewModel.setAimAndFire(x, y, firing) },
                            onStopFiring = { viewModel.stopFiring() },
                            onSwitchWeapon = { viewModel.switchArenaWeapon(it) },
                            onReload = { viewModel.triggerReload() },
                            onToggleMute = { viewModel.toggleMute() },
                            onPause = { viewModel.pauseArena() },
                            onResume = { viewModel.resumeArena() },
                            onRetry = { viewModel.startStage(activeArena.stage.stageNumber) },
                            onNextStage = {
                                val next = (activeArena.stage.stageNumber + 1).coerceAtMost(6)
                                viewModel.startStage(next)
                            },
                            onOpenShop = { viewModel.exitArenaToShop() },
                            onExitToHub = { viewModel.exitArenaToHub() }
                        )
                    }
                }
            }
        }
    }
}
