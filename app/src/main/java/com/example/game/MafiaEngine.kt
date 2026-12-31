package com.example.game

import com.example.data.model.ActionType
import com.example.data.model.CheckResultCode
import com.example.data.model.GameAction
import com.example.data.model.MafiaRole
import com.example.data.model.RoomPlayer
import com.example.data.model.WinnerTeam
import kotlin.random.Random

data class NightResolution(
    val eliminatedId: String?,
    val eliminatedName: String?,
    val eliminatedRole: MafiaRole?,
    val savedByDoctor: Boolean,
    val blockedUserId: String?,
    val investigationVerdicts: List<PendingVerdict>,
    val announcementAz: String,
    val announcementEn: String,
)

data class PendingVerdict(
    val recipientId: String,
    val targetId: String,
    val targetName: String,
    val resultCode: CheckResultCode,
)

data class VoteResolution(
    val eliminatedId: String?,
    val eliminatedName: String?,
    val eliminatedRole: MafiaRole?,
    val isTie: Boolean,
    val voteCounts: Map<String, Int>,
    val announcementAz: String,
    val announcementEn: String,
)

object MafiaEngine {

    /**
     * Generates a balanced set of secret roles for 4 to 12 players.
     * Always includes a Don, Commissar, and Doctor.
     */
    fun dealRoles(
        playerIds: List<String>,
        includeManiac: Boolean,
        includeLover: Boolean,
        random: Random = Random.Default,
    ): Map<String, MafiaRole> {
        val count = playerIds.size
        val pool = mutableListOf<MafiaRole>()

        if (count >= 4) {
            pool.add(MafiaRole.DON)
            pool.add(MafiaRole.COMMISSAR)
            pool.add(MafiaRole.DOCTOR)
        }

        // Additional Mafia scaling
        val extraMafia = when {
            count >= 10 -> 2
            count >= 6 -> 1
            else -> 0
        }
        repeat(extraMafia) { pool.add(MafiaRole.MAFIA) }

        if (includeManiac && count >= 6 && pool.size < count) {
            pool.add(MafiaRole.MANIAC)
        }
        if (includeLover && count >= 5 && pool.size < count) {
            pool.add(MafiaRole.LOVER)
        }

        while (pool.size < count) {
            pool.add(MafiaRole.CITIZEN)
        }

        val shuffled = pool.take(count).shuffled(random)
        return playerIds.zip(shuffled).toMap()
    }

    /**
     * Resolves all night actions according to authentic classic Mafia rules:
     * - Protector (Lover) blocks target's night ability.
     * - Don breaks Mafia kill ties and inspects for Commissar.
     * - Commissar learns MAFIA / INNOCENT (Don cleverly disguises as INNOCENT!).
     * - Doctor heals one target from Mafia or Maniac assassination.
     */
    fun resolveNight(
        players: List<RoomPlayer>,
        roles: Map<String, MafiaRole>,
        actions: List<GameAction>,
    ): NightResolution {
        val playerById = players.associateBy { it.userId }
        val aliveIds = players.filter { it.alive }.map { it.userId }.toSet()

        val activeActions = actions.filter { it.actorId in aliveIds && it.targetId in aliveIds }

        // 1. Protector block
        val loverBlock = activeActions.firstOrNull {
            it.actionTypeEnum == ActionType.LOVER_BLOCK && roles[it.actorId] == MafiaRole.LOVER
        }
        val blockedUid = loverBlock?.targetId

        fun isBlocked(uid: String): Boolean = blockedUid != null && uid == blockedUid

        // 2. Doctor heal
        val doctorAction = activeActions.firstOrNull {
            it.actionTypeEnum == ActionType.DOCTOR_HEAL &&
                roles[it.actorId] == MafiaRole.DOCTOR &&
                !isBlocked(it.actorId)
        }
        val healedUid = doctorAction?.targetId

        // 3. Mafia kill (Don decision takes priority, otherwise majority vote)
        val mafiaVotes = activeActions.filter {
            it.actionTypeEnum == ActionType.MAFIA_KILL &&
                roles[it.actorId]?.belongsToMafia() == true &&
                !isBlocked(it.actorId)
        }
        val donVote = mafiaVotes.firstOrNull { roles[it.actorId] == MafiaRole.DON }?.targetId
        val mafiaTarget = donVote ?: mafiaVotes
            .groupingBy { it.targetId }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

        // 4. Maniac independent kill
        val maniacTarget = activeActions.firstOrNull {
            it.actionTypeEnum == ActionType.MANIAC_KILL &&
                roles[it.actorId] == MafiaRole.MANIAC &&
                !isBlocked(it.actorId)
        }?.targetId

        // Choose kill victim (if healed, survives!)
        val victims = listOfNotNull(mafiaTarget, maniacTarget).distinct()
        var savedByDoctor = false
        val killedUid = victims.firstOrNull { target ->
            if (target == healedUid || target == blockedUid) {
                if (target == healedUid) savedByDoctor = true
                false
            } else {
                true
            }
        }

        // 5. Investigation verdicts
        val verdicts = mutableListOf<PendingVerdict>()
        val commissarAction = activeActions.firstOrNull {
            it.actionTypeEnum == ActionType.COMMISSAR_CHECK &&
                roles[it.actorId] == MafiaRole.COMMISSAR &&
                !isBlocked(it.actorId)
        }
        if (commissarAction != null) {
            val targetRole = roles[commissarAction.targetId] ?: MafiaRole.CITIZEN
            val targetName = playerById[commissarAction.targetId]?.displayName ?: "?"
            // Classic rule: DON appears INNOCENT to Commissar!
            val code = if (targetRole == MafiaRole.MAFIA) CheckResultCode.MAFIA else CheckResultCode.INNOCENT
            verdicts.add(PendingVerdict(commissarAction.actorId, commissarAction.targetId, targetName, code))
        }

        val donCheck = activeActions.firstOrNull {
            it.actionTypeEnum == ActionType.DON_CHECK &&
                roles[it.actorId] == MafiaRole.DON &&
                !isBlocked(it.actorId)
        }
        if (donCheck != null) {
            val targetRole = roles[donCheck.targetId] ?: MafiaRole.CITIZEN
            val targetName = playerById[donCheck.targetId]?.displayName ?: "?"
            val code = if (targetRole == MafiaRole.COMMISSAR) CheckResultCode.COMMISSAR else CheckResultCode.NOT_COMMISSAR
            verdicts.add(PendingVerdict(donCheck.actorId, donCheck.targetId, targetName, code))
        }

        val killedPlayer = killedUid?.let { playerById[it] }
        val killedRole = killedUid?.let { roles[it] }

        val (az, en) = when {
            killedPlayer != null -> {
                "Gecə ${killedPlayer.displayName} aradan qaldırıldı." to
                    "${killedPlayer.displayName} was eliminated during the night."
            }
            savedByDoctor -> {
                "Sakit səhər! Həkim gecə bir həyatı xilas etdi." to
                    "A peaceful dawn! The Doctor saved a life tonight."
            }
            else -> {
                "Səhər açıldı. Gecə heç kim zərər görmədi." to
                    "Dawn breaks. Nobody was eliminated tonight."
            }
        }

        return NightResolution(
            eliminatedId = killedUid,
            eliminatedName = killedPlayer?.displayName,
            eliminatedRole = killedRole,
            savedByDoctor = savedByDoctor,
            blockedUserId = blockedUid,
            investigationVerdicts = verdicts,
            announcementAz = az,
            announcementEn = en,
        )
    }

    /**
     * Tallies daytime voting actions. Strict majority plurality eliminates; ties keep everyone alive.
     */
    fun resolveVoting(
        players: List<RoomPlayer>,
        roles: Map<String, MafiaRole>,
        actions: List<GameAction>,
    ): VoteResolution {
        val playerById = players.associateBy { it.userId }
        val aliveIds = players.filter { it.alive }.map { it.userId }.toSet()

        val counts = actions
            .filter { it.actionTypeEnum == ActionType.VOTE && it.actorId in aliveIds && it.targetId in aliveIds }
            .groupingBy { it.targetId }
            .eachCount()

        if (counts.isEmpty()) {
            return VoteResolution(
                eliminatedId = null,
                eliminatedName = null,
                eliminatedRole = null,
                isTie = false,
                voteCounts = emptyMap(),
                announcementAz = "Səs verilmədi. Heç kim oyundan çıxarılmadı.",
                announcementEn = "No votes were cast. Nobody was eliminated.",
            )
        }

        val maxVotes = counts.values.maxOrNull() ?: 0
        val leaders = counts.filterValues { it == maxVotes }.keys.toList()
        if (leaders.size > 1) {
            return VoteResolution(
                eliminatedId = null,
                eliminatedName = null,
                eliminatedRole = null,
                isTie = true,
                voteCounts = counts,
                announcementAz = "Səslər bərabər oldu! Şəhər bu tur heç kimi çıxarmadı.",
                announcementEn = "The vote is tied! Nobody was eliminated this round.",
            )
        }

        val eliminatedId = leaders.first()
        val eliminatedName = playerById[eliminatedId]?.displayName ?: "?"
        val eliminatedRole = roles[eliminatedId] ?: MafiaRole.CITIZEN
        return VoteResolution(
            eliminatedId = eliminatedId,
            eliminatedName = eliminatedName,
            eliminatedRole = eliminatedRole,
            isTie = false,
            voteCounts = counts,
            announcementAz = "Şəhərin qərarı ilə $eliminatedName oyundan çıxarıldı.",
            announcementEn = "By town vote, $eliminatedName was eliminated.",
        )
    }

    /**
     * Checks whether any faction has achieved victory.
     */
    fun checkWinner(aliveIds: Set<String>, roles: Map<String, MafiaRole>): WinnerTeam {
        val aliveRoles = aliveIds.map { roles[it] ?: MafiaRole.CITIZEN }
        val mafiaAlive = aliveRoles.count { it.belongsToMafia() }
        val maniacAlive = aliveRoles.count { it == MafiaRole.MANIAC }
        val othersAlive = aliveRoles.size - mafiaAlive - maniacAlive

        return when {
            maniacAlive > 0 && mafiaAlive == 0 && othersAlive <= 1 -> WinnerTeam.MANIAC
            mafiaAlive == 0 && maniacAlive == 0 -> WinnerTeam.CITIZENS
            mafiaAlive > 0 && mafiaAlive >= (othersAlive + maniacAlive) -> WinnerTeam.MAFIA
            else -> WinnerTeam.NONE
        }
    }

    fun generateRoomCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { alphabet.random() }.joinToString("")
    }
}
