package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class EnemyType(
    val id: String,
    val displayName: String,
    val shortTag: String,
    val baseHp: Int,
    val speedPerSec: Float,
    val coinReward: Int,
    val damageToDefense: Int,
    val scaleFactor: Float
) {
    STICKMAN(
        id = "stickman",
        displayName = "Stickman",
        shortTag = "STICK",
        baseHp = 60,
        speedPerSec = 0.145f,
        coinReward = 12,
        damageToDefense = 10,
        scaleFactor = 0.92f
    ),
    WIN_95(
        id = "win_95",
        displayName = "Windows 95",
        shortTag = "WIN 95",
        baseHp = 105,
        speedPerSec = 0.095f,
        coinReward = 18,
        damageToDefense = 14,
        scaleFactor = 1.0f
    ),
    WIN_XP(
        id = "win_xp",
        displayName = "Windows XP",
        shortTag = "WIN XP",
        baseHp = 135,
        speedPerSec = 0.11f,
        coinReward = 24,
        damageToDefense = 16,
        scaleFactor = 1.05f
    ),
    WIN_7(
        id = "win_7",
        displayName = "Windows 7",
        shortTag = "WIN 7",
        baseHp = 175,
        speedPerSec = 0.10f,
        coinReward = 32,
        damageToDefense = 20,
        scaleFactor = 1.1f
    ),
    WIN_11(
        id = "win_11",
        displayName = "Windows 11",
        shortTag = "WIN 11",
        baseHp = 210,
        speedPerSec = 0.125f,
        coinReward = 40,
        damageToDefense = 22,
        scaleFactor = 1.08f
    ),
    BSOD_BOSS(
        id = "bsod_boss",
        displayName = "BSOD Error Boss",
        shortTag = "BSOD BOSS",
        baseHp = 950,
        speedPerSec = 0.048f,
        coinReward = 200,
        damageToDefense = 50,
        scaleFactor = 1.68f
    )
}

enum class InjuryStatus(val label: String) {
    HEALTHY("HEALTHY"),
    INJURED("INJURED"),
    BLEEDING("BLEEDING"),
    CRITICAL("CRITICAL!")
}

enum class WeaponType(
    val id: String,
    val displayName: String,
    val description: String,
    val unlockCost: Int,
    val baseDamage: Int,
    val baseCooldownMs: Long,
    val baseMagSize: Int,
    val reloadMs: Long,
    val pellets: Int,
    val hitRadiusNormalized: Float,
    val splashRadiusNormalized: Float,
    val piercesTargets: Boolean
) {
    PISTOL(
        id = "pistol",
        displayName = "9mm Tactical Pistol",
        description = "Crisp semi-auto sidearm. Reliable accuracy and fast reload.",
        unlockCost = 0,
        baseDamage = 42,
        baseCooldownMs = 210L,
        baseMagSize = 12,
        reloadMs = 950L,
        pellets = 1,
        hitRadiusNormalized = 0.075f,
        splashRadiusNormalized = 0f,
        piercesTargets = false
    ),
    DUAL_SMG(
        id = "dual_smg",
        displayName = "Dual Vector SMGs",
        description = "High-rate twin bullet hose built to shred rushing stickmen.",
        unlockCost = 140,
        baseDamage = 26,
        baseCooldownMs = 95L,
        baseMagSize = 34,
        reloadMs = 1200L,
        pellets = 1,
        hitRadiusNormalized = 0.082f,
        splashRadiusNormalized = 0f,
        piercesTargets = false
    ),
    SHOTGUN(
        id = "shotgun",
        displayName = "Plaza Pump Shotgun",
        description = "Heavy buckshot spread that knocks back targets with massive splatter.",
        unlockCost = 320,
        baseDamage = 32,
        baseCooldownMs = 460L,
        baseMagSize = 8,
        reloadMs = 1350L,
        pellets = 4,
        hitRadiusNormalized = 0.115f,
        splashRadiusNormalized = 0.095f,
        piercesTargets = false
    ),
    RAIL_RIFLE(
        id = "rail_rifle",
        displayName = "Hyper Rail Rifle",
        description = "Piercing cyan beam that punches cleanly through lined-up Windows.",
        unlockCost = 580,
        baseDamage = 115,
        baseCooldownMs = 520L,
        baseMagSize = 7,
        reloadMs = 1300L,
        pellets = 1,
        hitRadiusNormalized = 0.085f,
        splashRadiusNormalized = 0f,
        piercesTargets = true
    ),
    BLAST_LAUNCHER(
        id = "blast_launcher",
        displayName = "Shockwave Launcher",
        description = "Explosive charges that detonate crowds in crimson shockwaves.",
        unlockCost = 900,
        baseDamage = 155,
        baseCooldownMs = 700L,
        baseMagSize = 5,
        reloadMs = 1550L,
        pellets = 1,
        hitRadiusNormalized = 0.15f,
        splashRadiusNormalized = 0.16f,
        piercesTargets = false
    );

    fun damageForLevel(level: Int): Int =
        (baseDamage * (1f + (level.coerceIn(1, 5) - 1) * 0.24f)).toInt()

    fun cooldownForLevel(level: Int): Long =
        (baseCooldownMs * (1f - (level.coerceIn(1, 5) - 1) * 0.11f)).toLong().coerceAtLeast(55L)

    fun magSizeForLevel(level: Int): Int =
        baseMagSize + (level.coerceIn(1, 5) - 1) * when (this) {
            DUAL_SMG -> 6
            PISTOL -> 3
            SHOTGUN -> 2
            RAIL_RIFLE -> 2
            BLAST_LAUNCHER -> 1
        }

    fun upgradeCost(currentLevel: Int): Int =
        when (currentLevel) {
            1 -> 90 + unlockCost / 4
            2 -> 160 + unlockCost / 3
            3 -> 260 + unlockCost / 2
            4 -> 400 + (unlockCost * 2) / 3
            else -> 0
        }

    companion object {
        fun fromId(id: String): WeaponType =
            entries.firstOrNull { it.id == id } ?: PISTOL
    }
}

data class StageConfig(
    val stageNumber: Int,
    val title: String,
    val subtitle: String,
    val targetKills: Int,
    val spawnIntervalMs: Long,
    val isDuskBackdrop: Boolean,
    val clearBonusCoins: Int,
    val hpMultiplier: Float,
    val hasBoss: Boolean,
    val enemyPool: List<EnemyType>
) {
    val stageKey: String get() = "stage_$stageNumber"
}

object StageCatalog {
    val stages: List<StageConfig> = listOf(
        StageConfig(
            stageNumber = 1,
            title = "Park Gate Promenade",
            subtitle = "Morning patrol — Stickmen & Win 95 units",
            targetKills = 16,
            spawnIntervalMs = 1150L,
            isDuskBackdrop = false,
            clearBonusCoins = 100,
            hpMultiplier = 1.0f,
            hasBoss = false,
            enemyPool = listOf(EnemyType.STICKMAN, EnemyType.STICKMAN, EnemyType.WIN_95)
        ),
        StageConfig(
            stageNumber = 2,
            title = "Fountain Plaza Rush",
            subtitle = "Win XP joins the charge across the courtyard",
            targetKills = 22,
            spawnIntervalMs = 980L,
            isDuskBackdrop = false,
            clearBonusCoins = 150,
            hpMultiplier = 1.12f,
            hasBoss = false,
            enemyPool = listOf(EnemyType.STICKMAN, EnemyType.WIN_95, EnemyType.WIN_XP)
        ),
        StageConfig(
            stageNumber = 3,
            title = "Aero Glass Walkway",
            subtitle = "Tough Win 7 shields push through the benches",
            targetKills = 28,
            spawnIntervalMs = 880L,
            isDuskBackdrop = false,
            clearBonusCoins = 220,
            hpMultiplier = 1.24f,
            hasBoss = false,
            enemyPool = listOf(EnemyType.STICKMAN, EnemyType.WIN_95, EnemyType.WIN_XP, EnemyType.WIN_7)
        ),
        StageConfig(
            stageNumber = 4,
            title = "Dusk Lamp Courtyard",
            subtitle = "Sleek Win 11 sprinters invade at twilight",
            targetKills = 34,
            spawnIntervalMs = 780L,
            isDuskBackdrop = true,
            clearBonusCoins = 300,
            hpMultiplier = 1.35f,
            hasBoss = false,
            enemyPool = listOf(EnemyType.STICKMAN, EnemyType.WIN_XP, EnemyType.WIN_7, EnemyType.WIN_11)
        ),
        StageConfig(
            stageNumber = 5,
            title = "Twilight Fountain Siege",
            subtitle = "Full OS swarm across wet granite tiles",
            targetKills = 42,
            spawnIntervalMs = 690L,
            isDuskBackdrop = true,
            clearBonusCoins = 420,
            hpMultiplier = 1.48f,
            hasBoss = false,
            enemyPool = listOf(
                EnemyType.STICKMAN,
                EnemyType.WIN_95,
                EnemyType.WIN_XP,
                EnemyType.WIN_7,
                EnemyType.WIN_11
            )
        ),
        StageConfig(
            stageNumber = 6,
            title = "Midnight BSOD Showdown",
            subtitle = "Survive the OS horde and shatter the BSOD Boss",
            targetKills = 45,
            spawnIntervalMs = 680L,
            isDuskBackdrop = true,
            clearBonusCoins = 650,
            hpMultiplier = 1.6f,
            hasBoss = true,
            enemyPool = listOf(
                EnemyType.STICKMAN,
                EnemyType.WIN_95,
                EnemyType.WIN_XP,
                EnemyType.WIN_7,
                EnemyType.WIN_11
            )
        )
    )

    fun getStage(stageNumber: Int): StageConfig =
        stages.firstOrNull { it.stageNumber == stageNumber } ?: stages.first()
}

@Keep
@IgnoreExtraProperties
data class PlayerProgress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val coins: Long = 150L,
    val highestUnlockedStage: Long = 1L,
    val totalKills: Long = 0L,
    val killsWin95: Long = 0L,
    val killsWinXp: Long = 0L,
    val killsWin7: Long = 0L,
    val killsWin11: Long = 0L,
    val killsStickman: Long = 0L,
    val killsBoss: Long = 0L,
    val equippedWeaponId: String = WeaponType.PISTOL.id,
    val unlockedWeapons: List<String> = listOf(WeaponType.PISTOL.id),
    val weaponDamageLevels: Map<String, Long> = mapOf(WeaponType.PISTOL.id to 1L),
    val weaponFireRateLevels: Map<String, Long> = mapOf(WeaponType.PISTOL.id to 1L),
    val weaponCapacityLevels: Map<String, Long> = mapOf(WeaponType.PISTOL.id to 1L),
    val stageStars: Map<String, Long> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun damageLevel(weaponId: String): Int =
        (weaponDamageLevels[weaponId] as? Number)?.toInt()?.coerceIn(1, 5) ?: 1

    fun fireRateLevel(weaponId: String): Int =
        (weaponFireRateLevels[weaponId] as? Number)?.toInt()?.coerceIn(1, 5) ?: 1

    fun capacityLevel(weaponId: String): Int =
        (weaponCapacityLevels[weaponId] as? Number)?.toInt()?.coerceIn(1, 5) ?: 1

    fun starsForStage(stageNumber: Int): Int =
        (stageStars["stage_$stageNumber"] as? Number)?.toInt()?.coerceIn(0, 3) ?: 0
}
