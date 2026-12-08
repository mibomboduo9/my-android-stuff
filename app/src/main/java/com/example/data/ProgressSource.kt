package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

interface ProgressSource {
    fun observeProgress(): Flow<PlayerProgress?>
    suspend fun ensureInitialProfile(): Result<Unit>
    suspend fun commitShopUpdate(
        coins: Long,
        equippedWeaponId: String,
        unlockedWeapons: List<String>,
        weaponDamageLevels: Map<String, Long>,
        weaponFireRateLevels: Map<String, Long>,
        weaponCapacityLevels: Map<String, Long>
    ): Result<Unit>

    suspend fun commitStageResult(
        coins: Long,
        highestUnlockedStage: Long,
        totalKills: Long,
        killsWin95: Long,
        killsWinXp: Long,
        killsWin7: Long,
        killsWin11: Long,
        killsStickman: Long,
        killsBoss: Long,
        stageStars: Map<String, Long>
    ): Result<Unit>
}

class CloudProgressSource(
    private val repository: PlayerProgressRepository,
    private val userId: String
) : ProgressSource {

    override fun observeProgress(): Flow<PlayerProgress?> = repository.observeProgress(userId)

    override suspend fun ensureInitialProfile(): Result<Unit> =
        repository.ensureInitialProfile(userId)

    override suspend fun commitShopUpdate(
        coins: Long,
        equippedWeaponId: String,
        unlockedWeapons: List<String>,
        weaponDamageLevels: Map<String, Long>,
        weaponFireRateLevels: Map<String, Long>,
        weaponCapacityLevels: Map<String, Long>
    ): Result<Unit> = repository.commitShopUpdate(
        userId = userId,
        coins = coins,
        equippedWeaponId = equippedWeaponId,
        unlockedWeapons = unlockedWeapons,
        weaponDamageLevels = weaponDamageLevels,
        weaponFireRateLevels = weaponFireRateLevels,
        weaponCapacityLevels = weaponCapacityLevels
    )

    override suspend fun commitStageResult(
        coins: Long,
        highestUnlockedStage: Long,
        totalKills: Long,
        killsWin95: Long,
        killsWinXp: Long,
        killsWin7: Long,
        killsWin11: Long,
        killsStickman: Long,
        killsBoss: Long,
        stageStars: Map<String, Long>
    ): Result<Unit> = repository.commitStageResult(
        userId = userId,
        coins = coins,
        highestUnlockedStage = highestUnlockedStage,
        totalKills = totalKills,
        killsWin95 = killsWin95,
        killsWinXp = killsWinXp,
        killsWin7 = killsWin7,
        killsWin11 = killsWin11,
        killsStickman = killsStickman,
        killsBoss = killsBoss,
        stageStars = stageStars
    )
}

class GuestProgressSource(context: Context) : ProgressSource {
    private val prefs = context.applicationContext.getSharedPreferences(
        "plaza_blitz_guest_prefs",
        Context.MODE_PRIVATE
    )
    private val state = MutableStateFlow(loadFromPrefs())

    override fun observeProgress(): Flow<PlayerProgress?> = state.asStateFlow()

    override suspend fun ensureInitialProfile(): Result<Unit> {
        if (!prefs.contains(KEY_PROFILE_JSON)) {
            saveToPrefs(state.value)
        }
        return Result.success(Unit)
    }

    override suspend fun commitShopUpdate(
        coins: Long,
        equippedWeaponId: String,
        unlockedWeapons: List<String>,
        weaponDamageLevels: Map<String, Long>,
        weaponFireRateLevels: Map<String, Long>,
        weaponCapacityLevels: Map<String, Long>
    ): Result<Unit> {
        val updated = state.value.copy(
            coins = coins.coerceIn(0L, 10_000_000L),
            equippedWeaponId = equippedWeaponId,
            unlockedWeapons = unlockedWeapons,
            weaponDamageLevels = weaponDamageLevels,
            weaponFireRateLevels = weaponFireRateLevels,
            weaponCapacityLevels = weaponCapacityLevels
        )
        saveToPrefs(updated)
        state.value = updated
        return Result.success(Unit)
    }

    override suspend fun commitStageResult(
        coins: Long,
        highestUnlockedStage: Long,
        totalKills: Long,
        killsWin95: Long,
        killsWinXp: Long,
        killsWin7: Long,
        killsWin11: Long,
        killsStickman: Long,
        killsBoss: Long,
        stageStars: Map<String, Long>
    ): Result<Unit> {
        val updated = state.value.copy(
            coins = coins.coerceIn(0L, 10_000_000L),
            highestUnlockedStage = highestUnlockedStage.coerceIn(1L, 6L),
            totalKills = totalKills,
            killsWin95 = killsWin95,
            killsWinXp = killsWinXp,
            killsWin7 = killsWin7,
            killsWin11 = killsWin11,
            killsStickman = killsStickman,
            killsBoss = killsBoss,
            stageStars = stageStars
        )
        saveToPrefs(updated)
        state.value = updated
        return Result.success(Unit)
    }

    private fun saveToPrefs(progress: PlayerProgress) {
        val json = JSONObject().apply {
            put("coins", progress.coins)
            put("highestUnlockedStage", progress.highestUnlockedStage)
            put("totalKills", progress.totalKills)
            put("killsWin95", progress.killsWin95)
            put("killsWinXp", progress.killsWinXp)
            put("killsWin7", progress.killsWin7)
            put("killsWin11", progress.killsWin11)
            put("killsStickman", progress.killsStickman)
            put("killsBoss", progress.killsBoss)
            put("equippedWeaponId", progress.equippedWeaponId)
            put("unlockedWeapons", JSONArray(progress.unlockedWeapons))
            put("weaponDamageLevels", mapToJson(progress.weaponDamageLevels))
            put("weaponFireRateLevels", mapToJson(progress.weaponFireRateLevels))
            put("weaponCapacityLevels", mapToJson(progress.weaponCapacityLevels))
            put("stageStars", mapToJson(progress.stageStars))
        }
        prefs.edit().putString(KEY_PROFILE_JSON, json.toString()).apply()
    }

    private fun loadFromPrefs(): PlayerProgress {
        val raw = prefs.getString(KEY_PROFILE_JSON, null) ?: return PlayerProgress(userId = GUEST_USER_ID)
        return try {
            val json = JSONObject(raw)
            val unlockedArr = json.optJSONArray("unlockedWeapons")
            val unlocked = buildList {
                if (unlockedArr != null) {
                    for (i in 0 until unlockedArr.length()) {
                        val w = unlockedArr.optString(i)
                        if (w.isNotBlank()) add(w)
                    }
                }
            }.ifEmpty { listOf(WeaponType.PISTOL.id) }

            PlayerProgress(
                userId = GUEST_USER_ID,
                coins = json.optLong("coins", 150L),
                highestUnlockedStage = json.optLong("highestUnlockedStage", 1L).coerceIn(1L, 6L),
                totalKills = json.optLong("totalKills", 0L),
                killsWin95 = json.optLong("killsWin95", 0L),
                killsWinXp = json.optLong("killsWinXp", 0L),
                killsWin7 = json.optLong("killsWin7", 0L),
                killsWin11 = json.optLong("killsWin11", 0L),
                killsStickman = json.optLong("killsStickman", 0L),
                killsBoss = json.optLong("killsBoss", 0L),
                equippedWeaponId = json.optString("equippedWeaponId", WeaponType.PISTOL.id),
                unlockedWeapons = unlocked,
                weaponDamageLevels = jsonToMap(json.optJSONObject("weaponDamageLevels"))
                    .ifEmpty { mapOf(WeaponType.PISTOL.id to 1L) },
                weaponFireRateLevels = jsonToMap(json.optJSONObject("weaponFireRateLevels"))
                    .ifEmpty { mapOf(WeaponType.PISTOL.id to 1L) },
                weaponCapacityLevels = jsonToMap(json.optJSONObject("weaponCapacityLevels"))
                    .ifEmpty { mapOf(WeaponType.PISTOL.id to 1L) },
                stageStars = jsonToMap(json.optJSONObject("stageStars"))
            )
        } catch (_: Exception) {
            PlayerProgress(userId = GUEST_USER_ID)
        }
    }

    private fun mapToJson(map: Map<String, Long>): JSONObject =
        JSONObject().apply {
            map.forEach { (k, v) -> put(k, v) }
        }

    private fun jsonToMap(obj: JSONObject?): Map<String, Long> {
        if (obj == null) return emptyMap()
        val result = mutableMapOf<String, Long>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            result[k] = obj.optLong(k, 1L)
        }
        return result
    }

    companion object {
        const val GUEST_USER_ID = "guest_local"
        private const val KEY_PROFILE_JSON = "guest_profile_v1"
    }
}
