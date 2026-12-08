package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PlayerProgress
import com.example.data.WeaponType
import com.example.game.GameEngineViewModel
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.CrimsonBlood
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.GoldCoin

@Composable
fun WeaponShopScreen(
    progress: PlayerProgress,
    selectedWeapon: WeaponType,
    shopMessage: String?,
    onSelectWeapon: (WeaponType) -> Unit,
    onBuyOrEquip: (WeaponType) -> Unit,
    onUpgradeStat: (WeaponType, GameEngineViewModel.WeaponStat) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val isUnlocked = selectedWeapon.id in progress.unlockedWeapons
    val isEquipped = progress.equippedWeaponId == selectedWeapon.id
    val dmgLv = progress.damageLevel(selectedWeapon.id)
    val rateLv = progress.fireRateLevel(selectedWeapon.id)
    val reachLv = progress.capacityLevel(selectedWeapon.id)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEE0B1120))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Sandbox Armory Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("shop_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to open world",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = "SANDBOX TOOL SHOP & TALLY",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (shopMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = shopMessage,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CrimsonBlood.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = "DEFEATED: ${progress.totalKills}",
                            style = MaterialTheme.typography.labelLarge,
                            color = CrimsonBlood,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, GoldCoin.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = "${progress.coins} COINS",
                            style = MaterialTheme.typography.labelLarge,
                            color = GoldCoin,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Two-Pane Body
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left Pane: Sandbox Tool List + Lifetime Kill Tally Breakdown
                Column(
                    modifier = Modifier
                        .weight(0.40f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(WeaponType.entries, key = { it.id }) { weapon ->
                            val owned = weapon.id in progress.unlockedWeapons
                            val equipped = progress.equippedWeaponId == weapon.id
                            val active = weapon == selectedWeapon
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.5.dp,
                                    when {
                                        active -> MaterialTheme.colorScheme.primary
                                        equipped -> EmeraldReady
                                        else -> MaterialTheme.colorScheme.outline
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .clickable { onSelectWeapon(weapon) }
                                    .testTag("shop_item_${weapon.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = weapon.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = when {
                                                equipped -> "EQUIPPED"
                                                owned -> "OWNED"
                                                else -> "UNLOCK: ${weapon.unlockCost} COINS"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                equipped -> EmeraldReady
                                                owned -> MaterialTheme.colorScheme.primary
                                                else -> GoldCoin
                                            }
                                        )
                                    }
                                    if (equipped) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = "Equipped", tint = EmeraldReady)
                                    } else if (!owned) {
                                        Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = AmberAlert)
                                    }
                                }
                            }
                        }
                    }

                    // Compact Enemy Kill Breakdown Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "LIFETIME TALLY",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonBlood
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Win 95: ${progress.killsWin95}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Win XP: ${progress.killsWinXp}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Win 7: ${progress.killsWin7}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Win 11: ${progress.killsWin11}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Stickmen: ${progress.killsStickman}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("BSOD: ${progress.killsBoss}", style = MaterialTheme.typography.labelSmall, color = GoldCoin)
                            }
                        }
                    }
                }

                // Right Pane: Selected Tool Details & Upgrade Tiers
                Card(
                    modifier = Modifier
                        .weight(0.60f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedWeapon.displayName.uppercase(),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = selectedWeapon.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Button(
                                    onClick = { onBuyOrEquip(selectedWeapon) },
                                    enabled = !isEquipped,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isUnlocked) EmeraldReady else GoldCoin,
                                        contentColor = Color(0xFF090D16)
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("shop_action_button")
                                ) {
                                    Text(
                                        text = when {
                                            isEquipped -> stringResource(R.string.equipped_weapon).uppercase()
                                            isUnlocked -> stringResource(R.string.equip_weapon).uppercase()
                                            else -> "UNLOCK (${selectedWeapon.unlockCost})"
                                        },
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            UpgradeStatRow(
                                label = "Damage",
                                valueText = "${selectedWeapon.damageForLevel(dmgLv)} DMG",
                                level = dmgLv,
                                cost = selectedWeapon.upgradeCost(dmgLv),
                                enabled = isUnlocked && dmgLv < 5 && progress.coins >= selectedWeapon.upgradeCost(dmgLv),
                                isUnlocked = isUnlocked,
                                testTag = "upgrade_damage_button",
                                onUpgrade = { onUpgradeStat(selectedWeapon, GameEngineViewModel.WeaponStat.DAMAGE) }
                            )
                            Spacer(Modifier.height(9.dp))
                            UpgradeStatRow(
                                label = "Attack Speed",
                                valueText = "${selectedWeapon.cooldownForLevel(rateLv)}ms",
                                level = rateLv,
                                cost = selectedWeapon.upgradeCost(rateLv),
                                enabled = isUnlocked && rateLv < 5 && progress.coins >= selectedWeapon.upgradeCost(rateLv),
                                isUnlocked = isUnlocked,
                                testTag = "upgrade_firerate_button",
                                onUpgrade = { onUpgradeStat(selectedWeapon, GameEngineViewModel.WeaponStat.FIRE_RATE) }
                            )
                            Spacer(Modifier.height(9.dp))
                            UpgradeStatRow(
                                label = "Reach / Radius",
                                valueText = "${selectedWeapon.reachForLevel(reachLv).toInt()} px",
                                level = reachLv,
                                cost = selectedWeapon.upgradeCost(reachLv),
                                enabled = isUnlocked && reachLv < 5 && progress.coins >= selectedWeapon.upgradeCost(reachLv),
                                isUnlocked = isUnlocked,
                                testTag = "upgrade_capacity_button",
                                onUpgrade = { onUpgradeStat(selectedWeapon, GameEngineViewModel.WeaponStat.CAPACITY) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpgradeStatRow(
    label: String,
    valueText: String,
    level: Int,
    cost: Int,
    enabled: Boolean,
    isUnlocked: Boolean,
    testTag: String,
    onUpgrade: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("$valueText • Lv $level/5", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(5.dp))
                LinearProgressIndicator(
                    progress = { level / 5f },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                )
            }

            Button(
                onClick = onUpgrade,
                enabled = enabled,
                modifier = Modifier
                    .defaultMinSize(minWidth = 112.dp, minHeight = 48.dp)
                    .testTag(testTag)
            ) {
                Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = when {
                        !isUnlocked -> "LOCKED"
                        level >= 5 -> "MAX"
                        else -> "$cost"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
