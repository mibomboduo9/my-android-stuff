package com.example.game

import com.example.data.EnemyType
import com.example.data.InjuryStatus
import com.example.data.WeaponType

enum class WorldAiMode(val label: String) {
    CHAOS_FFA("CHAOS FFA"),
    HOSTILE("HOSTILE"),
    FREE_ROAM("FREE ROAM")
}

enum class WorldTimeOfDay(val label: String) {
    DAY_PARK("DAY PLAZA"),
    DUSK_PLAZA("DUSK PLAZA")
}

data class ActiveEnemy(
    val instanceId: Long,
    val type: EnemyType,
    val x: Float,
    val y: Float,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val wanderDirX: Float = 1f,
    val wanderDirY: Float = 0f,
    val wanderTimer: Float = 1.5f,
    val attackCooldown: Float = 0f,
    val provoked: Boolean = false,
    val maxHp: Int,
    val currentHp: Int,
    val animPhase: Float,
    val hitFlashTimer: Float = 0f,
    val statusPopupTimer: Float = 0f,
    val bloodMarkCount: Int = 0,
    val isGrabbed: Boolean = false,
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

data class RemotePlayerSnapshot(
    val uid: String,
    val name: String,
    val x: Float,
    val y: Float,
    val facingAngle: Float,
    val tool: WeaponType,
    val hp: Int,
    val sessionKills: Int,
    val animPhase: Float = 0f
)

data class BloodParticle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val radius: Float,
    val life: Float,
    val maxLife: Float,
    val isDarkDrop: Boolean
)

data class GroundBloodDecal(
    val x: Float,
    val y: Float,
    val radius: Float,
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

data class MeleeSlashEffect(
    val x: Float,
    val y: Float,
    val angleRad: Float,
    val radius: Float,
    val arcDegrees: Float,
    val weapon: WeaponType,
    val life: Float,
    val maxLife: Float
)

data class WorldBomb(
    val id: Long,
    val x: Float,
    val y: Float,
    val fuseRemaining: Float,
    val maxFuse: Float,
    val damage: Int,
    val blastRadius: Float
)

data class WorldProp(
    val x: Float,
    val y: Float,
    val kind: PropKind
)

enum class PropKind {
    BENCH,
    CRATE,
    LAMP,
    FOUNTAIN_PILLAR
}

data class SandboxSessionStats(
    val sessionKills: Int = 0,
    val sessionCoins: Int = 0,
    val maxCombo: Int = 0,
    val killsWin95: Int = 0,
    val killsWinXp: Int = 0,
    val killsWin7: Int = 0,
    val killsWin11: Int = 0,
    val killsStickman: Int = 0,
    val killsBoss: Int = 0
)

data class SandboxWorldState(
    val worldWidth: Float = 3200f,
    val worldHeight: Float = 1100f,
    val walkableMinY: Float = 370f,
    val playerX: Float = 1600f,
    val playerY: Float = 720f,
    val playerVx: Float = 0f,
    val playerVy: Float = 0f,
    val playerFacingAngle: Float = 0f,
    val playerAnimPhase: Float = 0f,
    val playerHp: Int = 100,
    val playerMaxHp: Int = 100,
    val dashCooldown: Float = 0f,
    val dashActiveTimer: Float = 0f,
    val equippedTool: WeaponType = WeaponType.PISTOL,
    val grabbedEnemyId: Long? = null,
    val aiMode: WorldAiMode = WorldAiMode.CHAOS_FFA,
    val timeOfDay: WorldTimeOfDay = WorldTimeOfDay.DAY_PARK,
    val autoPopulate: Boolean = true,
    val enemies: List<ActiveEnemy> = emptyList(),
    val remotePlayers: List<RemotePlayerSnapshot> = emptyList(),
    val props: List<WorldProp> = emptyList(),
    val bombs: List<WorldBomb> = emptyList(),
    val bloodParticles: List<BloodParticle> = emptyList(),
    val groundDecals: List<GroundBloodDecal> = emptyList(),
    val damageTexts: List<FloatingDamageText> = emptyList(),
    val slashEffects: List<MeleeSlashEffect> = emptyList(),
    val comboCount: Int = 0,
    val comboTimer: Float = 0f,
    val screenShake: Float = 0f,
    val isPaused: Boolean = false,
    val sessionStats: SandboxSessionStats = SandboxSessionStats()
) {
    val currentZoneName: String
        get() = "UNIFIED PARK PLAZA"
}
