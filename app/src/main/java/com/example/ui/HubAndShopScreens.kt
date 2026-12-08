package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PlayerProgress
import com.example.data.StageCatalog
import com.example.data.StageConfig
import com.example.data.WeaponType
import com.example.game.GameEngineViewModel
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.CrimsonBlood
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.GoldCoin

@Composable
fun CommandHubScreen(
    progress: PlayerProgress,
    userEmail: String?,
    isGuest: Boolean = false,
    onStartStage: (Int) -> Unit,
    onOpenShop: () -> Unit,
    onSignOut: () -> Unit
) {
    val equipped = WeaponType.fromId(progress.equippedWeaponId)

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_park_plaza_day_1796713732563),
            contentDescription = "City park plaza background",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xEB0B1120),
                            Color(0xD40B1120),
                            Color(0xDF0B1120)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_name).uppercase(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, GoldCoin.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = "${progress.coins} COINS",
                            style = MaterialTheme.typography.labelLarge,
                            color = GoldCoin,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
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
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onOpenShop,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("open_shop_button")
                    ) {
                        Icon(Icons.Filled.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.weapon_shop), style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = if (isGuest) "Sign in with Google" else "Sign out", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isGuest) "GUEST • SIGN IN" else (userEmail?.substringBefore("@")?.take(12) ?: stringResource(R.string.sign_out)),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Main Two-Column Landscape Content
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left Pane: Equipped Weapon + Enemy Tally Breakdown
                Card(
                    modifier = Modifier
                        .weight(0.36f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "EQUIPPED LOADOUT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = equipped.displayName,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "DMG Lv${progress.damageLevel(equipped.id)} • RATE Lv${progress.fireRateLevel(equipped.id)} • MAG Lv${progress.capacityLevel(equipped.id)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "ENEMY KILL TALLY",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonBlood
                            )
                            KillTallyRow("Windows 95", progress.killsWin95)
                            KillTallyRow("Windows XP", progress.killsWinXp)
                            KillTallyRow("Windows 7", progress.killsWin7)
                            KillTallyRow("Windows 11", progress.killsWin11)
                            KillTallyRow("Stickmen", progress.killsStickman)
                            KillTallyRow("BSOD Bosses", progress.killsBoss)
                        }
                    }
                }

                // Right Pane: Stage Campaign Selector
                Column(
                    modifier = Modifier
                        .weight(0.64f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CITY PARK & PLAZA STAGES",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Unlocked ${progress.highestUnlockedStage} / 6",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    LazyRow(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(end = 8.dp)
                    ) {
                        items(StageCatalog.stages, key = { it.stageNumber }) { stage ->
                            val isUnlocked = stage.stageNumber <= progress.highestUnlockedStage
                            val stars = progress.starsForStage(stage.stageNumber)
                            StageCard(
                                stage = stage,
                                isUnlocked = isUnlocked,
                                stars = stars,
                                onDeploy = { onStartStage(stage.stageNumber) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KillTallyRow(label: String, count: Long) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun StageCard(
    stage: StageConfig,
    isUnlocked: Boolean,
    stars: Int,
    onDeploy: () -> Unit
) {
    val thumbRes = if (stage.isDuskBackdrop) {
        R.drawable.img_park_plaza_dusk_1796713732858
    } else {
        R.drawable.img_park_plaza_day_1796713732563
    }

    Card(
        modifier = Modifier
            .width(235.dp)
            .fillMaxHeight(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (isUnlocked) 0.94f else 0.68f)
        ),
        border = BorderStroke(
            1.2.dp,
            if (isUnlocked) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp)
                        .clip(RoundedCornerShape(10.dp))
                ) {
                    Image(
                        painter = painterResource(id = thumbRes),
                        contentDescription = stage.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        color = Color(0xCC0F172A),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "STAGE ${stage.stageNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    if (!isUnlocked) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0x990B1120)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Locked stage",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = stage.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stage.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${stage.targetKills} Targets",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrimsonBlood
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (s in 1..3) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = if (s <= stars) GoldCoin else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Button(
                    onClick = onDeploy,
                    enabled = isUnlocked,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (stage.hasBoss) CrimsonBlood else MaterialTheme.colorScheme.primary,
                        contentColor = if (stage.hasBoss) Color.White else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("deploy_stage_${stage.stageNumber}")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isUnlocked) stringResource(R.string.deploy_stage).uppercase() else "LOCKED",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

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
    val capLv = progress.capacityLevel(selectedWeapon.id)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Armory Header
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
                            contentDescription = "Back to hub",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = "WEAPON SHOP & UPGRADES",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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

            // Two-Pane Shop Body
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left Pane: Weapon List
                LazyColumn(
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight(),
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
                                .defaultMinSize(minHeight = 56.dp)
                                .clickable { onSelectWeapon(weapon) }
                                .testTag("shop_item_${weapon.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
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

                // Right Pane: Weapon Details & Upgrade Tiers
                Card(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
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

                            Spacer(Modifier.height(16.dp))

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
                            Spacer(Modifier.height(10.dp))
                            UpgradeStatRow(
                                label = "Fire Rate",
                                valueText = "${selectedWeapon.cooldownForLevel(rateLv)}ms",
                                level = rateLv,
                                cost = selectedWeapon.upgradeCost(rateLv),
                                enabled = isUnlocked && rateLv < 5 && progress.coins >= selectedWeapon.upgradeCost(rateLv),
                                isUnlocked = isUnlocked,
                                testTag = "upgrade_firerate_button",
                                onUpgrade = { onUpgradeStat(selectedWeapon, GameEngineViewModel.WeaponStat.FIRE_RATE) }
                            )
                            Spacer(Modifier.height(10.dp))
                            UpgradeStatRow(
                                label = "Mag Capacity",
                                valueText = "${selectedWeapon.magSizeForLevel(capLv)} RDS",
                                level = capLv,
                                cost = selectedWeapon.upgradeCost(capLv),
                                enabled = isUnlocked && capLv < 5 && progress.coins >= selectedWeapon.upgradeCost(capLv),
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
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                Spacer(Modifier.height(6.dp))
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
