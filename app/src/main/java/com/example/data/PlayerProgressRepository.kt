package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class PlayerProgressRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeProgress(userId: String): Flow<PlayerProgress?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val docPath = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            PlayerProgress::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docPath)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureInitialProfile(userId: String): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().awaitTask()
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "coins" to 150L,
                    "highestUnlockedStage" to 1L,
                    "totalKills" to 0L,
                    "killsWin95" to 0L,
                    "killsWinXp" to 0L,
                    "killsWin7" to 0L,
                    "killsWin11" to 0L,
                    "killsStickman" to 0L,
                    "killsBoss" to 0L,
                    "equippedWeaponId" to WeaponType.PISTOL.id,
                    "unlockedWeapons" to listOf(WeaponType.PISTOL.id),
                    "weaponDamageLevels" to mapOf(WeaponType.PISTOL.id to 1L),
                    "weaponFireRateLevels" to mapOf(WeaponType.PISTOL.id to 1L),
                    "weaponCapacityLevels" to mapOf(WeaponType.PISTOL.id to 1L),
                    "stageStars" to emptyMap<String, Long>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).awaitTask()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun commitShopUpdate(
        userId: String,
        coins: Long,
        equippedWeaponId: String,
        unlockedWeapons: List<String>,
        weaponDamageLevels: Map<String, Long>,
        weaponFireRateLevels: Map<String, Long>,
        weaponCapacityLevels: Map<String, Long>
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(coins in 0L..10_000_000L) { "Coins out of valid range." }
            require(unlockedWeapons.isNotEmpty() && unlockedWeapons.size <= 5) { "Invalid weapon list." }
            require(equippedWeaponId in unlockedWeapons) { "Equipped weapon must be unlocked." }
            val docRef = db.collection("users").document(uid)
            docRef.update(
                mapOf(
                    "coins" to coins,
                    "equippedWeaponId" to equippedWeaponId,
                    "unlockedWeapons" to unlockedWeapons,
                    "weaponDamageLevels" to weaponDamageLevels,
                    "weaponFireRateLevels" to weaponFireRateLevels,
                    "weaponCapacityLevels" to weaponCapacityLevels,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun commitStageResult(
        userId: String,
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
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(coins in 0L..10_000_000L) { "Coins out of range." }
            require(highestUnlockedStage in 1L..6L) { "Stage out of range." }
            val docRef = db.collection("users").document(uid)
            docRef.update(
                mapOf(
                    "coins" to coins,
                    "highestUnlockedStage" to highestUnlockedStage,
                    "totalKills" to totalKills,
                    "killsWin95" to killsWin95,
                    "killsWinXp" to killsWinXp,
                    "killsWin7" to killsWin7,
                    "killsWin11" to killsWin11,
                    "killsStickman" to killsStickman,
                    "killsBoss" to killsBoss,
                    "stageStars" to stageStars,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
