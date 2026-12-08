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
    val speedUnitsPerSec: Float,
    val coinReward: Int,
    val attackDamage: Int,
    val scaleFactor: Float
) {
    STICKMAN(
        id = "stickman",
        displayName = "Stickman",
        shortTag = "STICK",
        baseHp = 75,
        speedUnitsPerSec = 195f,
        coinReward = 14,
        attackDamage = 8,
        scaleFactor = 0.92f
    ),
    WIN_95(
        id = "win_95",
        displayName = "Windows 95",
        shortTag = "WIN 95",
        baseHp = 120,
        speedUnitsPerSec = 135f,
        coinReward = 20,
        attackDamage = 11,
        scaleFactor = 1.0f
    ),
    WIN_XP(
        id = "win_xp",
        displayName = "Windows XP",
        shortTag = "WIN XP",
        baseHp = 155,
        speedUnitsPerSec = 150f,
        coinReward = 26,
        attackDamage = 13,
        scaleFactor = 1.05f
    ),
    WIN_7(
        id = "win_7",
        displayName = "Windows 7",
        shortTag = "WIN 7",
        baseHp = 200,
        speedUnitsPerSec = 142f,
        coinReward = 34,
        attackDamage = 16,
        scaleFactor = 1.1f
    ),
    WIN_11(
        id = "win_11",
        displayName = "Windows 11",
        shortTag = "WIN 11",
        baseHp = 240,
        speedUnitsPerSec = 172f,
        coinReward = 44,
        attackDamage = 18,
        scaleFactor = 1.08f
    ),
    BSOD_BOSS(
        id = "bsod_boss",
        displayName = "BSOD Error Boss",
        shortTag = "BSOD BOSS",
        baseHp = 950,
        speedUnitsPerSec = 105f,
        coinReward = 220,
        attackDamage = 32,
        scaleFactor = 1.65f
    )
}

enum class InjuryStatus(val label: String) {
    HEALTHY("HEALTHY"),
    INJURED("INJURED"),
    BLEEDING("BLEEDING"),
    CRITICAL("CRITICAL!")
}

/**
 * Five open-world sandbox combat tools. Underlying Firestore IDs stay aligned with
 * security rules allowlist while presenting pure sandbox melee, physics, and explosive tools.
 */
enum class WeaponType(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val description: String,
    val unlockCost: Int,
    val baseDamage: Int,
    val baseCooldownMs: Long,
    val reachUnits: Float,
    val arcDegrees: Float
) {
    PISTOL(
        id = "pistol",
        displayName = "Power Fists",
        shortLabel = "FISTS",
        description = "Fast close-range punch combo with knockback and blood bursts.",
        unlockCost = 0,
        baseDamage = 38,
        baseCooldownMs = 240L,
        reachUnits = 115f,
        arcDegrees = 110f
    ),
    DUAL_SMG(
        id = "dual_smg",
        displayName = "Blood Katana",
        shortLabel = "KATANA",
        description = "Razor sweeping blade that slices crowds and causes heavy bleeding.",
        unlockCost = 120,
        baseDamage = 62,
        baseCooldownMs = 260L,
        reachUnits = 155f,
        arcDegrees = 165f
    ),
    SHOTGUN(
        id = "shotgun",
        displayName = "Gravity Fling",
        shortLabel = "GRAB",
        description = "Grab nearby Windows or stickmen and slam them across the plaza.",
        unlockCost = 260,
        baseDamage = 95,
        baseCooldownMs = 340L,
        reachUnits = 230f,
        arcDegrees = 360f
    ),
    RAIL_RIFLE(
        id = "rail_rifle",
        displayName = "Mega Hammer",
        shortLabel = "HAMMER",
        description = "Crushing ground-pound shockwave launching nearby enemies skyward.",
        unlockCost = 460,
        baseDamage = 135,
        baseCooldownMs = 460L,
        reachUnits = 195f,
        arcDegrees = 360f
    ),
    BLAST_LAUNCHER(
        id = "blast_launcher",
        displayName = "Nitro Bombs",
        shortLabel = "BOMBS",
        description = "Drop live nitro charges anywhere in the open world for massive blasts.",
        unlockCost = 720,
        baseDamage = 210,
        baseCooldownMs = 520L,
        reachUnits = 250f,
        arcDegrees = 360f
    );

    fun damageForLevel(level: Int): Int =
        (baseDamage * (1f + (level.coerceIn(1, 5) - 1) * 0.25f)).toInt()

    fun cooldownForLevel(level: Int): Long =
        (baseCooldownMs * (1f - (level.coerceIn(1, 5) - 1) * 0.11f)).toLong().coerceAtLeast(120L)

    fun reachForLevel(level: Int): Float =
        reachUnits * (1f + (level.coerceIn(1, 5) - 1) * 0.10f)

    fun upgradeCost(currentLevel: Int): Int =
        when (currentLevel) {
            1 -> 80 + unlockCost / 5
            2 -> 140 + unlockCost / 4
            3 -> 230 + unlockCost / 3
            4 -> 360 + unlockCost / 2
            else -> 0
        }

    companion object {
        fun fromId(id: String): WeaponType =
            entries.firstOrNull { it.id == id } ?: PISTOL
    }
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
}
