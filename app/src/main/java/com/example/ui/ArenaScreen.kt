package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PlayerProgress
import com.example.data.WeaponType
import com.example.game.ArenaUiState
import com.example.game.BattleOutcome
import com.example.game.drawArenaBattlefield
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.CrimsonBlood
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.GoldCoin
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
fun ArenaScreen(
    arenaState: ArenaUiState,
    progress: PlayerProgress,
    isMuted: Boolean,
    onAimAndFire: (Float, Float, Boolean) -> Unit,
    onStopFiring: () -> Unit,
    onSwitchWeapon: (WeaponType) -> Unit,
    onReload: () -> Unit,
    onToggleMute: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onNextStage: () -> Unit,
    onOpenShop: () -> Unit,
    onExitToHub: () -> Unit
) {
    BackHandler {
        when (arenaState.outcome) {
            BattleOutcome.ACTIVE -> onPause()
            BattleOutcome.PAUSED -> onResume()
            BattleOutcome.VICTORY, BattleOutcome.DEFEAT -> onExitToHub()
        }
    }

    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }
    val textMeasurer = rememberTextMeasurer()

    val shakeX = if (arenaState.screenShake > 0.2f) {
        ((Random.nextFloat() - 0.5f) * arenaState.screenShake).roundToInt()
    } else 0
    val shakeY = if (arenaState.screenShake > 0.2f) {
        ((Random.nextFloat() - 0.5f) * arenaState.screenShake).roundToInt()
    } else 0

    // Bump scale on kill tally change
    var tallyBump by remember { mutableStateOf(false) }
    LaunchedEffect(arenaState.sessionStats.stageKills) {
        if (arenaState.sessionStats.stageKills > 0) {
            tallyBump = true
        }
    }
    val tallyScale by animateFloatAsState(
        targetValue = if (tallyBump) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        finishedListener = { tallyBump = false },
        label = "tallyScale"
    )

    val backdropRes = if (arenaState.stage.isDuskBackdrop) {
        R.drawable.img_park_plaza_dusk_1796713732858
    } else {
        R.drawable.img_park_plaza_day_1796713732563
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(shakeX, shakeY) }
    ) {
        // 1. Realistic City Park & Plaza Backdrop
        Image(
            painter = painterResource(id = backdropRes),
            contentDescription = "Realistic city park and plaza arena",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle atmospheric vignette so cartoon targets & crimson blood pop clearly
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x450B1120),
                            Color.Transparent,
                            Color(0x550B1120)
                        )
                    )
                )
        )

        // 2. Interactive Battlefield Canvas (Tap or Drag-to-Aim Shooter)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewportSize = it }
                .pointerInput(arenaState.outcome) {
                    if (arenaState.outcome != BattleOutcome.ACTIVE) return@pointerInput
                    detectTapGestures { offset ->
                        val nx = offset.x / viewportSize.width.coerceAtLeast(1)
                        val ny = offset.y / viewportSize.height.coerceAtLeast(1)
                        onAimAndFire(nx, ny, true)
                        onStopFiring()
                    }
                }
                .pointerInput(arenaState.outcome) {
                    if (arenaState.outcome != BattleOutcome.ACTIVE) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset ->
                            val nx = offset.x / viewportSize.width.coerceAtLeast(1)
                            val ny = offset.y / viewportSize.height.coerceAtLeast(1)
                            onAimAndFire(nx, ny, true)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val nx = change.position.x / viewportSize.width.coerceAtLeast(1)
                            val ny = change.position.y / viewportSize.height.coerceAtLeast(1)
                            onAimAndFire(nx, ny, true)
                        },
                        onDragEnd = { onStopFiring() },
                        onDragCancel = { onStopFiring() }
                    )
                }
                .testTag("arena_battle_canvas")
        ) {
            drawArenaBattlefield(state = arenaState, textMeasurer = textMeasurer)
        }

        // 3. Top & Bottom Tactical HUD (Safe-drawing padded)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top HUD Row: Defeated Tally (Left) + Defense & Controls (Right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // ALWAYS-VISIBLE DEFEATED ENEMIES TALLY CARD
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.8f)),
                    modifier = Modifier
                        .scale(tallyScale)
                        .testTag("defeated_tally_hud")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.defeated_tally_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonBlood
                            )
                            Text(
                                text = "${arenaState.sessionStats.stageKills} / ${arenaState.stage.targetKills}",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(28.dp)
                                .background(MaterialTheme.colorScheme.outline)
                        )
                        Column {
                            Text(
                                text = "TOTAL TALLY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${progress.totalKills + arenaState.sessionStats.stageKills}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(28.dp)
                                .background(MaterialTheme.colorScheme.outline)
                        )
                        Column {
                            Text(
                                text = "COINS",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldCoin
                            )
                            Text(
                                text = "+${arenaState.sessionStats.coinsEarned}",
                                style = MaterialTheme.typography.titleMedium,
                                color = GoldCoin
                            )
                        }
                        if (arenaState.comboCount >= 2) {
                            Surface(
                                color = AmberAlert.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, AmberAlert)
                            ) {
                                Text(
                                    text = "x${arenaState.comboCount} COMBO",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberAlert,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Right HUD: Stage Info + Defense Integrity + Audio/Pause
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .width(168.dp)
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = "Defense Integrity",
                                        tint = if (arenaState.defenseHp <= 30) CrimsonBlood else EmeraldReady,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "STAGE ${arenaState.stage.stageNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${arenaState.defenseHp}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (arenaState.defenseHp <= 30) CrimsonBlood else EmeraldReady
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { (arenaState.defenseHp / arenaState.maxDefenseHp.toFloat()).coerceIn(0f, 1f) },
                                color = if (arenaState.defenseHp <= 30) CrimsonBlood else EmeraldReady,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(12.dp),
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
                                onClick = onPause,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("pause_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Pause,
                                    contentDescription = "Pause game",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Tactical Bar: Unlocked Weapon Quick-Swap + Ammo + Reload
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val unlocked = WeaponType.entries.filter { it.id in progress.unlockedWeapons }
                    for (weapon in unlocked) {
                        val isSelected = weapon == arenaState.equippedWeapon
                        Surface(
                            onClick = { onSwitchWeapon(weapon) },
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.2.dp,
                                if (isSelected) Color.White else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("weapon_pill_${weapon.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = weapon.displayName.split(" ").last().uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = arenaState.equippedWeapon.displayName.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (arenaState.isReloading) {
                                    "RELOADING ${(arenaState.reloadProgress * 100).toInt()}%"
                                } else {
                                    "AMMO ${arenaState.ammoInMag} / ${arenaState.maxMagSize}"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (arenaState.ammoInMag <= 2) CrimsonBlood else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = onReload,
                        enabled = !arenaState.isReloading && arenaState.ammoInMag < arenaState.maxMagSize,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("reload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Reload weapon",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.reload_label),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // 4. Pause / Victory / Defeat Modal Overlays
        if (arenaState.outcome != BattleOutcome.ACTIVE) {
            ArenaOutcomeOverlay(
                arenaState = arenaState,
                onResume = onResume,
                onRetry = onRetry,
                onNextStage = onNextStage,
                onOpenShop = onOpenShop,
                onExitToHub = onExitToHub
            )
        }
    }
}

@Composable
private fun ArenaOutcomeOverlay(
    arenaState: ArenaUiState,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onNextStage: () -> Unit,
    onOpenShop: () -> Unit,
    onExitToHub: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB80B1120))
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                1.5.dp,
                when (arenaState.outcome) {
                    BattleOutcome.VICTORY -> EmeraldReady
                    BattleOutcome.DEFEAT -> CrimsonBlood
                    else -> MaterialTheme.colorScheme.primary
                }
            ),
            modifier = Modifier.fillMaxWidth(0.68f)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = when (arenaState.outcome) {
                        BattleOutcome.VICTORY -> stringResource(R.string.stage_clear_title)
                        BattleOutcome.DEFEAT -> stringResource(R.string.stage_failed_title)
                        else -> stringResource(R.string.paused_title)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = when (arenaState.outcome) {
                        BattleOutcome.VICTORY -> EmeraldReady
                        BattleOutcome.DEFEAT -> CrimsonBlood
                        else -> MaterialTheme.colorScheme.primary
                    }
                )

                if (arenaState.outcome == BattleOutcome.VICTORY) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (star in 1..3) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = if (star <= arenaState.sessionStats.starsEarned) GoldCoin else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                val s = arenaState.sessionStats
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatBadge("DEFEATED", "${s.stageKills}", MaterialTheme.colorScheme.primary)
                    StatBadge("COINS", "+${s.coinsEarned}", GoldCoin)
                    StatBadge("MAX COMBO", "x${s.maxCombo}", AmberAlert)
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Win95: ${s.killsWin95}  •  WinXP: ${s.killsWinXp}  •  Win7: ${s.killsWin7}  •  Win11: ${s.killsWin11}  •  Stickmen: ${s.killsStickman}" +
                        if (s.killsBoss > 0) "  •  Boss: ${s.killsBoss}" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    when (arenaState.outcome) {
                        BattleOutcome.PAUSED -> {
                            Button(
                                onClick = onResume,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("resume_button")
                            ) {
                                Text(stringResource(R.string.resume_game))
                            }
                            OutlinedButton(
                                onClick = onRetry,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(stringResource(R.string.retry_stage))
                            }
                            OutlinedButton(
                                onClick = onExitToHub,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(stringResource(R.string.back_to_hub))
                            }
                        }

                        BattleOutcome.VICTORY -> {
                            if (arenaState.stage.stageNumber < 6) {
                                Button(
                                    onClick = onNextStage,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldReady, contentColor = Color(0xFF062016)),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("next_stage_button")
                                ) {
                                    Text(stringResource(R.string.next_stage))
                                }
                            }
                            FilledTonalButton(
                                onClick = onOpenShop,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("victory_shop_button")
                            ) {
                                Icon(Icons.Filled.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.weapon_shop))
                            }
                            OutlinedButton(
                                onClick = onExitToHub,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(stringResource(R.string.back_to_hub))
                            }
                        }

                        BattleOutcome.DEFEAT -> {
                            Button(
                                onClick = onRetry,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonBlood),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("retry_button")
                            ) {
                                Text(stringResource(R.string.retry_stage))
                            }
                            FilledTonalButton(
                                onClick = onOpenShop,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Filled.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.weapon_shop))
                            }
                            OutlinedButton(
                                onClick = onExitToHub,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(stringResource(R.string.back_to_hub))
                            }
                        }

                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, value: String, color: Color) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, color = color)
        }
    }
}
