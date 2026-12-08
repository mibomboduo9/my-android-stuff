package com.example.game

import com.example.data.EnemyType
import com.example.data.InjuryStatus
import com.example.data.StageConfig
import com.example.data.WeaponType

enum class ScreenDestination {
    HUB,
    SHOP,
    ARENA
}

enum class BattleOutcome {
    ACTIVE,
    PAUSED,
    VICTORY,
    DEFEAT
}

data class ActiveEnemy(
    val instanceId: Long,
    val type: EnemyType,
    val x: Float,
    val y: Float,
    val maxHp: Int,
    val currentHp: Int,
    val speedPerSec: Float,
    val animPhase: Float,
    val hitFlashTimer: Float = 0f,
    val knockbackVelocityX: Float = 0f,
    val statusPopupTimer: Float = 0f,
    val lastDamageTaken: Int = 0,
    val bloodMarkCount: Int = 0,
    val isDying: Boolean = false,
    val deathTimer: Float = 0f
) {
    val hpFraction: Float
        get() = (currentHp.toFloat() / maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)

    val injuryStatus: InjuryStatus
        get() = when {
            hpFraction <= 0.30f -> InjuryStatus.CRITICAL
            hpFraction <= 0.62f -> InjuryStatus.BLEEDING
            hpFraction < 0.999f -> InjuryStatus.INJURED
            else -> InjuryStatus.HEALTHY
        }
}

data class BloodParticle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val radiusDp: Float,
    val life: Float,
    val maxLife: Float,
    val isDarkDrop: Boolean
)

data class GroundBloodDecal(
    val x: Float,
    val y: Float,
    val radiusDp: Float,
    val stretchX: Float,
    val life: Float,
    val maxLife: Float
)

data class FloatingDamageText(
    val id: Long,
    val x: Float,
    val y: Float,
    val text: String,
    val isCritical: Boolean,
    val life: Float,
    val maxLife: Float
)

data class ShotTracer(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val weapon: WeaponType,
    val life: Float,
    val maxLife: Float
)

data class StageSessionStats(
    val stageKills: Int = 0,
    val coinsEarned: Int = 0,
    val maxCombo: Int = 0,
    val killsWin95: Int = 0,
    val killsWinXp: Int = 0,
    val killsWin7: Int = 0,
    val killsWin11: Int = 0,
    val killsStickman: Int = 0,
    val killsBoss: Int = 0,
    val starsEarned: Int = 0
)

data class ArenaUiState(
    val stage: StageConfig,
    val outcome: BattleOutcome = BattleOutcome.ACTIVE,
    val enemies: List<ActiveEnemy> = emptyList(),
    val bloodParticles: List<BloodParticle> = emptyList(),
    val groundDecals: List<GroundBloodDecal> = emptyList(),
    val damageTexts: List<FloatingDamageText> = emptyList(),
    val tracers: List<ShotTracer> = emptyList(),
    val aimX: Float = 0.62f,
    val aimY: Float = 0.56f,
    val isFiring: Boolean = false,
    val equippedWeapon: WeaponType = WeaponType.PISTOL,
    val ammoInMag: Int = 12,
    val maxMagSize: Int = 12,
    val isReloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val defenseHp: Int = 100,
    val maxDefenseHp: Int = 100,
    val comboCount: Int = 0,
    val comboTimer: Float = 0f,
    val screenShake: Float = 0f,
    val muzzleFlashTimer: Float = 0f,
    val bossSpawned: Boolean = false,
    val sessionStats: StageSessionStats = StageSessionStats()
)
