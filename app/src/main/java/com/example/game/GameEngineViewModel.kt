package com.example.game

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.EnemyType
import com.example.data.MultiplayerRepository
import com.example.data.MultiplayerRoom
import com.example.data.PlayerProgress
import com.example.data.ProgressSource
import com.example.data.WeaponType
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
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
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

sealed interface ProgressUiState {
    data object Loading : ProgressUiState
    data class Ready(val progress: PlayerProgress) : ProgressUiState
    data class Error(val message: String) : ProgressUiState
}

class GameEngineViewModel(
    private val progressSource: ProgressSource,
    private val currentUserId: String,
    private val playerDisplayName: String = "Player",
    val isGuest: Boolean = true,
    private val multiplayerRepository: MultiplayerRepository? = null
) : ViewModel() {

    val soundEngine = ArcadeSoundEngine()

    val isMultiplayerCapable: Boolean = !isGuest && multiplayerRepository != null

    private val _isShopOpen = MutableStateFlow(false)
    val isShopOpen: StateFlow<Boolean> = _isShopOpen.asStateFlow()

    private val _isSpawnerOpen = MutableStateFlow(false)
    val isSpawnerOpen: StateFlow<Boolean> = _isSpawnerOpen.asStateFlow()

    private val _isMultiplayerOpen = MutableStateFlow(false)
    val isMultiplayerOpen: StateFlow<Boolean> = _isMultiplayerOpen.asStateFlow()

    private val _activeRoom = MutableStateFlow<MultiplayerRoom?>(null)
    val activeRoom: StateFlow<MultiplayerRoom?> = _activeRoom.asStateFlow()

    private val _publicRooms = MutableStateFlow<List<MultiplayerRoom>>(emptyList())
    val publicRooms: StateFlow<List<MultiplayerRoom>> = _publicRooms.asStateFlow()

    private val _multiplayerMessage = MutableStateFlow<String?>(null)
    val multiplayerMessage: StateFlow<String?> = _multiplayerMessage.asStateFlow()

    private val _isMultiplayerBusy = MutableStateFlow(false)
    val isMultiplayerBusy: StateFlow<Boolean> = _isMultiplayerBusy.asStateFlow()

    private val _selectedShopWeapon = MutableStateFlow(WeaponType.PISTOL)
    val selectedShopWeapon: StateFlow<WeaponType> = _selectedShopWeapon.asStateFlow()

    private val _shopMessage = MutableStateFlow<String?>(null)
    val shopMessage: StateFlow<String?> = _shopMessage.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _worldState = MutableStateFlow(createInitialWorldState())
    val worldState: StateFlow<SandboxWorldState> = _worldState.asStateFlow()

    private val _unflushedKills = MutableStateFlow(0)
    val unflushedKills: StateFlow<Int> = _unflushedKills.asStateFlow()

    private val _unflushedCoins = MutableStateFlow(0)
    val unflushedCoins: StateFlow<Int> = _unflushedCoins.asStateFlow()

    val progressState: StateFlow<ProgressUiState> = progressSource.observeProgress()
        .map<PlayerProgress?, ProgressUiState> { profile ->
            val resolved = profile ?: PlayerProgress(userId = currentUserId)
            syncEquippedToolFromProgress(resolved)
            ProgressUiState.Ready(resolved)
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
    private var publicRoomsJob: Job? = null
    private var roomObserverJob: Job? = null
    private var roomSyncJob: Job? = null
    private var nextEntityId = 1L
    private var nextDamageTextId = 1L
    private var nextBombId = 1L
    private var nextSpawnSeq = 1L
    private var lastSeenRemoteSpawnSeq = 0L
    private var lastActionTimeMs = 0L
    private var autoSpawnTimerSec = 0f

    @Volatile
    private var moveInputX = 0f

    @Volatile
    private var moveInputY = 0f

    private var pendingKillsTotal = 0
    private var pendingCoins = 0
    private var pendingRoomSharedKills = 0L
    private var pendingWin95 = 0
    private var pendingWinXp = 0
    private var pendingWin7 = 0
    private var pendingWin11 = 0
    private var pendingStickman = 0
    private var pendingBoss = 0

    init {
        viewModelScope.launch {
            progressSource.ensureInitialProfile()
        }
        startSimulationLoop()
    }

    fun retryInitialSync() {
        viewModelScope.launch {
            progressSource.ensureInitialProfile()
        }
    }

    private fun syncEquippedToolFromProgress(progress: PlayerProgress) {
        val tool = WeaponType.fromId(progress.equippedWeaponId)
        _worldState.update { state ->
            if (state.equippedTool != tool && tool.id in progress.unlockedWeapons) {
                state.copy(equippedTool = tool)
            } else {
                state
            }
        }
    }

    fun setMoveInput(dx: Float, dy: Float) {
        val mag = hypot(dx, dy)
        if (mag > 1f) {
            moveInputX = dx / mag
            moveInputY = dy / mag
        } else {
            moveInputX = dx
            moveInputY = dy
        }
    }

    fun setShopOpen(open: Boolean) {
        if (open) {
            flushPendingProgress()
            val p = currentProgressOrDefault()
            _selectedShopWeapon.value = WeaponType.fromId(p.equippedWeaponId)
            _shopMessage.value = null
            _isSpawnerOpen.value = false
            _isMultiplayerOpen.value = false
        }
        _isShopOpen.value = open
        _worldState.update { it.copy(isPaused = open) }
    }

    fun setSpawnerOpen(open: Boolean) {
        _isSpawnerOpen.value = open
        if (open) {
            _isShopOpen.value = false
            _isMultiplayerOpen.value = false
        }
    }

    fun setMultiplayerOpen(open: Boolean) {
        _isMultiplayerOpen.value = open
        if (open) {
            _isShopOpen.value = false
            _isSpawnerOpen.value = false
            _multiplayerMessage.value = null
            startObservingPublicRooms()
        } else {
            publicRoomsJob?.cancel()
            publicRoomsJob = null
        }
    }

    private fun startObservingPublicRooms() {
        val repo = multiplayerRepository ?: return
        if (!isMultiplayerCapable) return
        publicRoomsJob?.cancel()
        publicRoomsJob = viewModelScope.launch {
            repo.observePublicOpenRooms()
                .catch { err ->
                    if (err is CancellationException) throw err
                    _multiplayerMessage.value = err.message ?: "Failed to load open rooms."
                }
                .collect { rooms ->
                    _publicRooms.value = rooms
                }
        }
    }

    fun createMultiplayerRoom(publicRoom: Boolean) {
        val repo = multiplayerRepository ?: return
        if (!isMultiplayerCapable || _isMultiplayerBusy.value) return
        val s = _worldState.value
        _isMultiplayerBusy.value = true
        _multiplayerMessage.value = null
        viewModelScope.launch {
            val res = repo.createRoom(
                hostName = playerDisplayName,
                publicRoom = publicRoom,
                aiMode = s.aiMode,
                playerX = s.playerX,
                playerY = s.playerY,
                facingAngle = s.playerFacingAngle,
                toolId = s.equippedTool.id,
                hp = s.playerHp
            )
            _isMultiplayerBusy.value = false
            res.onSuccess { code ->
                _multiplayerMessage.value = "Room $code ready! Share this code."
                attachToRoom(code)
            }.onFailure { e ->
                _multiplayerMessage.value = e.message ?: "Could not create room."
            }
        }
    }

    fun joinMultiplayerRoom(roomCode: String) {
        val repo = multiplayerRepository ?: return
        if (!isMultiplayerCapable || _isMultiplayerBusy.value) return
        val s = _worldState.value
        _isMultiplayerBusy.value = true
        _multiplayerMessage.value = null
        viewModelScope.launch {
            val res = repo.joinRoom(
                roomCode = roomCode,
                playerName = playerDisplayName,
                playerX = s.playerX,
                playerY = s.playerY,
                facingAngle = s.playerFacingAngle,
                toolId = s.equippedTool.id,
                hp = s.playerHp
            )
            _isMultiplayerBusy.value = false
            res.onSuccess { code ->
                _multiplayerMessage.value = "Joined room $code!"
                _isMultiplayerOpen.value = false
                attachToRoom(code)
            }.onFailure { e ->
                _multiplayerMessage.value = e.message ?: "Could not join room."
            }
        }
    }

    fun leaveMultiplayerRoom() {
        val room = _activeRoom.value ?: return
        val repo = multiplayerRepository ?: return
        roomObserverJob?.cancel()
        roomSyncJob?.cancel()
        roomObserverJob = null
        roomSyncJob = null
        _activeRoom.value = null
        _worldState.update { it.copy(remotePlayers = emptyList()) }
        viewModelScope.launch {
            withContext(NonCancellable) {
                repo.leaveOrCloseRoom(room.roomCode, room.hostUserId == currentUserId)
            }
        }
    }

    private fun attachToRoom(roomCode: String) {
        val repo = multiplayerRepository ?: return
        roomObserverJob?.cancel()
        roomSyncJob?.cancel()
        lastSeenRemoteSpawnSeq = 0L
        pendingRoomSharedKills = 0L

        roomObserverJob = viewModelScope.launch {
            repo.observeRoom(roomCode)
                .catch { err ->
                    if (err is CancellationException) throw err
                    _multiplayerMessage.value = err.message ?: "Multiplayer connection lost."
                    _activeRoom.value = null
                    _worldState.update { it.copy(remotePlayers = emptyList()) }
                }
                .collect { room ->
                    if (room == null || room.roomStatus != "open") {
                        if (_activeRoom.value != null) {
                            _multiplayerMessage.value = "Room closed by host."
                        }
                        _activeRoom.value = null
                        _worldState.update { it.copy(remotePlayers = emptyList()) }
                        roomSyncJob?.cancel()
                        return@collect
                    }
                    _activeRoom.value = room
                    val remotes = room.extractRemotePlayers(currentUserId)
                    val syncedAi = WorldAiMode.entries.firstOrNull { it.name == room.aiMode }
                    _worldState.update { cur ->
                        cur.copy(
                            remotePlayers = remotes,
                            aiMode = syncedAi ?: cur.aiMode
                        )
                    }
                    val signal = room.extractSpawnEvent()
                    if (signal != null && signal.byUid != currentUserId && signal.seq > lastSeenRemoteSpawnSeq) {
                        lastSeenRemoteSpawnSeq = signal.seq
                        spawnEnemyNearPoint(signal.type, signal.count, signal.x, signal.y)
                    }
                }
        }

        roomSyncJob = viewModelScope.launch {
            while (isActive) {
                delay(240L)
                val room = _activeRoom.value ?: break
                val s = _worldState.value
                val killDelta = pendingRoomSharedKills
                pendingRoomSharedKills = 0L
                val res = repo.syncPlayerState(
                    roomCode = room.roomCode,
                    playerName = playerDisplayName,
                    x = s.playerX,
                    y = s.playerY,
                    facingAngle = s.playerFacingAngle,
                    toolId = s.equippedTool.id,
                    hp = s.playerHp,
                    sessionKills = s.sessionStats.sessionKills,
                    sharedKillDelta = killDelta
                )
                if (res.isFailure && killDelta > 0L) {
                    pendingRoomSharedKills += killDelta
                }
            }
        }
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

    fun switchEquippedTool(weapon: WeaponType) {
        val p = currentProgressOrDefault()
        if (weapon.id !in p.unlockedWeapons) return
        _worldState.update { it.copy(equippedTool = weapon, grabbedEnemyId = null) }
        viewModelScope.launch {
            progressSource.commitShopUpdate(
                coins = p.coins + pendingCoins,
                equippedWeaponId = weapon.id,
                unlockedWeapons = p.unlockedWeapons,
                weaponDamageLevels = p.weaponDamageLevels,
                weaponFireRateLevels = p.weaponFireRateLevels,
                weaponCapacityLevels = p.weaponCapacityLevels
            )
            pendingCoins = 0
            _unflushedCoins.value = 0
        }
    }

    fun buyOrEquipWeapon(weapon: WeaponType) {
        val p = currentProgressOrDefault()
        if (weapon.id in p.unlockedWeapons) {
            _worldState.update { it.copy(equippedTool = weapon, grabbedEnemyId = null) }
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
                _shopMessage.value = if (res.isSuccess) "Equipped ${weapon.displayName}" else "Sync failed"
            }
        } else {
            if (p.coins < weapon.unlockCost) {
                _shopMessage.value = "Need ${weapon.unlockCost - p.coins} more coins."
                return
            }
            val newCoins = p.coins - weapon.unlockCost
            val newUnlocked = (p.unlockedWeapons + weapon.id).distinct()
            val newDmg = p.weaponDamageLevels.toMutableMap().apply { putIfAbsent(weapon.id, 1L) }
            val newRate = p.weaponFireRateLevels.toMutableMap().apply { putIfAbsent(weapon.id, 1L) }
            val newCap = p.weaponCapacityLevels.toMutableMap().apply { putIfAbsent(weapon.id, 1L) }
            _worldState.update { it.copy(equippedTool = weapon, grabbedEnemyId = null) }
            viewModelScope.launch {
                val res = progressSource.commitShopUpdate(
                    coins = newCoins,
                    equippedWeaponId = weapon.id,
                    unlockedWeapons = newUnlocked,
                    weaponDamageLevels = newDmg,
                    weaponFireRateLevels = newRate,
                    weaponCapacityLevels = newCap
                )
                _shopMessage.value = if (res.isSuccess) "Unlocked ${weapon.displayName}!" else "Purchase failed"
            }
        }
    }

    fun upgradeWeaponStat(weapon: WeaponType, stat: WeaponStat) {
        val p = currentProgressOrDefault()
        if (weapon.id !in p.unlockedWeapons) {
            _shopMessage.value = "Unlock this tool first."
            return
        }
        val currentLv = when (stat) {
            WeaponStat.DAMAGE -> p.damageLevel(weapon.id)
            WeaponStat.FIRE_RATE -> p.fireRateLevel(weapon.id)
            WeaponStat.CAPACITY -> p.capacityLevel(weapon.id)
        }
        if (currentLv >= 5) {
            _shopMessage.value = "Max level (Lv 5)."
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
            _shopMessage.value = if (res.isSuccess) "${weapon.displayName} ${stat.label} -> Lv ${currentLv + 1}" else "Upgrade failed"
        }
    }

    fun cycleAiMode() {
        var updatedMode = WorldAiMode.CHAOS_FFA
        _worldState.update { state ->
            val modes = WorldAiMode.entries
            val next = modes[(modes.indexOf(state.aiMode) + 1) % modes.size]
            updatedMode = next
            state.copy(aiMode = next)
        }
        val room = _activeRoom.value
        if (room != null && multiplayerRepository != null) {
            viewModelScope.launch {
                multiplayerRepository.updateRoomAiMode(room.roomCode, updatedMode)
            }
        }
    }

    fun cycleTimeOfDay() {
        _worldState.update { state ->
            val times = WorldTimeOfDay.entries
            val next = times[(times.indexOf(state.timeOfDay) + 1) % times.size]
            state.copy(timeOfDay = next)
        }
    }

    fun toggleAutoPopulate() {
        _worldState.update { it.copy(autoPopulate = !it.autoPopulate) }
    }

    fun healPlayer() {
        _worldState.update { it.copy(playerHp = it.playerMaxHp) }
    }

    fun clearAllEnemies() {
        _worldState.update { it.copy(enemies = emptyList(), grabbedEnemyId = null, bombs = emptyList()) }
    }

    fun spawnEnemyNearPlayer(type: EnemyType, count: Int = 1) {
        val state = _worldState.value
        spawnEnemyNearPoint(type, count, state.playerX, state.playerY)
        val room = _activeRoom.value
        if (room != null && multiplayerRepository != null) {
            val seq = System.currentTimeMillis() + (nextSpawnSeq++)
            viewModelScope.launch {
                multiplayerRepository.broadcastSpawn(
                    roomCode = room.roomCode,
                    seq = seq,
                    type = type,
                    count = count,
                    x = state.playerX,
                    y = state.playerY
                )
            }
        }
    }

    private fun spawnEnemyNearPoint(type: EnemyType, count: Int, anchorX: Float, anchorY: Float) {
        _worldState.update { state ->
            val list = state.enemies.toMutableList()
            repeat(count) {
                if (list.size >= 45) return@repeat
                val angle = Random.nextFloat() * 6.28f
                val dist = 150f + Random.nextFloat() * 140f
                val sx = (anchorX + cos(angle) * dist).coerceIn(110f, state.worldWidth - 110f)
                val sy = (anchorY + sin(angle) * dist).coerceIn(state.walkableMinY, state.worldHeight - 75f)
                list.add(createEnemy(type, sx, sy))
            }
            state.copy(enemies = list)
        }
    }

    fun spawnChaosSquad() {
        val types = listOf(
            EnemyType.WIN_95,
            EnemyType.WIN_XP,
            EnemyType.WIN_7,
            EnemyType.WIN_11,
            EnemyType.STICKMAN,
            EnemyType.STICKMAN
        )
        _worldState.update { state ->
            val list = state.enemies.toMutableList()
            for (type in types) {
                if (list.size >= 45) break
                val angle = Random.nextFloat() * 6.28f
                val dist = 160f + Random.nextFloat() * 180f
                val sx = (state.playerX + cos(angle) * dist).coerceIn(110f, state.worldWidth - 110f)
                val sy = (state.playerY + sin(angle) * dist).coerceIn(state.walkableMinY, state.worldHeight - 75f)
                list.add(createEnemy(type, sx, sy))
            }
            state.copy(enemies = list)
        }
        val room = _activeRoom.value
        val s = _worldState.value
        if (room != null && multiplayerRepository != null) {
            val seq = System.currentTimeMillis() + (nextSpawnSeq++)
            viewModelScope.launch {
                multiplayerRepository.broadcastSpawn(
                    roomCode = room.roomCode,
                    seq = seq,
                    type = EnemyType.WIN_11,
                    count = 4,
                    x = s.playerX,
                    y = s.playerY
                )
            }
        }
    }

    fun triggerDash() {
        val state = _worldState.value
        if (state.dashCooldown > 0f || state.isPaused) return
        val dirX = if (hypot(moveInputX, moveInputY) > 0.1f) moveInputX else cos(state.playerFacingAngle)
        val dirY = if (hypot(moveInputX, moveInputY) > 0.1f) moveInputY else sin(state.playerFacingAngle)
        val mag = hypot(dirX, dirY).coerceAtLeast(0.01f)
        _worldState.update {
            it.copy(
                playerVx = (dirX / mag) * 840f,
                playerVy = (dirY / mag) * 840f,
                dashActiveTimer = 0.18f,
                dashCooldown = 0.9f
            )
        }
        soundEngine.playReload()
    }

    fun triggerPrimaryAction() {
        val s = _worldState.value
        val targetX = s.playerX + cos(s.playerFacingAngle) * 110f
        val targetY = s.playerY + sin(s.playerFacingAngle) * 110f
        executeToolAt(targetX, targetY)
    }

    fun onWorldTap(worldX: Float, worldY: Float) {
        val s = _worldState.value
        val angle = atan2(worldY - s.playerY, worldX - s.playerX)
        _worldState.update { it.copy(playerFacingAngle = angle) }
        executeToolAt(worldX, worldY)
    }

    private fun executeToolAt(worldX: Float, worldY: Float) {
        val state = _worldState.value
        if (state.isPaused) return
        val progress = currentProgressOrDefault()
        val tool = state.equippedTool
        val nowMs = System.currentTimeMillis()
        val cooldown = tool.cooldownForLevel(progress.fireRateLevel(tool.id))
        if (nowMs - lastActionTimeMs < cooldown) return
        lastActionTimeMs = nowMs

        val dmgBase = tool.damageForLevel(progress.damageLevel(tool.id))
        val reach = tool.reachForLevel(progress.capacityLevel(tool.id))
        val facingAngle = atan2(worldY - state.playerY, worldX - state.playerX)

        // Special 1: Nitro Bomb Drop
        if (tool == WeaponType.BLAST_LAUNCHER) {
            val dropDist = hypot(worldX - state.playerX, worldY - state.playerY).coerceAtMost(reach)
            val bx = (state.playerX + cos(facingAngle) * dropDist).coerceIn(80f, state.worldWidth - 80f)
            val by = (state.playerY + sin(facingAngle) * dropDist).coerceIn(state.walkableMinY, state.worldHeight - 70f)
            val bomb = WorldBomb(
                id = nextBombId++,
                x = bx,
                y = by,
                fuseRemaining = 0.85f,
                maxFuse = 0.85f,
                damage = dmgBase,
                blastRadius = reach * 0.95f
            )
            soundEngine.playReload()
            _worldState.update { it.copy(bombs = it.bombs + bomb, playerFacingAngle = facingAngle) }
            return
        }

        // Special 2: Gravity Fling (Grab then Throw!)
        if (tool == WeaponType.SHOTGUN) {
            val grabbedId = state.grabbedEnemyId
            if (grabbedId != null) {
                // Fling grabbed enemy in target direction!
                val enemies = state.enemies.toMutableList()
                val idx = enemies.indexOfFirst { it.instanceId == grabbedId && !it.isDying }
                if (idx >= 0) {
                    val e = enemies[idx]
                    val throwVx = cos(facingAngle) * 920f
                    val throwVy = sin(facingAngle) * 920f
                    enemies[idx] = e.copy(
                        isGrabbed = false,
                        vx = throwVx,
                        vy = throwVy,
                        provoked = true
                    )
                    applyHitToEnemyIndex(
                        idx = idx,
                        damage = dmgBase,
                        knockVx = throwVx,
                        knockVy = throwVy,
                        enemies = enemies,
                        particles = state.bloodParticles.toMutableList(),
                        decals = state.groundDecals.toMutableList(),
                        dmgTexts = state.damageTexts.toMutableList(),
                        isCritForced = true
                    ) { updatedStats, hitCount, killCount ->
                        soundEngine.playWeaponFire(tool)
                        if (killCount > 0) soundEngine.playKill() else if (hitCount > 0) soundEngine.playBloodHit()
                        _worldState.update {
                            it.copy(
                                enemies = enemies,
                                grabbedEnemyId = null,
                                playerFacingAngle = facingAngle,
                                screenShake = 9f,
                                sessionStats = updatedStats
                            )
                        }
                    }
                    return
                }
            } else {
                // Find closest enemy within reach to grab
                val target = state.enemies
                    .filter { !it.isDying && hypot(it.x - state.playerX, it.y - state.playerY) <= reach }
                    .minByOrNull { hypot(it.x - worldX, it.y - worldY) }
                if (target != null) {
                    soundEngine.playReload()
                    _worldState.update { s ->
                        s.copy(
                            grabbedEnemyId = target.instanceId,
                            playerFacingAngle = facingAngle,
                            enemies = s.enemies.map {
                                if (it.instanceId == target.instanceId) it.copy(isGrabbed = true, statusPopupTimer = 3.0f) else it
                            }
                        )
                    }
                    return
                }
            }
        }

        // Standard Melee / Slash / Hammer AoE
        soundEngine.playWeaponFire(tool)
        val enemies = state.enemies.toMutableList()
        val particles = state.bloodParticles.toMutableList()
        val decals = state.groundDecals.toMutableList()
        val dmgTexts = state.damageTexts.toMutableList()
        val slashes = state.slashEffects.toMutableList()

        slashes.add(
            MeleeSlashEffect(
                x = state.playerX,
                y = state.playerY,
                angleRad = facingAngle,
                radius = reach,
                arcDegrees = tool.arcDegrees,
                weapon = tool,
                life = 0.16f,
                maxLife = 0.16f
            )
        )

        var stats = state.sessionStats
        var combo = state.comboCount
        var comboTimer = state.comboTimer
        var hitCount = 0
        var killCount = 0

        val halfArcRad = (tool.arcDegrees * 0.5f) * (PI.toFloat() / 180f)
        for (i in enemies.indices) {
            val e = enemies[i]
            if (e.isDying) continue
            val dx = e.x - state.playerX
            val dy = e.y - state.playerY
            val dist = hypot(dx, dy)
            val bodyMargin = 38f * e.type.scaleFactor
            if (dist <= reach + bodyMargin) {
                val angleToEnemy = atan2(dy, dx)
                val angleDiff = kotlin.math.abs(normalizeAngle(angleToEnemy - facingAngle))
                if (tool.arcDegrees >= 359f || angleDiff <= halfArcRad || dist <= 55f) {
                    hitCount++
                    val isCrit = Random.nextFloat() < 0.24f
                    val dmg = if (isCrit) (dmgBase * 1.55f).toInt() else dmgBase
                    val dirMag = dist.coerceAtLeast(1f)
                    val knockStrength = when (tool) {
                        WeaponType.RAIL_RIFLE -> 640f
                        WeaponType.DUAL_SMG -> 340f
                        else -> 420f
                    }
                    val kvx = (dx / dirMag) * knockStrength
                    val kvy = (dy / dirMag) * knockStrength
                    val killed = applySingleHit(
                        idx = i,
                        dmg = dmg,
                        isCrit = isCrit,
                        kvx = kvx,
                        kvy = kvy,
                        enemies = enemies,
                        particles = particles,
                        decals = decals,
                        dmgTexts = dmgTexts
                    )
                    if (killed) {
                        killCount++
                        combo++
                        comboTimer = 2.8f
                        stats = recordKillInStats(stats, e.type, combo)
                    }
                }
            }
        }

        if (killCount > 0) soundEngine.playKill() else if (hitCount > 0) soundEngine.playBloodHit()

        val shake = when {
            tool == WeaponType.RAIL_RIFLE -> 11f
            killCount > 0 -> 7f
            hitCount > 0 -> 4f
            else -> 0f
        }

        _worldState.update {
            it.copy(
                playerFacingAngle = facingAngle,
                enemies = enemies,
                bloodParticles = particles.takeLast(180),
                groundDecals = decals.takeLast(85),
                damageTexts = dmgTexts.takeLast(28),
                slashEffects = slashes.takeLast(8),
                comboCount = combo,
                comboTimer = comboTimer,
                screenShake = maxOf(it.screenShake, shake),
                sessionStats = stats
            )
        }
    }

    private fun applyHitToEnemyIndex(
        idx: Int,
        damage: Int,
        knockVx: Float,
        knockVy: Float,
        enemies: MutableList<ActiveEnemy>,
        particles: MutableList<BloodParticle>,
        decals: MutableList<GroundBloodDecal>,
        dmgTexts: MutableList<FloatingDamageText>,
        isCritForced: Boolean,
        onDone: (SandboxSessionStats, Int, Int) -> Unit
    ) {
        val state = _worldState.value
        var stats = state.sessionStats
        var combo = state.comboCount
        val e = enemies[idx]
        val killed = applySingleHit(idx, damage, isCritForced, knockVx, knockVy, enemies, particles, decals, dmgTexts)
        if (killed) {
            combo++
            stats = recordKillInStats(stats, e.type, combo)
        }
        _worldState.update {
            it.copy(
                bloodParticles = particles.takeLast(180),
                groundDecals = decals.takeLast(85),
                damageTexts = dmgTexts.takeLast(28),
                comboCount = combo,
                comboTimer = if (killed) 2.8f else it.comboTimer
            )
        }
        onDone(stats, 1, if (killed) 1 else 0)
    }

    private fun applySingleHit(
        idx: Int,
        dmg: Int,
        isCrit: Boolean,
        kvx: Float,
        kvy: Float,
        enemies: MutableList<ActiveEnemy>,
        particles: MutableList<BloodParticle>,
        decals: MutableList<GroundBloodDecal>,
        dmgTexts: MutableList<FloatingDamageText>
    ): Boolean {
        val enemy = enemies[idx]
        val remainingHp = (enemy.currentHp - dmg).coerceAtLeast(0)

        // Blood burst
        val count = if (remainingHp == 0) 20 else 11
        repeat(count) {
            val angle = Random.nextFloat() * 6.28f
            val speed = 110f + Random.nextFloat() * 280f
            particles.add(
                BloodParticle(
                    x = enemy.x,
                    y = enemy.y - 12f,
                    vx = cos(angle) * speed + kvx * 0.25f,
                    vy = sin(angle) * speed - 130f,
                    radius = 3.5f + Random.nextFloat() * 5.5f,
                    life = 0.50f + Random.nextFloat() * 0.25f,
                    maxLife = 0.75f,
                    isDarkDrop = Random.nextBoolean()
                )
            )
        }

        // Pavement splatter decal
        decals.add(
            GroundBloodDecal(
                x = enemy.x + (Random.nextFloat() - 0.5f) * 28f,
                y = enemy.y + 34f * enemy.type.scaleFactor,
                radius = if (remainingHp == 0) 24f else 14f,
                stretchX = 1.45f + Random.nextFloat() * 0.55f,
                life = 10f,
                maxLife = 10f
            )
        )

        dmgTexts.add(
            FloatingDamageText(
                id = nextDamageTextId++,
                x = enemy.x,
                y = enemy.y - 54f * enemy.type.scaleFactor,
                text = if (isCrit) "CRIT -$dmg" else "-$dmg",
                isCritical = isCrit,
                life = 0.80f,
                maxLife = 0.80f
            )
        )

        return if (remainingHp <= 0) {
            enemies[idx] = enemy.copy(
                currentHp = 0,
                vx = kvx,
                vy = kvy,
                hitFlashTimer = 0.18f,
                statusPopupTimer = 0.85f,
                bloodMarkCount = (enemy.bloodMarkCount + 3).coerceAtMost(8),
                isGrabbed = false,
                isDying = true,
                deathTimer = 0.42f
            )
            true
        } else {
            enemies[idx] = enemy.copy(
                currentHp = remainingHp,
                vx = kvx,
                vy = kvy,
                provoked = true,
                hitFlashTimer = 0.15f,
                statusPopupTimer = 3.0f,
                bloodMarkCount = (enemy.bloodMarkCount + 1).coerceAtMost(6)
            )
            false
        }
    }

    private fun recordKillInStats(
        current: SandboxSessionStats,
        type: EnemyType,
        combo: Int
    ): SandboxSessionStats {
        val bonus = (combo - 1).coerceAtMost(6) * 2
        val earned = type.coinReward + bonus
        pendingKillsTotal += 1
        pendingCoins += earned
        if (_activeRoom.value != null) {
            pendingRoomSharedKills += 1L
        }
        _unflushedKills.value = pendingKillsTotal
        _unflushedCoins.value = pendingCoins
        when (type) {
            EnemyType.WIN_95 -> pendingWin95++
            EnemyType.WIN_XP -> pendingWinXp++
            EnemyType.WIN_7 -> pendingWin7++
            EnemyType.WIN_11 -> pendingWin11++
            EnemyType.STICKMAN -> pendingStickman++
            EnemyType.BSOD_BOSS -> pendingBoss++
        }
        if (pendingKillsTotal >= 3) {
            flushPendingProgress()
        }
        return current.copy(
            sessionKills = current.sessionKills + 1,
            sessionCoins = current.sessionCoins + earned,
            maxCombo = maxOf(current.maxCombo, combo),
            killsWin95 = current.killsWin95 + if (type == EnemyType.WIN_95) 1 else 0,
            killsWinXp = current.killsWinXp + if (type == EnemyType.WIN_XP) 1 else 0,
            killsWin7 = current.killsWin7 + if (type == EnemyType.WIN_7) 1 else 0,
            killsWin11 = current.killsWin11 + if (type == EnemyType.WIN_11) 1 else 0,
            killsStickman = current.killsStickman + if (type == EnemyType.STICKMAN) 1 else 0,
            killsBoss = current.killsBoss + if (type == EnemyType.BSOD_BOSS) 1 else 0
        )
    }

    fun flushPendingProgress() {
        if (pendingKillsTotal == 0 && pendingCoins == 0) return
        val progress = currentProgressOrDefault()
        val dKills = pendingKillsTotal
        val dCoins = pendingCoins
        val d95 = pendingWin95
        val dXp = pendingWinXp
        val d7 = pendingWin7
        val d11 = pendingWin11
        val dStick = pendingStickman
        val dBoss = pendingBoss

        pendingKillsTotal = 0
        pendingCoins = 0
        _unflushedKills.value = 0
        _unflushedCoins.value = 0
        pendingWin95 = 0
        pendingWinXp = 0
        pendingWin7 = 0
        pendingWin11 = 0
        pendingStickman = 0
        pendingBoss = 0

        viewModelScope.launch {
            progressSource.commitStageResult(
                coins = progress.coins + dCoins,
                highestUnlockedStage = progress.highestUnlockedStage,
                totalKills = progress.totalKills + dKills,
                killsWin95 = progress.killsWin95 + d95,
                killsWinXp = progress.killsWinXp + dXp,
                killsWin7 = progress.killsWin7 + d7,
                killsWin11 = progress.killsWin11 + d11,
                killsStickman = progress.killsStickman + dStick,
                killsBoss = progress.killsBoss + dBoss,
                stageStars = progress.stageStars
            )
        }
    }

    private fun startSimulationLoop() {
        loopJob?.cancel()
        loopJob = viewModelScope.launch {
            var prev = System.nanoTime()
            while (isActive) {
                delay(16L)
                val now = System.nanoTime()
                val dt = ((now - prev) / 1_000_000_000f).coerceIn(0.005f, 0.05f)
                prev = now
                tickWorld(dt)
            }
        }
    }

    private fun tickWorld(dt: Float) {
        val s = _worldState.value
        if (s.isPaused) return

        // 1. Player movement & dash physics
        var pVx = s.playerVx
        var pVy = s.playerVy
        var dashTimer = (s.dashActiveTimer - dt).coerceAtLeast(0f)
        val dashCd = (s.dashCooldown - dt).coerceAtLeast(0f)
        val inputMag = hypot(moveInputX, moveInputY)
        var facing = s.playerFacingAngle
        var animPhase = s.playerAnimPhase

        if (dashTimer <= 0f) {
            val moveSpeed = 370f
            pVx = moveInputX * moveSpeed
            pVy = moveInputY * moveSpeed
            if (inputMag > 0.12f) {
                facing = atan2(moveInputY, moveInputX)
                animPhase += dt * (10f + inputMag * 5f)
            }
        } else {
            animPhase += dt * 18f
        }

        val nextPx = (s.playerX + pVx * dt).coerceIn(60f, s.worldWidth - 60f)
        val nextPy = (s.playerY + pVy * dt).coerceIn(s.walkableMinY, s.worldHeight - 60f)

        // Passive player HP regeneration in sandbox so exploration never ends abruptly
        var playerHp = s.playerHp
        if (playerHp <= 0) {
            playerHp = s.playerMaxHp
        }

        // 2. Ambient open-world population
        val enemies = s.enemies.toMutableList()
        autoSpawnTimerSec += dt
        if (s.autoPopulate && autoSpawnTimerSec >= 1.8f && enemies.count { !it.isDying } < 14) {
            autoSpawnTimerSec = 0f
            val pool = listOf(
                EnemyType.STICKMAN,
                EnemyType.STICKMAN,
                EnemyType.WIN_95,
                EnemyType.WIN_XP,
                EnemyType.WIN_7,
                EnemyType.WIN_11
            )
            val chosen = pool[Random.nextInt(pool.size)]
            val angle = Random.nextFloat() * 6.28f
            val dist = 380f + Random.nextFloat() * 440f
            val sx = (nextPx + cos(angle) * dist).coerceIn(110f, s.worldWidth - 110f)
            val sy = (nextPy + sin(angle) * dist).coerceIn(s.walkableMinY, s.worldHeight - 75f)
            enemies.add(createEnemy(chosen, sx, sy))
        }

        val particles = s.bloodParticles.toMutableList()
        val decals = s.groundDecals.toMutableList()
        val dmgTexts = s.damageTexts.toMutableList()
        val slashes = s.slashEffects.toMutableList()

        // 3. Process bombs
        val activeBombs = mutableListOf<WorldBomb>()
        for (bomb in s.bombs) {
            val nf = bomb.fuseRemaining - dt
            if (nf <= 0f) {
                soundEngine.playWeaponFire(WeaponType.BLAST_LAUNCHER)
                slashes.add(
                    MeleeSlashEffect(
                        x = bomb.x,
                        y = bomb.y,
                        angleRad = 0f,
                        radius = bomb.blastRadius,
                        arcDegrees = 360f,
                        weapon = WeaponType.BLAST_LAUNCHER,
                        life = 0.25f,
                        maxLife = 0.25f
                    )
                )
                for (i in enemies.indices) {
                    val e = enemies[i]
                    if (e.isDying) continue
                    val dist = hypot(e.x - bomb.x, e.y - bomb.y)
                    if (dist <= bomb.blastRadius) {
                        val falloff = (1f - (dist / bomb.blastRadius) * 0.45f).coerceIn(0.4f, 1f)
                        val dmg = (bomb.damage * falloff).toInt()
                        val d = dist.coerceAtLeast(1f)
                        val kvx = ((e.x - bomb.x) / d) * 780f
                        val kvy = ((e.y - bomb.y) / d) * 780f
                        val killed = applySingleHit(i, dmg, true, kvx, kvy, enemies, particles, decals, dmgTexts)
                        if (killed) {
                            val newCombo = s.comboCount + 1
                            _worldState.update {
                                it.copy(
                                    comboCount = newCombo,
                                    comboTimer = 2.8f,
                                    sessionStats = recordKillInStats(it.sessionStats, e.type, newCombo)
                                )
                            }
                        }
                    }
                }
            } else {
                activeBombs.add(bomb.copy(fuseRemaining = nf))
            }
        }

        // 4. Update all enemies (AI + Gravity Grab + Chaos FFA brawling!)
        val updatedEnemies = mutableListOf<ActiveEnemy>()
        var grabbedStillAlive = false
        for (i in enemies.indices) {
            val e = enemies[i]
            if (e.isDying) {
                val nd = e.deathTimer - dt
                if (nd > 0f) {
                    updatedEnemies.add(
                        e.copy(
                            x = (e.x + e.vx * dt).coerceIn(60f, s.worldWidth - 60f),
                            y = (e.y + e.vy * dt).coerceIn(s.walkableMinY, s.worldHeight - 60f),
                            vx = e.vx * 0.88f,
                            vy = e.vy * 0.88f,
                            deathTimer = nd
                        )
                    )
                }
                continue
            }

            if (e.isGrabbed && s.grabbedEnemyId == e.instanceId) {
                grabbedStillAlive = true
                val holdX = (nextPx + cos(facing) * 85f).coerceIn(60f, s.worldWidth - 60f)
                val holdY = (nextPy + sin(facing) * 85f - 14f).coerceIn(s.walkableMinY, s.worldHeight - 60f)
                updatedEnemies.add(
                    e.copy(
                        x = holdX,
                        y = holdY,
                        vx = 0f,
                        vy = 0f,
                        animPhase = e.animPhase + dt * 16f,
                        statusPopupTimer = 2.0f
                    )
                )
                continue
            }

            var nvx = e.vx * 0.86f
            var nvy = e.vy * 0.86f
            var wTimer = e.wanderTimer - dt
            var wDirX = e.wanderDirX
            var wDirY = e.wanderDirY
            var atkCd = (e.attackCooldown - dt).coerceAtLeast(0f)

            val distToPlayer = hypot(nextPx - e.x, nextPy - e.y)
            var desiredVx = 0f
            var desiredVy = 0f

            when (s.aiMode) {
                WorldAiMode.FREE_ROAM -> {
                    if (e.provoked && distToPlayer < 480f) {
                        val d = distToPlayer.coerceAtLeast(1f)
                        desiredVx = ((nextPx - e.x) / d) * e.type.speedUnitsPerSec
                        desiredVy = ((nextPy - e.y) / d) * e.type.speedUnitsPerSec
                    } else {
                        if (wTimer <= 0f) {
                            wTimer = 1.5f + Random.nextFloat() * 2.5f
                            val ang = Random.nextFloat() * 6.28f
                            wDirX = cos(ang)
                            wDirY = sin(ang)
                        }
                        desiredVx = wDirX * e.type.speedUnitsPerSec * 0.45f
                        desiredVy = wDirY * e.type.speedUnitsPerSec * 0.45f
                    }
                }

                WorldAiMode.HOSTILE -> {
                    if (distToPlayer < 650f || e.provoked) {
                        val d = distToPlayer.coerceAtLeast(1f)
                        desiredVx = ((nextPx - e.x) / d) * e.type.speedUnitsPerSec
                        desiredVy = ((nextPy - e.y) / d) * e.type.speedUnitsPerSec
                        if (distToPlayer < 62f && atkCd <= 0f) {
                            atkCd = 1.05f
                            playerHp = (playerHp - e.type.attackDamage).coerceAtLeast(0)
                        }
                    } else {
                        if (wTimer <= 0f) {
                            wTimer = 1.8f + Random.nextFloat() * 2.0f
                            val ang = Random.nextFloat() * 6.28f
                            wDirX = cos(ang)
                            wDirY = sin(ang)
                        }
                        desiredVx = wDirX * e.type.speedUnitsPerSec * 0.5f
                        desiredVy = wDirY * e.type.speedUnitsPerSec * 0.5f
                    }
                }

                WorldAiMode.CHAOS_FFA -> {
                    // Find closest enemy of a different type OR player if close
                    var targetEnemyIdx = -1
                    var bestDist = 420f
                    for (j in enemies.indices) {
                        if (i == j) continue
                        val other = enemies[j]
                        if (other.isDying || other.type == e.type) continue
                        val d = hypot(other.x - e.x, other.y - e.y)
                        if (d < bestDist) {
                            bestDist = d
                            targetEnemyIdx = j
                        }
                    }
                    if (targetEnemyIdx >= 0 && (bestDist < distToPlayer || distToPlayer > 280f)) {
                        val foe = enemies[targetEnemyIdx]
                        val d = bestDist.coerceAtLeast(1f)
                        desiredVx = ((foe.x - e.x) / d) * e.type.speedUnitsPerSec
                        desiredVy = ((foe.y - e.y) / d) * e.type.speedUnitsPerSec
                        if (bestDist < 58f && atkCd <= 0f) {
                            atkCd = 0.95f
                            val killedFoe = applySingleHit(
                                idx = targetEnemyIdx,
                                dmg = e.type.attackDamage + 8,
                                isCrit = false,
                                kvx = ((foe.x - e.x) / d) * 260f,
                                kvy = ((foe.y - e.y) / d) * 260f,
                                enemies = enemies,
                                particles = particles,
                                decals = decals,
                                dmgTexts = dmgTexts
                            )
                            if (killedFoe) {
                                val c = _worldState.value.comboCount + 1
                                _worldState.update {
                                    it.copy(
                                        comboCount = c,
                                        comboTimer = 2.8f,
                                        sessionStats = recordKillInStats(it.sessionStats, foe.type, c)
                                    )
                                }
                            }
                        }
                    } else if (distToPlayer < 480f || e.provoked) {
                        val d = distToPlayer.coerceAtLeast(1f)
                        desiredVx = ((nextPx - e.x) / d) * e.type.speedUnitsPerSec
                        desiredVy = ((nextPy - e.y) / d) * e.type.speedUnitsPerSec
                        if (distToPlayer < 62f && atkCd <= 0f) {
                            atkCd = 1.15f
                            playerHp = (playerHp - e.type.attackDamage).coerceAtLeast(0)
                        }
                    } else {
                        if (wTimer <= 0f) {
                            wTimer = 1.5f + Random.nextFloat() * 2.0f
                            val ang = Random.nextFloat() * 6.28f
                            wDirX = cos(ang)
                            wDirY = sin(ang)
                        }
                        desiredVx = wDirX * e.type.speedUnitsPerSec * 0.5f
                        desiredVy = wDirY * e.type.speedUnitsPerSec * 0.5f
                    }
                }
            }

            if (hypot(nvx, nvy) < 25f) {
                nvx = 0f
                nvy = 0f
            }

            val totalVx = desiredVx + nvx
            val totalVy = desiredVy + nvy
            val nx = (e.x + totalVx * dt).coerceIn(70f, s.worldWidth - 70f)
            val ny = (e.y + totalVy * dt).coerceIn(s.walkableMinY, s.worldHeight - 65f)

            updatedEnemies.add(
                e.copy(
                    x = nx,
                    y = ny,
                    vx = nvx,
                    vy = nvy,
                    wanderDirX = wDirX,
                    wanderDirY = wDirY,
                    wanderTimer = wTimer,
                    attackCooldown = atkCd,
                    animPhase = e.animPhase + dt * (6f + hypot(totalVx, totalVy) * 0.03f),
                    hitFlashTimer = (e.hitFlashTimer - dt).coerceAtLeast(0f),
                    statusPopupTimer = (e.statusPopupTimer - dt).coerceAtLeast(0f)
                )
            )
        }

        // Update particles, decals, damage texts, slash arcs
        val updatedParticles = particles.mapNotNull { p ->
            val nl = p.life - dt
            if (nl <= 0f) null
            else p.copy(x = p.x + p.vx * dt, y = p.y + p.vy * dt, vy = p.vy + 420f * dt, life = nl)
        }
        val updatedDecals = decals.mapNotNull { d ->
            val nl = d.life - dt
            if (nl <= 0f) null else d.copy(life = nl)
        }
        val updatedDmgTexts = dmgTexts.mapNotNull { t ->
            val nl = t.life - dt
            if (nl <= 0f) null else t.copy(y = t.y - 45f * dt, life = nl)
        }
        val updatedSlashes = slashes.mapNotNull { sl ->
            val nl = sl.life - dt
            if (nl <= 0f) null else sl.copy(life = nl)
        }

        val latest = _worldState.value
        val nextComboTimer = (latest.comboTimer - dt).coerceAtLeast(0f)
        val nextComboCount = if (nextComboTimer <= 0f) 0 else latest.comboCount
        val nextShake = (latest.screenShake - dt * 32f).coerceAtLeast(0f)

        _worldState.value = latest.copy(
            playerX = nextPx,
            playerY = nextPy,
            playerVx = pVx,
            playerVy = pVy,
            playerFacingAngle = facing,
            playerAnimPhase = animPhase,
            playerHp = playerHp,
            dashCooldown = dashCd,
            dashActiveTimer = dashTimer,
            grabbedEnemyId = if (grabbedStillAlive) latest.grabbedEnemyId else null,
            enemies = updatedEnemies,
            bombs = activeBombs,
            bloodParticles = updatedParticles,
            groundDecals = updatedDecals,
            damageTexts = updatedDmgTexts,
            slashEffects = updatedSlashes,
            comboCount = nextComboCount,
            comboTimer = nextComboTimer,
            screenShake = nextShake
        )
    }

    private fun createInitialWorldState(): SandboxWorldState {
        val props = buildList {
            // Park benches, crates, and lamps grounded on the unified park & plaza
            for (x in 320..2900 step 430) {
                add(WorldProp(x.toFloat(), 440f, PropKind.LAMP))
                add(WorldProp(x.toFloat() + 140f, 920f, PropKind.LAMP))
            }
            add(WorldProp(580f, 590f, PropKind.BENCH))
            add(WorldProp(1120f, 820f, PropKind.BENCH))
            add(WorldProp(1600f, 640f, PropKind.FOUNTAIN_PILLAR))
            add(WorldProp(2180f, 790f, PropKind.BENCH))
            add(WorldProp(2740f, 610f, PropKind.CRATE))
            add(WorldProp(840f, 940f, PropKind.CRATE))
            add(WorldProp(1940f, 490f, PropKind.CRATE))
        }

        val starterRoster = listOf(
            EnemyType.WIN_95,
            EnemyType.WIN_XP,
            EnemyType.WIN_7,
            EnemyType.WIN_11,
            EnemyType.STICKMAN,
            EnemyType.STICKMAN,
            EnemyType.WIN_95,
            EnemyType.WIN_XP,
            EnemyType.WIN_7,
            EnemyType.WIN_11,
            EnemyType.STICKMAN,
            EnemyType.STICKMAN
        )
        val initialEnemies = starterRoster.map { type ->
            val sx = Random.nextFloat() * 2500f + 350f
            val sy = Random.nextFloat() * 540f + 430f
            createEnemy(type, sx, sy)
        }

        return SandboxWorldState(
            enemies = initialEnemies,
            props = props
        )
    }

    private fun createEnemy(type: EnemyType, x: Float, y: Float): ActiveEnemy {
        return ActiveEnemy(
            instanceId = nextEntityId++,
            type = type,
            x = x,
            y = y,
            wanderDirX = if (Random.nextBoolean()) 1f else -1f,
            wanderDirY = (Random.nextFloat() - 0.5f),
            wanderTimer = 1f + Random.nextFloat() * 2f,
            maxHp = type.baseHp,
            currentHp = type.baseHp,
            animPhase = Random.nextFloat() * 6.28f
        )
    }

    private fun normalizeAngle(angle: Float): Float {
        var a = angle
        while (a > PI) a -= (2.0 * PI).toFloat()
        while (a < -PI) a += (2.0 * PI).toFloat()
        return a
    }

    private fun currentProgressOrDefault(): PlayerProgress {
        return (progressState.value as? ProgressUiState.Ready)?.progress
            ?: PlayerProgress(userId = currentUserId)
    }

    override fun onCleared() {
        super.onCleared()
        flushPendingProgress()
        leaveMultiplayerRoom()
        publicRoomsJob?.cancel()
        loopJob?.cancel()
    }

    enum class WeaponStat(val label: String) {
        DAMAGE("Damage"),
        FIRE_RATE("Attack Speed"),
        CAPACITY("Reach / Radius")
    }

    private companion object {
        const val TAG = "GameEngineVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
