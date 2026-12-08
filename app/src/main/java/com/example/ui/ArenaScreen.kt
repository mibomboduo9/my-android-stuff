package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EnemyType
import com.example.data.MultiplayerRoom
import com.example.data.PlayerProgress
import com.example.data.WeaponType
import com.example.game.SandboxWorldState
import com.example.game.computeCameraOrigin
import com.example.game.drawOpenWorldSandbox
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.CrimsonBlood
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.GoldCoin
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SandboxWorldScreen(
    worldState: SandboxWorldState,
    progress: PlayerProgress,
    unflushedKills: Int,
    unflushedCoins: Int,
    isSpawnerOpen: Boolean,
    isMultiplayerOpen: Boolean,
    activeRoom: MultiplayerRoom?,
    publicRooms: List<MultiplayerRoom>,
    multiplayerMessage: String?,
    isMultiplayerBusy: Boolean,
    currentUserId: String,
    isMuted: Boolean,
    isGuest: Boolean,
    onMoveInput: (Float, Float) -> Unit,
    onWorldTap: (Float, Float) -> Unit,
    onTriggerPrimaryAction: () -> Unit,
    onTriggerDash: () -> Unit,
    onSwitchTool: (WeaponType) -> Unit,
    onToggleSpawner: (Boolean) -> Unit,
    onToggleMultiplayer: (Boolean) -> Unit,
    onCreateRoom: (Boolean) -> Unit,
    onJoinRoom: (String) -> Unit,
    onLeaveRoom: () -> Unit,
    onOpenShop: () -> Unit,
    onCycleAiMode: () -> Unit,
    onCycleTimeOfDay: () -> Unit,
    onToggleAutoPopulate: () -> Unit,
    onSpawnEnemy: (EnemyType, Int) -> Unit,
    onSpawnChaosSquad: () -> Unit,
    onHealPlayer: () -> Unit,
    onClearWorld: () -> Unit,
    onToggleMute: () -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(enabled = isSpawnerOpen || isMultiplayerOpen) {
        if (isSpawnerOpen) onToggleSpawner(false)
        if (isMultiplayerOpen) onToggleMultiplayer(false)
    }

    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }
    val textMeasurer = rememberTextMeasurer()
    val dayParkBitmap = ImageBitmap.imageResource(id = R.drawable.img_park_plaza_day_1796713732563)
    val duskPlazaBitmap = ImageBitmap.imageResource(id = R.drawable.img_park_plaza_dusk_1796713732858)
    val latestWorldState by rememberUpdatedState(worldState)

    val shakeX = if (worldState.screenShake > 0.2f) {
        ((Random.nextFloat() - 0.5f) * worldState.screenShake).roundToInt()
    } else 0
    val shakeY = if (worldState.screenShake > 0.2f) {
        ((Random.nextFloat() - 0.5f) * worldState.screenShake).roundToInt()
    } else 0

    var tallyBump by remember { mutableStateOf(false) }
    LaunchedEffect(worldState.sessionStats.sessionKills) {
        if (worldState.sessionStats.sessionKills > 0) {
            tallyBump = true
        }
    }
    val tallyScale by animateFloatAsState(
        targetValue = if (tallyBump) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        finishedListener = { tallyBump = false },
        label = "tallyScale"
    )

    val liveTotalTally = progress.totalKills + unflushedKills
    val liveCoins = progress.coins + unflushedCoins

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(shakeX, shakeY) }
    ) {
        // 1. Unified Seamless Open-World Sandbox Canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewportSize = it }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val cam = computeCameraOrigin(
                            latestWorldState,
                            viewportSize.width.toFloat().coerceAtLeast(1f),
                            viewportSize.height.toFloat().coerceAtLeast(1f)
                        )
                        onWorldTap(cam.x + offset.x, cam.y + offset.y)
                    }
                }
                .testTag("sandbox_world_canvas")
        ) {
            drawOpenWorldSandbox(
                state = worldState,
                dayParkBitmap = dayParkBitmap,
                duskPlazaBitmap = duskPlazaBitmap,
                textMeasurer = textMeasurer
            )
        }

        // 2. Open-World HUD Overlay
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Row: Defeated Tally (Left) + Minimap & Sandbox/Co-Op Controls (Right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, CrimsonBlood.copy(alpha = 0.85f)),
                        modifier = Modifier
                            .scale(tallyScale)
                            .testTag("defeated_tally_hud")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.defeated_tally_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CrimsonBlood
                                )
                                Text(
                                    text = "${worldState.sessionStats.sessionKills}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(26.dp)
                                    .background(MaterialTheme.colorScheme.outline)
                            )
                            Column {
                                Text(
                                    text = "TOTAL TALLY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "$liveTotalTally",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(26.dp)
                                    .background(MaterialTheme.colorScheme.outline)
                            )
                            Column {
                                Text(
                                    text = "COINS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldCoin
                                )
                                Text(
                                    text = "$liveCoins",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = GoldCoin
                                )
                            }
                            if (worldState.comboCount >= 2) {
                                Surface(
                                    color = AmberAlert.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, AmberAlert)
                                ) {
                                    Text(
                                        text = "x${worldState.comboCount} COMBO",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AmberAlert,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = "${worldState.currentZoneName}  •  ${worldState.enemies.count { !it.isDying }} LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        if (activeRoom != null) {
                            Surface(
                                color = Color(0xCC064E3B),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, EmeraldReady)
                            ) {
                                Text(
                                    text = "CO-OP ${activeRoom.roomCode} • ${activeRoom.memberUids.size}/6 • TEAM KILLS: ${activeRoom.sharedKills}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFA7F3D0),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Right HUD Controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    OpenWorldMinimap(
                        worldState = worldState,
                        viewportSize = viewportSize
                    )

                    FilledTonalButton(
                        onClick = { onToggleMultiplayer(!isMultiplayerOpen) },
                        colors = if (activeRoom != null) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = EmeraldReady,
                                contentColor = Color(0xFF062016)
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("multiplayer_button")
                    ) {
                        Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (activeRoom != null) "${activeRoom.memberUids.size}/6" else "CO-OP",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Surface(
                        onClick = onCycleAiMode,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AmberAlert.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ai_mode_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 9.dp)
                        ) {
                            Text(
                                text = worldState.aiMode.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberAlert
                            )
                        }
                    }

                    Surface(
                        onClick = onCycleTimeOfDay,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("time_of_day_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WbSunny,
                                contentDescription = "Toggle Day or Dusk",
                                tint = GoldCoin,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = worldState.timeOfDay.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = { onToggleSpawner(!isSpawnerOpen) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("spawner_toggle_button")
                    ) {
                        Icon(Icons.Filled.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("SPAWN", style = MaterialTheme.typography.labelLarge)
                    }

                    FilledTonalButton(
                        onClick = onOpenShop,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("open_shop_button")
                    ) {
                        Icon(Icons.Filled.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("SHOP", style = MaterialTheme.typography.labelLarge)
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row {
                            IconButton(
                                onClick = onToggleMute,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("mute_button")
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isMuted) "Unmute sound" else "Mute sound",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = onSignOut,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                    contentDescription = if (isGuest) "Guest sign in menu" else "Account menu",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Row: Virtual Joystick (Left) + Tool Bar (Center) + Dash & Attack (Right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                VirtualJoystickPad(
                    onMoveInput = onMoveInput,
                    modifier = Modifier.testTag("virtual_joystick")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val unlocked = WeaponType.entries.filter { it.id in progress.unlockedWeapons }
                    for (tool in unlocked) {
                        val isSelected = tool == worldState.equippedTool
                        Surface(
                            onClick = { onSwitchTool(tool) },
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.94f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.2.dp,
                                if (isSelected) Color.White else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("tool_pill_${tool.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = tool.shortLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(126.dp)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("HERO HP", style = MaterialTheme.typography.labelSmall, color = EmeraldReady)
                                    Text("${worldState.playerHp}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                                Spacer(Modifier.height(3.dp))
                                LinearProgressIndicator(
                                    progress = { (worldState.playerHp / worldState.playerMaxHp.toFloat()).coerceIn(0f, 1f) },
                                    color = if (worldState.playerHp < 35) CrimsonBlood else EmeraldReady,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = onTriggerDash,
                            enabled = worldState.dashCooldown <= 0f,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 96.dp, minHeight = 48.dp)
                                .testTag("dash_button")
                        ) {
                            Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (worldState.dashCooldown > 0f) {
                                    "${String.format("%.1f", worldState.dashCooldown)}s"
                                } else "DASH",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    val primaryLabel = when (worldState.equippedTool) {
                        WeaponType.PISTOL -> "PUNCH"
                        WeaponType.DUAL_SMG -> "SLASH"
                        WeaponType.SHOTGUN -> if (worldState.grabbedEnemyId != null) "FLING!" else "GRAB"
                        WeaponType.RAIL_RIFLE -> "SMASH"
                        WeaponType.BLAST_LAUNCHER -> "BOMB"
                    }
                    Button(
                        onClick = onTriggerPrimaryAction,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (worldState.grabbedEnemyId != null) AmberAlert else CrimsonBlood,
                            contentColor = Color.White
                        ),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 92.dp, minHeight = 76.dp)
                            .testTag("primary_action_button")
                    ) {
                        Text(
                            text = primaryLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        // 3. Collapsible Sandbox Spawner Drawer
        AnimatedVisibility(
            visible = isSpawnerOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .safeDrawingPadding()
                .padding(end = 14.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                ),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                modifier = Modifier
                    .width(340.dp)
                    .testTag("sandbox_spawner_drawer")
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "OPEN-WORLD SPAWNER",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(
                            onClick = { onToggleSpawner(false) },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("close_spawner_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close spawner")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SpawnChip("Win 95", "spawn_win_95") { onSpawnEnemy(EnemyType.WIN_95, 1) }
                        SpawnChip("Win XP", "spawn_win_xp") { onSpawnEnemy(EnemyType.WIN_XP, 1) }
                        SpawnChip("Win 7", "spawn_win_7") { onSpawnEnemy(EnemyType.WIN_7, 1) }
                        SpawnChip("Win 11", "spawn_win_11") { onSpawnEnemy(EnemyType.WIN_11, 1) }
                        SpawnChip("Stickman x3", "spawn_stickman") { onSpawnEnemy(EnemyType.STICKMAN, 3) }
                        SpawnChip("BSOD Boss", "spawn_boss", isDanger = true) { onSpawnEnemy(EnemyType.BSOD_BOSS, 1) }
                    }

                    Button(
                        onClick = onSpawnChaosSquad,
                        colors = ButtonDefaults.buttonColors(containerColor = AmberAlert, contentColor = Color(0xFF0B1120)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("spawn_chaos_squad_button")
                    ) {
                        Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("SPAWN CHAOS SQUAD (x6)", style = MaterialTheme.typography.labelLarge)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onToggleAutoPopulate,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("toggle_autopopulate_button")
                        ) {
                            Text(
                                text = if (worldState.autoPopulate) "AUTO SPAWN: ON" else "AUTO SPAWN: OFF",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        FilledTonalButton(
                            onClick = onHealPlayer,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("heal_player_button")
                        ) {
                            Icon(Icons.Filled.Favorite, contentDescription = "Heal", tint = EmeraldReady, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("HEAL", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    OutlinedButton(
                        onClick = onClearWorld,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonBlood),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("clear_world_button")
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("CLEAR ALL ENEMIES", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // 4. Live Co-Op Multiplayer Lobby Overlay
        AnimatedVisibility(
            visible = isMultiplayerOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xA60B1120))
                .safeDrawingPadding()
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                MultiplayerLobbyCard(
                    isGuest = isGuest,
                    activeRoom = activeRoom,
                    publicRooms = publicRooms,
                    multiplayerMessage = multiplayerMessage,
                    isBusy = isMultiplayerBusy,
                    currentUserId = currentUserId,
                    onClose = { onToggleMultiplayer(false) },
                    onCreateRoom = onCreateRoom,
                    onJoinRoom = onJoinRoom,
                    onLeaveRoom = onLeaveRoom,
                    onSignInWithGoogle = onSignOut
                )
            }
        }
    }
}

@Composable
private fun MultiplayerLobbyCard(
    isGuest: Boolean,
    activeRoom: MultiplayerRoom?,
    publicRooms: List<MultiplayerRoom>,
    multiplayerMessage: String?,
    isBusy: Boolean,
    currentUserId: String,
    onClose: () -> Unit,
    onCreateRoom: (Boolean) -> Unit,
    onJoinRoom: (String) -> Unit,
    onLeaveRoom: () -> Unit,
    onSignInWithGoogle: () -> Unit
) {
    var codeInput by remember { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, EmeraldReady.copy(alpha = 0.75f)),
        modifier = Modifier
            .fillMaxWidth(0.76f)
            .fillMaxHeight(0.84f)
            .testTag("multiplayer_lobby_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Public, contentDescription = null, tint = EmeraldReady)
                    Text(
                        text = "ONLINE CO-OP SANDBOX",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("close_multiplayer_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close multiplayer lobby")
                }
            }

            if (multiplayerMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = multiplayerMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (isGuest) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Google Sign-In Required for Online Co-Op",
                        style = MaterialTheme.typography.titleLarge,
                        color = AmberAlert
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Sign in with Google to host or join live multiplayer rooms with up to 6 players, shared defeated tallies, and synchronized enemy spawns.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onSignInWithGoogle,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("multiplayer_google_signin_button")
                    ) {
                        Text("SWITCH TO GOOGLE SIGN-IN")
                    }
                }
            } else if (activeRoom != null) {
                // Active Co-Op Room View
                val isHost = activeRoom.hostUserId == currentUserId
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmeraldReady)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("ROOM CODE", style = MaterialTheme.typography.labelSmall, color = EmeraldReady)
                            Text(activeRoom.roomCode, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("TEAM KILLS", style = MaterialTheme.typography.labelSmall, color = CrimsonBlood)
                            Text("${activeRoom.sharedKills}", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("PLAYERS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text("${activeRoom.memberUids.size} / 6", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        }
                    }
                }

                Text("CONNECTED PLAYERS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(activeRoom.players.entries.toList(), key = { it.key }) { (uid, entry) ->
                        val pName = entry["name"] as? String ?: "Player"
                        val pKills = (entry["sessionKills"] as? Number)?.toInt() ?: 0
                        val pTool = WeaponType.fromId(entry["toolId"] as? String ?: WeaponType.PISTOL.id)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (uid == currentUserId) EmeraldReady else MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = pName + if (uid == activeRoom.hostUserId) " (HOST)" else "",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${pTool.shortLabel}  •  $pKills DEFEATED",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldCoin
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onClose,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("RESUME CO-OP")
                    }
                    OutlinedButton(
                        onClick = onLeaveRoom,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonBlood),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("leave_room_button")
                    ) {
                        Text(if (isHost) "CLOSE ROOM" else "LEAVE ROOM")
                    }
                }
            } else {
                // Create or Join Room Lobby
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Left: Host or Join by Code
                    Column(
                        modifier = Modifier
                            .weight(0.46f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("HOST NEW ROOM", style = MaterialTheme.typography.labelMedium, color = EmeraldReady)
                        Button(
                            onClick = { onCreateRoom(true) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldReady, contentColor = Color(0xFF062016)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("host_public_room_button")
                        ) {
                            Text("HOST PUBLIC ROOM")
                        }
                        OutlinedButton(
                            onClick = { onCreateRoom(false) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("host_private_room_button")
                        ) {
                            Text("HOST PRIVATE (CODE ONLY)")
                        }

                        Spacer(Modifier.height(4.dp))
                        Text("JOIN BY ROOM CODE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = codeInput,
                                onValueChange = { codeInput = it.uppercase().take(12) },
                                label = { Text("Code (e.g. PLZ7K2)") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("room_code_input")
                            )
                            Button(
                                onClick = { onJoinRoom(codeInput) },
                                enabled = !isBusy && codeInput.trim().length >= 4,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("join_by_code_button")
                            ) {
                                Text("JOIN")
                            }
                        }
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        }
                    }

                    // Right: Public Open Rooms List
                    Column(
                        modifier = Modifier
                            .weight(0.54f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("OPEN PUBLIC ROOMS", style = MaterialTheme.typography.labelMedium, color = GoldCoin)
                        if (publicRooms.isEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = "No public rooms open yet. Tap HOST PUBLIC ROOM to start a Co-Op Plaza!",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(publicRooms, key = { it.roomCode }) { room ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = "${room.roomCode} • ${room.hostName}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${room.memberUids.size}/6 Players • ${room.aiMode}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Button(
                                                onClick = { onJoinRoom(room.roomCode) },
                                                enabled = !isBusy && room.memberUids.size < 6,
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("join_room_${room.roomCode}")
                                            ) {
                                                Text("JOIN")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpawnChip(
    label: String,
    tag: String,
    isDanger: Boolean = false,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        colors = if (isDanger) {
            ButtonDefaults.filledTonalButtonColors(
                containerColor = CrimsonBlood.copy(alpha = 0.85f),
                contentColor = Color.White
            )
        } else {
            ButtonDefaults.filledTonalButtonColors()
        },
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(tag)
    ) {
        Text("+ $label", style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun VirtualJoystickPad(
    onMoveInput: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var thumbOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .size(118.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxR = (size.width / 2f) * 0.72f

                    fun updateFromPos(pos: Offset) {
                        val delta = pos - center
                        val dist = hypot(delta.x, delta.y)
                        val clamped = if (dist > maxR && dist > 0.001f) {
                            Offset(delta.x / dist * maxR, delta.y / dist * maxR)
                        } else {
                            delta
                        }
                        thumbOffset = clamped
                        onMoveInput((clamped.x / maxR).coerceIn(-1f, 1f), (clamped.y / maxR).coerceIn(-1f, 1f))
                    }

                    updateFromPos(down.position)
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) {
                            change.consume()
                            updateFromPos(change.position)
                        } else {
                            break
                        }
                    } while (true)
                    thumbOffset = Offset.Zero
                    onMoveInput(0f, 0f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(
                color = Color(0x990F172A),
                radius = r,
                center = center
            )
            drawCircle(
                color = Color(0xFF38BDF8).copy(alpha = 0.55f),
                radius = r - 2.dp.toPx(),
                center = center,
                style = Stroke(2.dp.toPx())
            )
            val thumbCenter = Offset(center.x + thumbOffset.x, center.y + thumbOffset.y)
            drawCircle(
                color = Color(0xFF38BDF8).copy(alpha = 0.90f),
                radius = r * 0.36f,
                center = thumbCenter
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.8f),
                radius = r * 0.16f,
                center = thumbCenter
            )
        }
    }
}

@Composable
private fun OpenWorldMinimap(
    worldState: SandboxWorldState,
    viewportSize: IntSize
) {
    Surface(
        color = Color(0xCC0B1120),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Canvas(
            modifier = Modifier
                .width(102.dp)
                .height(48.dp)
                .padding(4.dp)
        ) {
            val sx = size.width / worldState.worldWidth
            val sy = size.height / worldState.worldHeight

            // Camera viewport rectangle
            val cam = computeCameraOrigin(
                worldState,
                viewportSize.width.toFloat().coerceAtLeast(1f),
                viewportSize.height.toFloat().coerceAtLeast(1f)
            )
            drawRect(
                color = Color(0x6638BDF8),
                topLeft = Offset(cam.x * sx, cam.y * sy),
                size = Size(
                    (viewportSize.width * sx).coerceAtMost(size.width),
                    (viewportSize.height * sy).coerceAtMost(size.height)
                ),
                style = Stroke(1.dp.toPx())
            )

            // Enemies
            for (e in worldState.enemies) {
                if (e.isDying) continue
                val dotColor = if (e.type == EnemyType.BSOD_BOSS) Color(0xFFFACC15) else Color(0xFFEF4444)
                val dotR = if (e.type == EnemyType.BSOD_BOSS) 3.dp.toPx() else 2.dp.toPx()
                drawCircle(dotColor, dotR, Offset(e.x * sx, e.y * sy))
            }

            // Remote Co-Op Teammates (Emerald dots)
            for (rp in worldState.remotePlayers) {
                drawCircle(Color(0xFF10B981), 3.dp.toPx(), Offset(rp.x * sx, rp.y * sy))
            }

            // Local Player dot (Cyan)
            drawCircle(
                color = Color(0xFF38BDF8),
                radius = 3.2.dp.toPx(),
                center = Offset(worldState.playerX * sx, worldState.playerY * sy)
            )
        }
    }
}
