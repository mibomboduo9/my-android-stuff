package com.example.data

import androidx.annotation.Keep
import com.example.game.RemotePlayerSnapshot
import com.example.game.WorldAiMode
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlin.random.Random

@Keep
@IgnoreExtraProperties
data class MultiplayerRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostUserId: String = "",
    val hostName: String = "",
    val publicRoom: Boolean = true,
    val roomStatus: String = "open",
    val aiMode: String = WorldAiMode.CHAOS_FFA.name,
    val sharedKills: Long = 0L,
    val memberUids: List<String> = emptyList(),
    val players: Map<String, Map<String, Any>> = emptyMap(),
    val latestSpawn: Map<String, Any>? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun extractRemotePlayers(localUid: String): List<RemotePlayerSnapshot> {
        return players.entries
            .filter { it.key != localUid }
            .mapNotNull { (uid, raw) ->
                val name = (raw["name"] as? String)?.take(24) ?: "Player"
                val x = (raw["x"] as? Number)?.toFloat() ?: return@mapNotNull null
                val y = (raw["y"] as? Number)?.toFloat() ?: return@mapNotNull null
                val facing = (raw["facingAngle"] as? Number)?.toFloat() ?: 0f
                val toolId = raw["toolId"] as? String ?: WeaponType.PISTOL.id
                val hp = (raw["hp"] as? Number)?.toInt() ?: 100
                val kills = (raw["sessionKills"] as? Number)?.toInt() ?: 0
                RemotePlayerSnapshot(
                    uid = uid,
                    name = name,
                    x = x,
                    y = y,
                    facingAngle = facing,
                    tool = WeaponType.fromId(toolId),
                    hp = hp,
                    sessionKills = kills
                )
            }
    }

    fun extractSpawnEvent(): RoomSpawnSignal? {
        val raw = latestSpawn ?: return null
        val seq = (raw["seq"] as? Number)?.toLong() ?: return null
        val typeId = raw["typeId"] as? String ?: return null
        val enemyType = EnemyType.entries.firstOrNull { it.id == typeId } ?: return null
        val count = (raw["count"] as? Number)?.toInt()?.coerceIn(1, 10) ?: 1
        val x = (raw["x"] as? Number)?.toFloat() ?: 1600f
        val y = (raw["y"] as? Number)?.toFloat() ?: 720f
        val byUid = raw["byUid"] as? String ?: ""
        return RoomSpawnSignal(seq = seq, type = enemyType, count = count, x = x, y = y, byUid = byUid)
    }
}

data class RoomSpawnSignal(
    val seq: Long,
    val type: EnemyType,
    val count: Int,
    val x: Float,
    val y: Float,
    val byUid: String
)

class MultiplayerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUid(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Sign in with Google to use online Co-Op multiplayer.")
    }

    fun observePublicOpenRooms(): Flow<List<MultiplayerRoom>> = flow {
        requireUid()
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereEqualTo("publicRoom", true)
                .whereEqualTo("roomStatus", "open")
                .limit(15)
                .snapshots()
                .map { querySnap ->
                    querySnap.documents.mapNotNull { doc ->
                        doc.toObject(
                            MultiplayerRoom::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRoom(roomCode: String): Flow<MultiplayerRoom?> = flow {
        val uid = requireUid()
        val normalized = roomCode.trim().uppercase()
        val path = "rooms/$normalized"
        emitAll(
            db.collection("rooms").document(normalized)
                .snapshots()
                .map { doc ->
                    if (!doc.exists()) null
                    else doc.toObject(
                        MultiplayerRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val ex = fsErr ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createRoom(
        hostName: String,
        publicRoom: Boolean,
        aiMode: WorldAiMode,
        playerX: Float,
        playerY: Float,
        facingAngle: Float,
        toolId: String,
        hp: Int
    ): Result<String> {
        val code = generateRoomCode()
        val path = "rooms/$code"
        return try {
            val uid = requireUid()
            val cleanName = hostName.trim().ifBlank { "Player" }.take(24)
            val playerEntry = buildPlayerEntry(cleanName, playerX, playerY, facingAngle, toolId, hp, 0)
            val payload = mapOf(
                "roomCode" to code,
                "hostUserId" to uid,
                "hostName" to cleanName,
                "publicRoom" to publicRoom,
                "roomStatus" to "open",
                "aiMode" to aiMode.name,
                "sharedKills" to 0L,
                "memberUids" to listOf(uid),
                "players" to mapOf(uid to playerEntry),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("rooms").document(code).set(payload).awaitTask()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(
        roomCode: String,
        playerName: String,
        playerX: Float,
        playerY: Float,
        facingAngle: Float,
        toolId: String,
        hp: Int
    ): Result<String> {
        val code = roomCode.trim().uppercase()
        if (!code.matches(Regex("^[A-Z0-9_\\-]{4,12}$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid 4-12 character room code."))
        }
        val path = "rooms/$code"
        return try {
            val uid = requireUid()
            val docRef = db.collection("rooms").document(code)
            val snap = docRef.get().awaitTask()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Room $code not found."))
            }
            val room = snap.toObject(MultiplayerRoom::class.java)
                ?: return Result.failure(IllegalStateException("Invalid room data."))
            if (room.roomStatus != "open") {
                return Result.failure(IllegalStateException("Room $code has already closed."))
            }
            if (uid !in room.memberUids && room.memberUids.size >= 6) {
                return Result.failure(IllegalStateException("Room $code is full (6/6 players)."))
            }

            val cleanName = playerName.trim().ifBlank { "Player" }.take(24)
            val playerEntry = buildPlayerEntry(cleanName, playerX, playerY, facingAngle, toolId, hp, 0)
            if (uid in room.memberUids) {
                docRef.update(
                    mapOf(
                        "players.$uid" to playerEntry,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitTask()
            } else {
                docRef.update(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "players.$uid" to playerEntry,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitTask()
            }
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveOrCloseRoom(roomCode: String, isHost: Boolean): Result<Unit> {
        val code = roomCode.trim().uppercase()
        val path = "rooms/$code"
        return try {
            val uid = requireUid()
            val docRef = db.collection("rooms").document(code)
            if (isHost) {
                docRef.update(
                    mapOf(
                        "roomStatus" to "closed",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitTask()
            } else {
                docRef.update(
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(uid),
                        "players.$uid" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitTask()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncPlayerState(
        roomCode: String,
        playerName: String,
        x: Float,
        y: Float,
        facingAngle: Float,
        toolId: String,
        hp: Int,
        sessionKills: Int,
        sharedKillDelta: Long = 0L
    ): Result<Unit> {
        val code = roomCode.trim().uppercase()
        val path = "rooms/$code"
        return try {
            val uid = requireUid()
            val cleanName = playerName.trim().ifBlank { "Player" }.take(24)
            val entry = buildPlayerEntry(cleanName, x, y, facingAngle, toolId, hp, sessionKills)
            val updates = mutableMapOf<String, Any>(
                "players.$uid" to entry,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sharedKillDelta > 0L) {
                updates["sharedKills"] = FieldValue.increment(sharedKillDelta)
            }
            db.collection("rooms").document(code).update(updates).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun broadcastSpawn(
        roomCode: String,
        seq: Long,
        type: EnemyType,
        count: Int,
        x: Float,
        y: Float
    ): Result<Unit> {
        val code = roomCode.trim().uppercase()
        val path = "rooms/$code"
        return try {
            val uid = requireUid()
            val spawnMap = mapOf(
                "seq" to seq,
                "typeId" to type.id,
                "count" to count.coerceIn(1, 10),
                "x" to x.coerceIn(60f, 3900f).toDouble(),
                "y" to y.coerceIn(100f, 1900f).toDouble(),
                "byUid" to uid
            )
            db.collection("rooms").document(code).update(
                mapOf(
                    "latestSpawn" to spawnMap,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRoomAiMode(roomCode: String, aiMode: WorldAiMode): Result<Unit> {
        val code = roomCode.trim().uppercase()
        val path = "rooms/$code"
        return try {
            requireUid()
            db.collection("rooms").document(code).update(
                mapOf(
                    "aiMode" to aiMode.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitTask()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun buildPlayerEntry(
        name: String,
        x: Float,
        y: Float,
        facingAngle: Float,
        toolId: String,
        hp: Int,
        sessionKills: Int
    ): Map<String, Any> = mapOf(
        "name" to name,
        "x" to x.coerceIn(0f, 3900f).toDouble(),
        "y" to y.coerceIn(0f, 1900f).toDouble(),
        "facingAngle" to facingAngle.toDouble(),
        "toolId" to toolId,
        "hp" to hp.coerceIn(0, 200),
        "sessionKills" to sessionKills.coerceIn(0, 10_000_000)
    )

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return "PLZ" + (1..4).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }
}
