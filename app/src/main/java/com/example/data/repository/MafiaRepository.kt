package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.data.model.ActionType
import com.example.data.model.AVATAR_KEYS
import com.example.data.model.ChatChannel
import com.example.data.model.GameAction
import com.example.data.model.GamePhase
import com.example.data.model.GameRoom
import com.example.data.model.InvestigationResult
import com.example.data.model.MafiaRole
import com.example.data.model.PlayerRole
import com.example.data.model.RoomMessage
import com.example.data.model.RoomPlayer
import com.example.data.model.RoomStatus
import com.example.data.model.RoomVisibility
import com.example.data.model.SignalType
import com.example.data.model.UserProfile
import com.example.data.model.VoiceSignal
import com.example.data.model.WinnerTeam
import com.example.game.MafiaEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class MafiaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun roomsRef() = db.collection("rooms")
    private fun roomRef(roomId: String) = roomsRef().document(roomId)

    // --- USER PROFILE ---

    fun observeProfile(userId: String): Flow<UserProfile?> =
        db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }

    suspend fun ensureProfile(displayNameFallback: String): Result<UserProfile> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }
            val safeName = displayNameFallback.trim().take(28).ifBlank { "Oyunçu" }
            val payload = mapOf(
                "userId" to uid,
                "displayName" to safeName,
                "avatarKey" to AVATAR_KEYS.first(),
                "preferredLang" to "az",
                "gamesPlayed" to 0L,
                "gamesWon" to 0L,
                "mafiaWins" to 0L,
                "citizenWins" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(UserProfile(id = uid, userId = uid, displayName = safeName))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        avatarKey: String,
        preferredLang: String,
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val safeName = displayName.trim().take(30)
            require(safeName.isNotEmpty()) { "Nickname cannot be empty" }
            val safeLang = if (preferredLang == "en") "en" else "az"
            val safeAvatar = if (avatarKey in AVATAR_KEYS) avatarKey else AVATAR_KEYS.first()
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "avatarKey" to safeAvatar,
                    "preferredLang" to safeLang,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordMatchResult(won: Boolean, wasMafiaTeam: Boolean): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val updates = mutableMapOf<String, Any>(
                "gamesPlayed" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (won) {
                updates["gamesWon"] = FieldValue.increment(1L)
                if (wasMafiaTeam) {
                    updates["mafiaWins"] = FieldValue.increment(1L)
                } else {
                    updates["citizenWins"] = FieldValue.increment(1L)
                }
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- MATCHMAKING & ROOMS ---

    fun observePublicWaitingRooms(): Flow<List<GameRoom>> =
        roomsRef()
            .whereEqualTo("status", RoomStatus.WAITING.name)
            .whereEqualTo("visibility", RoomVisibility.PUBLIC.name)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeMyRooms(userId: String): Flow<List<GameRoom>> =
        roomsRef()
            .whereArrayContains("playerIds", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }

    suspend fun createRoom(
        title: String,
        visibility: RoomVisibility,
        maxPlayers: Long,
        includeManiac: Boolean,
        includeLover: Boolean,
        voiceEnabled: Boolean,
        discussionSeconds: Long,
        nightSeconds: Long,
        voteSeconds: Long,
        hostProfile: UserProfile,
    ): Result<String> {
        var path = "rooms"
        return try {
            val uid = requireUserId()
            val roomId = MafiaEngine.generateRoomCode()
            path = "rooms/$roomId"
            val safeTitle = title.trim().take(40).ifBlank { "Noir Masa" }.let {
                if (it.length < 2) "$it." else it
            }
            val safeMax = maxPlayers.coerceIn(4L, 12L)
            val safeName = hostProfile.displayName.trim().take(30).ifBlank { "Aparıcı" }

            val roomPayload = mapOf(
                "hostId" to uid,
                "title" to safeTitle,
                "visibility" to visibility.name,
                "status" to RoomStatus.WAITING.name,
                "phase" to GamePhase.LOBBY.name,
                "roundNumber" to 0L,
                "phaseEndTimeMs" to 0L,
                "minPlayers" to 4L,
                "maxPlayers" to safeMax,
                "playerIds" to listOf(uid),
                "alivePlayerIds" to listOf(uid),
                "includeManiac" to includeManiac,
                "includeLover" to includeLover,
                "voiceEnabled" to voiceEnabled,
                "winnerTeam" to WinnerTeam.NONE.name,
                "lastAnnouncement" to "",
                "lastEliminatedId" to "",
                "lastEliminatedName" to "",
                "lastEliminatedRole" to "",
                "discussionSeconds" to discussionSeconds.coerceIn(30L, 180L),
                "nightSeconds" to nightSeconds.coerceIn(20L, 90L),
                "voteSeconds" to voteSeconds.coerceIn(20L, 90L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val playerPayload = mapOf(
                "userId" to uid,
                "roomId" to roomId,
                "hostId" to uid,
                "displayName" to safeName,
                "avatarKey" to hostProfile.avatarKey.ifBlank { AVATAR_KEYS.first() },
                "seatNumber" to 1L,
                "alive" to true,
                "ready" to true,
                "muted" to false,
                "speaking" to false,
                "revealedRole" to "",
                "memberUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val batch = db.batch()
            batch.set(roomRef(roomId), roomPayload)
            batch.set(roomRef(roomId).collection("players").document(uid), playerPayload)
            batch.commit().await()
            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinRoomByCode(rawCode: String, profile: UserProfile): Result<String> {
        val roomId = rawCode.trim().uppercase(Locale.ROOT).filter { it.isLetterOrDigit() }
        if (roomId.length < 3 || roomId.length > 16) {
            return Result.failure(IllegalArgumentException("Yanlış otaq kodu"))
        }
        val path = "rooms/$roomId"
        return try {
            val uid = requireUserId()
            val snap = roomRef(roomId).get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Otaq tapılmadı ($roomId)"))
            }
            val room = snap.toObject(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Otaq oxuna bilmədi"))

            if (uid in room.playerIds) {
                return Result.success(roomId)
            }
            if (room.statusEnum != RoomStatus.WAITING) {
                return Result.failure(IllegalStateException("Bu oyuna artıq başlanılıb"))
            }
            if (room.playerIds.size >= room.maxPlayers) {
                return Result.failure(IllegalStateException("Otaq doludur"))
            }

            val updatedMembers = (room.playerIds + uid).distinct()
            val updatedAlive = (room.alivePlayerIds + uid).distinct()
            val safeName = profile.displayName.trim().take(30).ifBlank { "Oyunçu" }

            val batch = db.batch()
            batch.update(
                roomRef(roomId),
                mapOf(
                    "playerIds" to updatedMembers,
                    "alivePlayerIds" to updatedAlive,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            val playerPayload = mapOf(
                "userId" to uid,
                "roomId" to roomId,
                "hostId" to room.hostId,
                "displayName" to safeName,
                "avatarKey" to profile.avatarKey.ifBlank { AVATAR_KEYS.first() },
                "seatNumber" to updatedMembers.size.toLong().coerceIn(1L, 12L),
                "alive" to true,
                "ready" to false,
                "muted" to false,
                "speaking" to false,
                "revealedRole" to "",
                "memberUids" to updatedMembers,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            batch.set(roomRef(roomId).collection("players").document(uid), playerPayload)

            // Sync memberUids onto existing player docs so real-time listener sees everyone immediately
            for (existingUid in room.playerIds) {
                if (existingUid != uid) {
                    batch.update(
                        roomRef(roomId).collection("players").document(existingUid),
                        mapOf(
                            "memberUids" to updatedMembers,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun quickMatch(profile: UserProfile): Result<String> {
        return try {
            val uid = requireUserId()
            val openSnap = roomsRef()
                .whereEqualTo("status", RoomStatus.WAITING.name)
                .whereEqualTo("visibility", RoomVisibility.PUBLIC.name)
                .get()
                .await()
            val rooms = openSnap.toObjects(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val best = rooms.firstOrNull { room ->
                uid in room.playerIds || room.playerIds.size < room.maxPlayers
            }
            if (best != null) {
                joinRoomByCode(best.id, profile)
            } else {
                createRoom(
                    title = "${profile.displayName.take(18)} Salon",
                    visibility = RoomVisibility.PUBLIC,
                    maxPlayers = 10L,
                    includeManiac = true,
                    includeLover = true,
                    voiceEnabled = true,
                    discussionSeconds = 90L,
                    nightSeconds = 35L,
                    voteSeconds = 30L,
                    hostProfile = profile,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "rooms")
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(roomId: String, room: GameRoom): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            val uid = requireUserId()
            if (room.hostId == uid && room.statusEnum == RoomStatus.WAITING && room.playerIds.size <= 1) {
                roomRef(roomId).delete().await()
                return Result.success(Unit)
            }
            val remaining = room.playerIds.filterNot { it == uid }
            val remainingAlive = room.alivePlayerIds.filterNot { it == uid }
            val batch = db.batch()
            if (room.statusEnum != RoomStatus.FINISHED) {
                batch.update(
                    roomRef(roomId),
                    mapOf(
                        "playerIds" to remaining,
                        "alivePlayerIds" to remainingAlive,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.delete(roomRef(roomId).collection("players").document(uid))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- IN-ROOM OBSERVERS ---

    fun observeRoom(roomId: String): Flow<GameRoom?> =
        roomRef(roomId).snapshots().map { snapshot ->
            if (snapshot.exists()) {
                snapshot.toObject(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
        }

    fun observePlayers(roomId: String, userId: String): Flow<List<RoomPlayer>> =
        roomRef(roomId).collection("players")
            .whereArrayContains("memberUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RoomPlayer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.seatNumber }
            }

    fun observeVisibleRoles(roomId: String, userId: String): Flow<List<PlayerRole>> =
        roomRef(roomId).collection("roles")
            .whereArrayContains("visibleToUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PlayerRole::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeVisibleActions(roomId: String, userId: String): Flow<List<GameAction>> =
        roomRef(roomId).collection("actions")
            .whereArrayContains("visibleToUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(GameAction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeMyChecks(roomId: String, userId: String): Flow<List<InvestigationResult>> =
        roomRef(roomId).collection("checks")
            .whereEqualTo("recipientId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(InvestigationResult::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.roundNumber }
            }

    fun observeMessages(roomId: String, userId: String): Flow<List<RoomMessage>> =
        roomRef(roomId).collection("messages")
            .whereArrayContains("visibleToUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RoomMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeIncomingSignals(roomId: String, userId: String): Flow<List<VoiceSignal>> =
        roomRef(roomId).collection("signals")
            .whereEqualTo("toUserId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(VoiceSignal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    // --- PLAYER ACTIONS ---

    suspend fun toggleReady(roomId: String, ready: Boolean): Result<Unit> =
        updateOwnPlayer(roomId, mapOf("ready" to ready, "updatedAt" to FieldValue.serverTimestamp()))

    suspend fun updateVoiceState(roomId: String, muted: Boolean, speaking: Boolean): Result<Unit> =
        updateOwnPlayer(roomId, mapOf("muted" to muted, "speaking" to speaking, "updatedAt" to FieldValue.serverTimestamp()))

    private suspend fun updateOwnPlayer(roomId: String, updates: Map<String, Any>): Result<Unit> {
        var path = "rooms/$roomId/players"
        return try {
            val uid = requireUserId()
            path = "rooms/$roomId/players/$uid"
            roomRef(roomId).collection("players").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRoomSettings(
        roomId: String,
        includeManiac: Boolean,
        includeLover: Boolean,
        voiceEnabled: Boolean,
        discussionSeconds: Long,
        nightSeconds: Long,
        voteSeconds: Long,
    ): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            requireUserId()
            roomRef(roomId).update(
                mapOf(
                    "includeManiac" to includeManiac,
                    "includeLover" to includeLover,
                    "voiceEnabled" to voiceEnabled,
                    "discussionSeconds" to discussionSeconds.coerceIn(30L, 180L),
                    "nightSeconds" to nightSeconds.coerceIn(20L, 90L),
                    "voteSeconds" to voteSeconds.coerceIn(20L, 90L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- HOST GAME ENGINE TRANSITIONS ---

    suspend fun startGame(room: GameRoom, players: List<RoomPlayer>): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val hostId = requireUserId()
            check(room.hostId == hostId) { "Only the host can start the game" }
            val activePlayers = players.sortedBy { it.seatNumber }
            require(activePlayers.size >= 4) { "At least 4 players required" }

            val allUids = activePlayers.map { it.userId }
            val roleAssignments = MafiaEngine.dealRoles(
                playerIds = allUids,
                includeManiac = room.includeManiac,
                includeLover = room.includeLover,
            )
            val mafiaUids = roleAssignments.filterValues { it.belongsToMafia() }.keys.toList()

            val batch = db.batch()
            // Deal secret roles
            for (uid in allUids) {
                val role = roleAssignments[uid] ?: MafiaRole.CITIZEN
                val visible = buildSet {
                    add(uid)
                    add(hostId)
                    if (role.belongsToMafia()) {
                        addAll(mafiaUids)
                    }
                }.toList()
                val rolePayload = mapOf(
                    "userId" to uid,
                    "roomId" to room.id,
                    "hostId" to hostId,
                    "role" to role.name,
                    "visibleToUids" to visible,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                batch.set(roomRef(room.id).collection("roles").document(uid), rolePayload)
                batch.update(
                    roomRef(room.id).collection("players").document(uid),
                    mapOf(
                        "alive" to true,
                        "revealedRole" to "",
                        "memberUids" to allUids,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            val phaseEndMs = System.currentTimeMillis() + 10_000L
            batch.update(
                roomRef(room.id),
                mapOf(
                    "status" to RoomStatus.PLAYING.name,
                    "phase" to GamePhase.ROLE_REVEAL.name,
                    "roundNumber" to 1L,
                    "phaseEndTimeMs" to phaseEndMs,
                    "alivePlayerIds" to allUids,
                    "winnerTeam" to WinnerTeam.NONE.name,
                    "lastAnnouncement" to "Rollar paylandı. Gizli rolunuza baxın!",
                    "lastEliminatedId" to "",
                    "lastEliminatedName" to "",
                    "lastEliminatedRole" to "",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            sendSystemMessage(room, allUids, "Oyun başladı! Hər kəs gizli rolunu öyrənir.")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun advanceToPhase(
        room: GameRoom,
        phase: GamePhase,
        durationSeconds: Long,
        roundNumber: Long = room.roundNumber,
        announcement: String = room.lastAnnouncement,
    ): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            check(room.hostId == uid)
            roomRef(room.id).update(
                mapOf(
                    "phase" to phase.name,
                    "roundNumber" to roundNumber,
                    "phaseEndTimeMs" to (System.currentTimeMillis() + durationSeconds * 1000L),
                    "lastAnnouncement" to announcement.take(300),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveNightAndAdvance(
        room: GameRoom,
        players: List<RoomPlayer>,
        roles: Map<String, MafiaRole>,
        actions: List<GameAction>,
        lang: String,
    ): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val hostId = requireUserId()
            check(room.hostId == hostId)
            val roundActions = actions.filter { it.roundNumber == room.roundNumber }
            val result = MafiaEngine.resolveNight(players, roles, roundActions)
            val announcement = if (lang == "en") result.announcementEn else result.announcementAz

            val newAlive = if (result.eliminatedId != null) {
                room.alivePlayerIds.filterNot { it == result.eliminatedId }
            } else {
                room.alivePlayerIds
            }
            val winner = MafiaEngine.checkWinner(newAlive.toSet(), roles)

            val batch = db.batch()
            // Deliver private verdicts to Commissar / Don
            for (verdict in result.investigationVerdicts) {
                val checkRef = roomRef(room.id).collection("checks").document()
                batch.set(
                    checkRef,
                    mapOf(
                        "roomId" to room.id,
                        "hostId" to hostId,
                        "recipientId" to verdict.recipientId,
                        "targetId" to verdict.targetId,
                        "targetName" to verdict.targetName.take(40),
                        "resultCode" to verdict.resultCode.name,
                        "roundNumber" to room.roundNumber,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            if (result.eliminatedId != null) {
                batch.update(
                    roomRef(room.id).collection("players").document(result.eliminatedId),
                    mapOf(
                        "alive" to false,
                        "revealedRole" to (result.eliminatedRole?.name ?: ""),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            if (winner != WinnerTeam.NONE) {
                revealAllAndFinish(batch, room, players, roles, winner, announcement)
            } else {
                batch.update(
                    roomRef(room.id),
                    mapOf(
                        "phase" to GamePhase.DAY_DISCUSSION.name,
                        "phaseEndTimeMs" to (System.currentTimeMillis() + room.discussionSeconds * 1000L),
                        "alivePlayerIds" to newAlive,
                        "lastAnnouncement" to announcement.take(300),
                        "lastEliminatedId" to (result.eliminatedId ?: ""),
                        "lastEliminatedName" to (result.eliminatedName ?: "").take(40),
                        "lastEliminatedRole" to (result.eliminatedRole?.name ?: ""),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.commit().await()
            sendSystemMessage(room, players.map { it.userId }, announcement)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveVoteAndAdvance(
        room: GameRoom,
        players: List<RoomPlayer>,
        roles: Map<String, MafiaRole>,
        actions: List<GameAction>,
        lang: String,
    ): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val hostId = requireUserId()
            check(room.hostId == hostId)
            val roundActions = actions.filter { it.roundNumber == room.roundNumber }
            val result = MafiaEngine.resolveVoting(players, roles, roundActions)
            val announcement = if (lang == "en") result.announcementEn else result.announcementAz

            val newAlive = if (result.eliminatedId != null) {
                room.alivePlayerIds.filterNot { it == result.eliminatedId }
            } else {
                room.alivePlayerIds
            }
            val winner = MafiaEngine.checkWinner(newAlive.toSet(), roles)

            val batch = db.batch()
            if (result.eliminatedId != null) {
                batch.update(
                    roomRef(room.id).collection("players").document(result.eliminatedId),
                    mapOf(
                        "alive" to false,
                        "revealedRole" to (result.eliminatedRole?.name ?: ""),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            if (winner != WinnerTeam.NONE) {
                revealAllAndFinish(batch, room, players, roles, winner, announcement)
            } else {
                batch.update(
                    roomRef(room.id),
                    mapOf(
                        "phase" to GamePhase.NIGHT.name,
                        "roundNumber" to (room.roundNumber + 1L),
                        "phaseEndTimeMs" to (System.currentTimeMillis() + room.nightSeconds * 1000L),
                        "alivePlayerIds" to newAlive,
                        "lastAnnouncement" to announcement.take(300),
                        "lastEliminatedId" to (result.eliminatedId ?: ""),
                        "lastEliminatedName" to (result.eliminatedName ?: "").take(40),
                        "lastEliminatedRole" to (result.eliminatedRole?.name ?: ""),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.commit().await()
            sendSystemMessage(room, players.map { it.userId }, announcement)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun revealAllAndFinish(
        batch: com.google.firebase.firestore.WriteBatch,
        room: GameRoom,
        players: List<RoomPlayer>,
        roles: Map<String, MafiaRole>,
        winner: WinnerTeam,
        announcement: String,
    ) {
        for (p in players) {
            val revealed = roles[p.userId]?.name ?: MafiaRole.CITIZEN.name
            batch.update(
                roomRef(room.id).collection("players").document(p.userId),
                mapOf(
                    "revealedRole" to revealed,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }
        batch.update(
            roomRef(room.id),
            mapOf(
                "status" to RoomStatus.FINISHED.name,
                "phase" to GamePhase.GAME_OVER.name,
                "winnerTeam" to winner.name,
                "phaseEndTimeMs" to 0L,
                "lastAnnouncement" to announcement.take(300),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
    }

    // --- SUBMIT NIGHT ACTIONS & VOTES ---

    suspend fun submitAction(
        room: GameRoom,
        actionType: ActionType,
        targetId: String,
        visibleToUids: List<String>,
    ): Result<Unit> {
        var path = "rooms/${room.id}/actions"
        return try {
            val uid = requireUserId()
            val actionId = "r${room.roundNumber}_${actionType.name}_$uid"
            val docRef = roomRef(room.id).collection("actions").document(actionId)
            path = docRef.path
            val visible = (visibleToUids + uid + room.hostId).distinct().take(12)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "targetId" to targetId,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "roomId" to room.id,
                        "hostId" to room.hostId,
                        "actorId" to uid,
                        "targetId" to targetId,
                        "actionType" to actionType.name,
                        "roundNumber" to room.roundNumber.coerceAtLeast(1L),
                        "visibleToUids" to visible,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- CHAT ---

    suspend fun sendMessage(
        room: GameRoom,
        senderName: String,
        text: String,
        channel: ChatChannel,
        visibleToUids: List<String>,
    ): Result<Unit> {
        val path = "rooms/${room.id}/messages"
        return try {
            val uid = requireUserId()
            val safeText = text.trim().take(300)
            require(safeText.isNotEmpty()) { "Message cannot be empty" }
            val visible = (visibleToUids + uid).distinct().take(12)
            roomRef(room.id).collection("messages").add(
                mapOf(
                    "roomId" to room.id,
                    "hostId" to room.hostId,
                    "senderId" to uid,
                    "senderName" to senderName.trim().take(40).ifBlank { "Oyunçu" },
                    "text" to safeText,
                    "channel" to channel.name,
                    "visibleToUids" to visible,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun sendSystemMessage(room: GameRoom, allUids: List<String>, text: String) {
        try {
            val uid = auth.currentUser?.uid ?: return
            if (room.hostId != uid) return
            roomRef(room.id).collection("messages").add(
                mapOf(
                    "roomId" to room.id,
                    "hostId" to room.hostId,
                    "senderId" to uid,
                    "senderName" to "Salondan Xəbər",
                    "text" to text.trim().take(300),
                    "channel" to ChatChannel.SYSTEM.name,
                    "visibleToUids" to (allUids + uid).distinct().take(12),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "rooms/${room.id}/messages")
        }
    }

    // --- WEBRTC SIGNALING ---

    suspend fun sendSignal(
        roomId: String,
        toUserId: String,
        signalType: SignalType,
        payload: String,
    ): Result<Unit> {
        val path = "rooms/$roomId/signals"
        return try {
            val uid = requireUserId()
            if (uid == toUserId) return Result.success(Unit)
            roomRef(roomId).collection("signals").add(
                mapOf(
                    "roomId" to roomId,
                    "fromUserId" to uid,
                    "toUserId" to toUserId,
                    "signalType" to signalType.name,
                    "payload" to payload.take(16000),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSignal(roomId: String, signalId: String): Result<Unit> {
        val path = "rooms/$roomId/signals/$signalId"
        return try {
            requireUserId()
            roomRef(roomId).collection("signals").document(signalId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
