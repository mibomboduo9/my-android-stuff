package com.example.game

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.EnemyType
import com.example.data.PlayerProgress
import com.example.data.ProgressSource
import com.example.data.StageCatalog
import com.example.data.StageConfig
import com.example.data.WeaponType
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.random.Random

sealed interface ProgressUiState {
    data object Loading : ProgressUiState
    data class Ready(val progress: PlayerProgress) : ProgressUiState
    data class Error(val message: String) : ProgressUiState
}

class GameEngineViewModel(
    private val progressSource: ProgressSource,
    private val currentUserId: String
) : ViewModel() {

    val soundEngine = ArcadeSoundEngine()

    private val _screen = MutableStateFlow(ScreenDestination.HUB)
    val screen: StateFlow<ScreenDestination> = _screen.asStateFlow()

    private val _selectedShopWeapon = MutableStateFlow(WeaponType.PISTOL)
    val selectedShopWeapon: StateFlow<WeaponType> = _selectedShopWeapon.asStateFlow()

    private val _shopMessage = MutableStateFlow<String?>(null)
    val shopMessage: StateFlow<String?> = _shopMessage.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _arenaState = MutableStateFlow<ArenaUiState?>(null)
    val arenaState: StateFlow<ArenaUiState?> = _arenaState.asStateFlow()

    val progressState: StateFlow<ProgressUiState> = progressSource.observeProgress()
        .map<PlayerProgress?, ProgressUiState> { profile ->
            ProgressUiState.Ready(profile ?: PlayerProgress(userId = currentUserId))
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing player progress", rootError)
            emit(ProgressUiState.Error(rootError.message ?: "Failed to load player profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ProgressUiState.Loading
        )

    private var loopJob: Job? = null
    private var nextEntityId = 1L
    private var nextDamageTextId = 1L
    private var spawnAccumulatorMs = 0L
    private var lastShotTimeMs = 0L
    private var reloadAccumulatorMs = 0L
    private var resultCommitted = false

    init {
        viewModelScope.launch {
            progressSource.ensureInitialProfile()
        }
    }

    fun retryInitialSync() {
        viewModelScope.launch {
            progressSource.ensureInitialProfile()
        }
    }

    fun openShop(initialWeapon: WeaponType? = null) {
        val current = currentProgressOrDefault()
        _selectedShopWeapon.value = initialWeapon ?: WeaponType.fromId(current.equippedWeaponId)
        _shopMessage.value = null
        _screen.value = ScreenDestination.SHOP
    }

    fun closeShopToHub() {
        _shopMessage.value = null
        _screen.value = ScreenDestination.HUB
    }

    fun selectShopWeapon(weapon: WeaponType) {
        _selectedShopWeapon.value = weapon
        _shopMessage.value = null
    }

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        soundEngine.isMuted = next
    }

    fun buyOrEquipWeapon(weapon: WeaponType) {
        val p = currentProgressOrDefault()
        if (weapon.id in p.unlockedWeapons) {
            if (p.equippedWeaponId == weapon.id) return
            viewModelScope.launch {
                val res = progressSource.commitShopUpdate(
                    coins = p.coins,
                    equippedWeaponId = weapon.id,
                    unlockedWeapons = p.unlockedWeapons,
                    weaponDamageLevels = p.weaponDamageLevels,
                    weaponFireRateLevels = p.weaponFireRateLevels,
                    weaponCapacityLevels = p.weaponCapacityLevels
                )
                if (res.isFailure) {
                    _shopMessage.value = "Sync failed: ${res.exceptionOrNull()?.localizedMessage ?: "Try again"}"
                } else {
                    _shopMessage.value = "Equipped ${weapon.displayName}"
                }
            }
        } else {
            if (p.coins < weapon.unlockCost) {
                _shopMessage.value = "Need ${weapon.unlockCost - p.coins} more coins to unlock."
                return
            }
            val newCoins = p.coins - weapon.unlockCost
            val newUnlocked = (p.unlockedWeapons + weapon.id).distinct()
            val newDmg = p.weaponDamageLevels.toMutableMap().apply { putIfAbsent(weapon.id, 1L) }
            val newRate = p.weaponFireRateLevels.toMutableMap().apply { putIfAbsent(weapon.id, 1L) }
            val newCap = p.weaponCapacityLevels.toMutableMap().apply { putIfAbsent(weapon.id, 1L) }
            viewModelScope.launch {
                val res = progressSource.commitShopUpdate(
                    coins = newCoins,
                    equippedWeaponId = weapon.id,
                    unlockedWeapons = newUnlocked,
                    weaponDamageLevels = newDmg,
                    weaponFireRateLevels = newRate,
                    weaponCapacityLevels = newCap
                )
                if (res.isFailure) {
                    _shopMessage.value = "Purchase failed: ${res.exceptionOrNull()?.localizedMessage ?: "Try again"}"
                } else {
                    _shopMessage.value = "Unlocked & equipped ${weapon.displayName}!"
                }
            }
        }
    }

    fun upgradeWeaponStat(weapon: WeaponType, stat: WeaponStat) {
        val p = currentProgressOrDefault()
        if (weapon.id !in p.unlockedWeapons) {
            _shopMessage.value = "Unlock this weapon first."
            return
        }
        val currentLv = when (stat) {
            WeaponStat.DAMAGE -> p.damageLevel(weapon.id)
            WeaponStat.FIRE_RATE -> p.fireRateLevel(weapon.id)
            WeaponStat.CAPACITY -> p.capacityLevel(weapon.id)
        }
        if (currentLv >= 5) {
            _shopMessage.value = "Already at max level (Lv 5)."
            return
        }
        val cost = weapon.upgradeCost(currentLv)
        if (p.coins < cost) {
            _shopMessage.value = "Need ${cost - p.coins} more coins."
            return
        }
        val newDmg = p.weaponDamageLevels.toMutableMap()
        val newRate = p.weaponFireRateLevels.toMutableMap()
        val newCap = p.weaponCapacityLevels.toMutableMap()
        when (stat) {
            WeaponStat.DAMAGE -> newDmg[weapon.id] = (currentLv + 1).toLong()
            WeaponStat.FIRE_RATE -> newRate[weapon.id] = (currentLv + 1).toLong()
            WeaponStat.CAPACITY -> newCap[weapon.id] = (currentLv + 1).toLong()
        }
        viewModelScope.launch {
            val res = progressSource.commitShopUpdate(
                coins = p.coins - cost,
                equippedWeaponId = p.equippedWeaponId,
                unlockedWeapons = p.unlockedWeapons,
                weaponDamageLevels = newDmg,
                weaponFireRateLevels = newRate,
                weaponCapacityLevels = newCap
            )
            if (res.isFailure) {
                _shopMessage.value = "Upgrade failed: ${res.exceptionOrNull()?.localizedMessage ?: "Try again"}"
            } else {
                _shopMessage.value = "${weapon.displayName} ${stat.label} -> Lv ${currentLv + 1}"
            }
        }
    }

    fun startStage(stageNumber: Int) {
        val progress = currentProgressOrDefault()
        val clampedStage = stageNumber.coerceIn(1, progress.highestUnlockedStage.toInt().coerceIn(1, 6))
        val stage = StageCatalog.getStage(clampedStage)
        val weapon = WeaponType.fromId(progress.equippedWeaponId)
        val maxMag = weapon.magSizeForLevel(progress.capacityLevel(weapon.id))

        spawnAccumulatorMs = stage.spawnIntervalMs - 250L
        lastShotTimeMs = 0L
        reloadAccumulatorMs = 0L
        resultCommitted = false

        _arenaState.value = ArenaUiState(
            stage = stage,
            outcome = BattleOutcome.ACTIVE,
            equippedWeapon = weapon,
            ammoInMag = maxMag,
            maxMagSize = maxMag
        )
        _screen.value = ScreenDestination.ARENA
        startGameLoop()
    }

    fun switchArenaWeapon(weapon: WeaponType) {
        val progress = currentProgressOrDefault()
        if (weapon.id !in progress.unlockedWeapons) return
        val maxMag = weapon.magSizeForLevel(progress.capacityLevel(weapon.id))
        reloadAccumulatorMs = 0L
        _arenaState.update { state ->
            state?.copy(
                equippedWeapon = weapon,
                ammoInMag = maxMag,
                maxMagSize = maxMag,
                isReloading = false,
                reloadProgress = 0f
            )
        }
    }

    fun triggerReload() {
        val current = _arenaState.value ?: return
        if (current.outcome != BattleOutcome.ACTIVE || current.isReloading || current.ammoInMag >= current.maxMagSize) {
            return
        }
        reloadAccumulatorMs = 0L
        soundEngine.playReload()
        _arenaState.update { it?.copy(isReloading = true, reloadProgress = 0f) }
    }

    fun setAimAndFire(normX: Float, normY: Float, firing: Boolean) {
        val clampedX = normX.coerceIn(0.05f, 0.97f)
        val clampedY = normY.coerceIn(0.12f, 0.93f)
        _arenaState.update { state ->
            state?.copy(aimX = clampedX, aimY = clampedY, isFiring = firing)
        }
        if (firing) {
            attemptFire(clampedX, clampedY)
        }
    }

    fun stopFiring() {
        _arenaState.update { it?.copy(isFiring = false) }
    }

    fun pauseArena() {
        _arenaState.update { state ->
            if (state?.outcome == BattleOutcome.ACTIVE) state.copy(outcome = BattleOutcome.PAUSED, isFiring = false) else state
        }
    }

    fun resumeArena() {
        _arenaState.update { state ->
            if (state?.outcome == BattleOutcome.PAUSED) state.copy(outcome = BattleOutcome.ACTIVE) else state
        }
    }

    fun exitArenaToHub() {
        stopGameLoop()
        _arenaState.value = null
        _screen.value = ScreenDestination.HUB
    }

    fun exitArenaToShop() {
        stopGameLoop()
        _arenaState.value = null
        openShop()
    }

    private fun startGameLoop() {
        loopJob?.cancel()
        loopJob = viewModelScope.launch {
            var prevTime = System.nanoTime()
            while (isActive) {
                delay(16L)
                val now = System.nanoTime()
                val dt = ((now - prevTime) / 1_000_000_000f).coerceIn(0.005f, 0.05f)
                prevTime = now
                tickSimulation(dt)
            }
        }
    }

    private fun stopGameLoop() {
        loopJob?.cancel()
        loopJob = null
    }

    private fun tickSimulation(dt: Float) {
        val current = _arenaState.value ?: return
        if (current.outcome != BattleOutcome.ACTIVE) return

        val progress = currentProgressOrDefault()
        val dtMs = (dt * 1000f).toLong()

        // Reload progression
        var isReloading = current.isReloading
        var reloadProgress = current.reloadProgress
        var ammoInMag = current.ammoInMag
        if (isReloading) {
            reloadAccumulatorMs += dtMs
            reloadProgress = (reloadAccumulatorMs.toFloat() / current.equippedWeapon.reloadMs).coerceIn(0f, 1f)
            if (reloadAccumulatorMs >= current.equippedWeapon.reloadMs) {
                isReloading = false
                reloadProgress = 0f
                ammoInMag = current.maxMagSize
            }
        }

        // Continuous firing while dragging
        if (current.isFiring && !isReloading) {
            attemptFire(current.aimX, current.aimY)
        }

        val stateAfterFire = _arenaState.value ?: return
        if (stateAfterFire.outcome != BattleOutcome.ACTIVE) return

        val stage = stateAfterFire.stage
        val enemies = stateAfterFire.enemies.toMutableList()
        var defenseHp = stateAfterFire.defenseHp
        var bossSpawned = stateAfterFire.bossSpawned

        // Spawn logic
        val totalAccounted = stateAfterFire.sessionStats.stageKills + enemies.count { !it.isDying }
        spawnAccumulatorMs += dtMs
        if (spawnAccumulatorMs >= stage.spawnIntervalMs && totalAccounted < stage.targetKills) {
            spawnAccumulatorMs = 0L
            val spawnType = if (stage.hasBoss && !bossSpawned && stateAfterFire.sessionStats.stageKills >= stage.targetKills - 6) {
                bossSpawned = true
                EnemyType.BSOD_BOSS
            } else {
                stage.enemyPool[Random.nextInt(stage.enemyPool.size)]
            }
            val laneY = Random.nextFloat() * 0.44f + 0.40f
            val scaledHp = (spawnType.baseHp * stage.hpMultiplier).toInt().coerceAtLeast(30)
            enemies.add(
                ActiveEnemy(
                    instanceId = nextEntityId++,
                    type = spawnType,
                    x = 1.04f,
                    y = laneY,
                    maxHp = scaledHp,
                    currentHp = scaledHp,
                    speedPerSec = spawnType.speedPerSec * (0.94f + Random.nextFloat() * 0.14f),
                    animPhase = Random.nextFloat() * 6.28f
                )
            )
        }

        // Update enemies
        val updatedEnemies = mutableListOf<ActiveEnemy>()
        for (enemy in enemies) {
            if (enemy.isDying) {
                val nextDeath = enemy.deathTimer - dt
                if (nextDeath > 0f) {
                    updatedEnemies.add(enemy.copy(deathTimer = nextDeath))
                }
                continue
            }

            val nextKnockback = enemy.knockbackVelocityX * 0.85f
            val nextX = enemy.x - enemy.speedPerSec * dt + nextKnockback * dt
            val nextFlash = (enemy.hitFlashTimer - dt).coerceAtLeast(0f)
            val nextPopup = (enemy.statusPopupTimer - dt).coerceAtLeast(0f)
            val nextPhase = enemy.animPhase + dt * (8.5f + enemy.speedPerSec * 12f)

            if (nextX <= 0.11f) {
                defenseHp = (defenseHp - enemy.type.damageToDefense).coerceAtLeast(0)
                soundEngine.playBloodHit()
            } else {
                updatedEnemies.add(
                    enemy.copy(
                        x = nextX.coerceAtMost(1.06f),
                        animPhase = nextPhase,
                        hitFlashTimer = nextFlash,
                        knockbackVelocityX = if (kotlin.math.abs(nextKnockback) < 0.002f) 0f else nextKnockback,
                        statusPopupTimer = nextPopup
                    )
                )
            }
        }

        // Update blood particles
        val updatedParticles = stateAfterFire.bloodParticles.mapNotNull { p ->
            val nl = p.life - dt
            if (nl <= 0f) null
            else p.copy(
                x = p.x + p.vx * dt,
                y = p.y + p.vy * dt,
                vy = p.vy + 0.95f * dt,
                life = nl
            )
        }

        // Update ground decals
        val updatedDecals = stateAfterFire.groundDecals.mapNotNull { d ->
            val nl = d.life - dt
            if (nl <= 0f) null else d.copy(life = nl)
        }

        // Update floating damage text
        val updatedDmgText = stateAfterFire.damageTexts.mapNotNull { t ->
            val nl = t.life - dt
            if (nl <= 0f) null else t.copy(y = t.y - 0.085f * dt, life = nl)
        }

        // Update shot tracers
        val updatedTracers = stateAfterFire.tracers.mapNotNull { tr ->
            val nl = tr.life - dt
            if (nl <= 0f) null else tr.copy(life = nl)
        }

        val nextComboTimer = (stateAfterFire.comboTimer - dt).coerceAtLeast(0f)
        val nextComboCount = if (nextComboTimer <= 0f) 0 else stateAfterFire.comboCount
        val nextShake = (stateAfterFire.screenShake - dt * 28f).coerceAtLeast(0f)
        val nextMuzzle = (stateAfterFire.muzzleFlashTimer - dt).coerceAtLeast(0f)

        val clearedStage = stateAfterFire.sessionStats.stageKills >= stage.targetKills &&
            updatedEnemies.none { !it.isDying }
        val failedStage = defenseHp <= 0

        val nextOutcome = when {
            failedStage -> BattleOutcome.DEFEAT
            clearedStage -> BattleOutcome.VICTORY
            else -> stateAfterFire.outcome
        }

        var finalStats = stateAfterFire.sessionStats
        if (nextOutcome == BattleOutcome.VICTORY && !resultCommitted) {
            resultCommitted = true
            val hpRatio = defenseHp.toFloat() / stateAfterFire.maxDefenseHp
            val stars = when {
                hpRatio >= 0.78f -> 3
                hpRatio >= 0.42f -> 2
                else -> 1
            }
            val bonus = stage.clearBonusCoins
            finalStats = finalStats.copy(
                coinsEarned = finalStats.coinsEarned + bonus,
                starsEarned = stars
            )
            soundEngine.playKill()
            commitStageVictoryToCloud(progress, stage, finalStats)
        } else if (nextOutcome == BattleOutcome.DEFEAT && !resultCommitted) {
            resultCommitted = true
            commitPartialKillsToCloud(progress, finalStats)
        }

        _arenaState.value = stateAfterFire.copy(
            outcome = nextOutcome,
            enemies = updatedEnemies,
            bloodParticles = updatedParticles,
            groundDecals = updatedDecals,
            damageTexts = updatedDmgText,
            tracers = updatedTracers,
            ammoInMag = if (isReloading) stateAfterFire.ammoInMag else ammoInMag,
            isReloading = isReloading,
            reloadProgress = reloadProgress,
            defenseHp = defenseHp,
            comboCount = nextComboCount,
            comboTimer = nextComboTimer,
            screenShake = nextShake,
            muzzleFlashTimer = nextMuzzle,
            bossSpawned = bossSpawned,
            sessionStats = finalStats
        )
    }

    private fun attemptFire(targetX: Float, targetY: Float) {
        val state = _arenaState.value ?: return
        if (state.outcome != BattleOutcome.ACTIVE || state.isReloading) return

        val progress = currentProgressOrDefault()
        val weapon = state.equippedWeapon
        val nowMs = System.currentTimeMillis()
        val cooldown = weapon.cooldownForLevel(progress.fireRateLevel(weapon.id))
        if (nowMs - lastShotTimeMs < cooldown) return

        if (state.ammoInMag <= 0) {
            triggerReload()
            return
        }

        lastShotTimeMs = nowMs
        soundEngine.playWeaponFire(weapon)

        val baseDmg = weapon.damageForLevel(progress.damageLevel(weapon.id))
        val newAmmo = (state.ammoInMag - 1).coerceAtLeast(0)
        var shouldAutoReload = false
        if (newAmmo == 0) {
            shouldAutoReload = true
            reloadAccumulatorMs = 0L
            soundEngine.playReload()
        }

        val enemies = state.enemies.toMutableList()
        val particles = state.bloodParticles.toMutableList()
        val decals = state.groundDecals.toMutableList()
        val dmgTexts = state.damageTexts.toMutableList()
        val tracers = state.tracers.toMutableList()

        val muzzleX = 0.08f
        val muzzleY = 0.72f
        tracers.add(
            ShotTracer(
                startX = muzzleX,
                startY = muzzleY,
                endX = targetX,
                endY = targetY,
                weapon = weapon,
                life = 0.09f,
                maxLife = 0.09f
            )
        )

        var stats = state.sessionStats
        var combo = state.comboCount
        var comboTimer = state.comboTimer
        var anyHit = false
        var anyKill = false

        val hitIndices = mutableListOf<Int>()
        for (i in enemies.indices) {
            val e = enemies[i]
            if (e.isDying) continue
            val hitboxScale = e.type.scaleFactor * (0.78f + e.y * 0.35f)
            val effectiveRadius = weapon.hitRadiusNormalized * hitboxScale
            val dist = hypot(e.x - targetX, (e.y - 0.04f) - targetY)
            if (dist <= effectiveRadius) {
                hitIndices.add(i)
                if (!weapon.piercesTargets && weapon.splashRadiusNormalized <= 0f) break
            }
        }

        // Splash damage for shotgun / launcher if primary hit or direct detonation
        if (weapon.splashRadiusNormalized > 0f && (hitIndices.isNotEmpty() || weapon == WeaponType.BLAST_LAUNCHER)) {
            for (i in enemies.indices) {
                if (i in hitIndices || enemies[i].isDying) continue
                val dist = hypot(enemies[i].x - targetX, enemies[i].y - targetY)
                if (dist <= weapon.splashRadiusNormalized) {
                    hitIndices.add(i)
                }
            }
        }

        for (idx in hitIndices) {
            val enemy = enemies[idx]
            anyHit = true
            val isCrit = Random.nextFloat() < 0.22f
            val dmg = if (isCrit) (baseDmg * 1.55f).toInt() else baseDmg
            val remainingHp = (enemy.currentHp - dmg).coerceAtLeast(0)

            // Spawn crimson blood particles
            val burstCount = if (remainingHp == 0) 18 else 10
            repeat(burstCount) {
                val angle = Random.nextFloat() * 6.28f
                val speed = 0.14f + Random.nextFloat() * 0.34f
                particles.add(
                    BloodParticle(
                        x = enemy.x,
                        y = enemy.y - 0.03f,
                        vx = kotlin.math.cos(angle) * speed + 0.06f,
                        vy = kotlin.math.sin(angle) * speed - 0.18f,
                        radiusDp = 2.6f + Random.nextFloat() * 4.2f,
                        life = 0.48f + Random.nextFloat() * 0.25f,
                        maxLife = 0.72f,
                        isDarkDrop = Random.nextBoolean()
                    )
                )
            }

            // Ground blood splatter decal
            decals.add(
                GroundBloodDecal(
                    x = enemy.x + (Random.nextFloat() - 0.5f) * 0.04f,
                    y = (enemy.y + 0.055f).coerceAtMost(0.95f),
                    radiusDp = if (remainingHp == 0) 15f else 9f,
                    stretchX = 1.4f + Random.nextFloat() * 0.6f,
                    life = 6.0f,
                    maxLife = 6.0f
                )
            )
            if (decals.size > 65) decals.removeAt(0)

            dmgTexts.add(
                FloatingDamageText(
                    id = nextDamageTextId++,
                    x = enemy.x,
                    y = enemy.y - 0.11f,
                    text = if (isCrit) "CRIT -$dmg" else "-$dmg",
                    isCritical = isCrit,
                    life = 0.75f,
                    maxLife = 0.75f
                )
            )

            if (remainingHp <= 0) {
                anyKill = true
                combo += 1
                comboTimer = 2.5f
                val comboBonus = (combo - 1).coerceAtMost(6) * 2
                val earned = enemy.type.coinReward + comboBonus
                stats = stats.copy(
                    stageKills = stats.stageKills + 1,
                    coinsEarned = stats.coinsEarned + earned,
                    maxCombo = maxOf(stats.maxCombo, combo),
                    killsWin95 = stats.killsWin95 + if (enemy.type == EnemyType.WIN_95) 1 else 0,
                    killsWinXp = stats.killsWinXp + if (enemy.type == EnemyType.WIN_XP) 1 else 0,
                    killsWin7 = stats.killsWin7 + if (enemy.type == EnemyType.WIN_7) 1 else 0,
                    killsWin11 = stats.killsWin11 + if (enemy.type == EnemyType.WIN_11) 1 else 0,
                    killsStickman = stats.killsStickman + if (enemy.type == EnemyType.STICKMAN) 1 else 0,
                    killsBoss = stats.killsBoss + if (enemy.type == EnemyType.BSOD_BOSS) 1 else 0
                )
                enemies[idx] = enemy.copy(
                    currentHp = 0,
                    hitFlashTimer = 0.18f,
                    statusPopupTimer = 0.75f,
                    lastDamageTaken = dmg,
                    bloodMarkCount = (enemy.bloodMarkCount + 3).coerceAtMost(8),
                    isDying = true,
                    deathTimer = 0.35f
                )
            } else {
                enemies[idx] = enemy.copy(
                    currentHp = remainingHp,
                    hitFlashTimer = 0.14f,
                    knockbackVelocityX = if (weapon == WeaponType.SHOTGUN || weapon == WeaponType.BLAST_LAUNCHER) 0.36f else 0.16f,
                    statusPopupTimer = 2.8f,
                    lastDamageTaken = dmg,
                    bloodMarkCount = (enemy.bloodMarkCount + 1).coerceAtMost(6)
                )
            }
        }

        if (anyKill) {
            soundEngine.playKill()
        } else if (anyHit) {
            soundEngine.playBloodHit()
        }

        val shakeKick = when (weapon) {
            WeaponType.BLAST_LAUNCHER -> 12f
            WeaponType.SHOTGUN -> 7f
            WeaponType.RAIL_RIFLE -> 6f
            else -> 2.5f
        }

        _arenaState.value = state.copy(
            enemies = enemies,
            bloodParticles = particles.takeLast(140),
            groundDecals = decals,
            damageTexts = dmgTexts.takeLast(24),
            tracers = tracers.takeLast(12),
            ammoInMag = newAmmo,
            isReloading = shouldAutoReload,
            reloadProgress = 0f,
            comboCount = combo,
            comboTimer = comboTimer,
            screenShake = shakeKick,
            muzzleFlashTimer = 0.06f,
            sessionStats = stats
        )
    }

    private fun commitStageVictoryToCloud(
        progress: PlayerProgress,
        stage: StageConfig,
        stats: StageSessionStats
    ) {
        val nextUnlocked = maxOf(
            progress.highestUnlockedStage,
            (stage.stageNumber + 1).coerceAtMost(6).toLong()
        )
        val updatedStars = progress.stageStars.toMutableMap()
        val prevStars = (updatedStars[stage.stageKey] as? Number)?.toInt() ?: 0
        if (stats.starsEarned > prevStars) {
            updatedStars[stage.stageKey] = stats.starsEarned.toLong()
        }
        viewModelScope.launch {
            progressSource.commitStageResult(
                coins = progress.coins + stats.coinsEarned,
                highestUnlockedStage = nextUnlocked,
                totalKills = progress.totalKills + stats.stageKills,
                killsWin95 = progress.killsWin95 + stats.killsWin95,
                killsWinXp = progress.killsWinXp + stats.killsWinXp,
                killsWin7 = progress.killsWin7 + stats.killsWin7,
                killsWin11 = progress.killsWin11 + stats.killsWin11,
                killsStickman = progress.killsStickman + stats.killsStickman,
                killsBoss = progress.killsBoss + stats.killsBoss,
                stageStars = updatedStars
            )
        }
    }

    private fun commitPartialKillsToCloud(
        progress: PlayerProgress,
        stats: StageSessionStats
    ) {
        if (stats.stageKills <= 0 && stats.coinsEarned <= 0) return
        viewModelScope.launch {
            progressSource.commitStageResult(
                coins = progress.coins + stats.coinsEarned,
                highestUnlockedStage = progress.highestUnlockedStage,
                totalKills = progress.totalKills + stats.stageKills,
                killsWin95 = progress.killsWin95 + stats.killsWin95,
                killsWinXp = progress.killsWinXp + stats.killsWinXp,
                killsWin7 = progress.killsWin7 + stats.killsWin7,
                killsWin11 = progress.killsWin11 + stats.killsWin11,
                killsStickman = progress.killsStickman + stats.killsStickman,
                killsBoss = progress.killsBoss + stats.killsBoss,
                stageStars = progress.stageStars
            )
        }
    }

    private fun currentProgressOrDefault(): PlayerProgress {
        return (progressState.value as? ProgressUiState.Ready)?.progress
            ?: PlayerProgress(userId = currentUserId)
    }

    override fun onCleared() {
        super.onCleared()
        stopGameLoop()
    }

    enum class WeaponStat(val label: String) {
        DAMAGE("Damage"),
        FIRE_RATE("Fire Rate"),
        CAPACITY("Mag Size")
    }

    private companion object {
        const val TAG = "GameEngineVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
