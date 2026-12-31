package com.example.data.model

import androidx.annotation.Keep
import com.example.core.i18n.GameStrings
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class RoomVisibility { PUBLIC, PRIVATE }
enum class RoomStatus { WAITING, PLAYING, FINISHED }
enum class GamePhase { LOBBY, ROLE_REVEAL, NIGHT, DAY_DISCUSSION, VOTING, GAME_OVER }
enum class WinnerTeam { NONE, CITIZENS, MAFIA, MANIAC }

enum class MafiaRole {
    DON, MAFIA, COMMISSAR, DOCTOR, MANIAC, LOVER, CITIZEN;

    fun belongsToMafia(): Boolean = this == DON || this == MAFIA

    fun displayName(s: GameStrings): String = when (this) {
        DON -> s.roleDon
        MAFIA -> s.roleMafia
        COMMISSAR -> s.roleCommissar
        DOCTOR -> s.roleDoctor
        MANIAC -> s.roleManiac
        LOVER -> s.roleLover
        CITIZEN -> s.roleCitizen
    }

    fun description(s: GameStrings): String = when (this) {
        DON -> s.roleDescDon
        MAFIA -> s.roleDescMafia
        COMMISSAR -> s.roleDescCommissar
        DOCTOR -> s.roleDescDoctor
        MANIAC -> s.roleDescManiac
        LOVER -> s.roleDescLover
        CITIZEN -> s.roleDescCitizen
    }

    fun teamLabel(s: GameStrings): String = when (this) {
        DON, MAFIA -> s.teamMafia
        MANIAC -> s.teamNeutral
        else -> s.teamCitizens
    }

    fun nightPrompt(s: GameStrings): String = when (this) {
        DON -> s.rolePromptDon
        MAFIA -> s.rolePromptMafia
        COMMISSAR -> s.rolePromptCommissar
        DOCTOR -> s.rolePromptDoctor
        MANIAC -> s.rolePromptManiac
        LOVER -> s.rolePromptLover
        CITIZEN -> s.noNightAction
    }

    companion object {
        fun fromRaw(raw: String): MafiaRole =
            enumValues<MafiaRole>().firstOrNull { it.name == raw } ?: CITIZEN
    }
}

enum class ActionType {
    VOTE, MAFIA_KILL, DON_CHECK, COMMISSAR_CHECK, DOCTOR_HEAL, MANIAC_KILL, LOVER_BLOCK;

    companion object {
        fun fromRaw(raw: String): ActionType =
            enumValues<ActionType>().firstOrNull { it.name == raw } ?: VOTE
    }
}

enum class ChatChannel {
    GLOBAL, MAFIA, GHOST, SYSTEM;

    companion object {
        fun fromRaw(raw: String): ChatChannel =
            enumValues<ChatChannel>().firstOrNull { it.name == raw } ?: GLOBAL
    }
}

enum class SignalType {
    OFFER, ANSWER, ICE, BYE;

    companion object {
        fun fromRaw(raw: String): SignalType =
            enumValues<SignalType>().firstOrNull { it.name == raw } ?: ICE
    }
}

enum class CheckResultCode {
    MAFIA, INNOCENT, COMMISSAR, NOT_COMMISSAR;

    fun label(s: GameStrings): String = when (this) {
        MAFIA -> s.verdictMafia
        INNOCENT -> s.verdictInnocent
        COMMISSAR -> s.verdictCommissar
        NOT_COMMISSAR -> s.verdictNotCommissar
    }

    companion object {
        fun fromRaw(raw: String): CheckResultCode =
            enumValues<CheckResultCode>().firstOrNull { it.name == raw } ?: INNOCENT
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val avatarKey: String = "fedora_gold",
    val preferredLang: String = "az",
    val gamesPlayed: Long = 0L,
    val gamesWon: Long = 0L,
    val mafiaWins: Long = 0L,
    val citizenWins: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GameRoom(
    @DocumentId val id: String = "",
    val hostId: String = "",
    val title: String = "",
    val visibility: String = RoomVisibility.PUBLIC.name,
    val status: String = RoomStatus.WAITING.name,
    val phase: String = GamePhase.LOBBY.name,
    val roundNumber: Long = 0L,
    val phaseEndTimeMs: Long = 0L,
    val minPlayers: Long = 4L,
    val maxPlayers: Long = 10L,
    val playerIds: List<String> = emptyList(),
    val alivePlayerIds: List<String> = emptyList(),
    val includeManiac: Boolean = true,
    val includeLover: Boolean = false,
    val voiceEnabled: Boolean = true,
    val winnerTeam: String = WinnerTeam.NONE.name,
    val lastAnnouncement: String = "",
    val lastEliminatedId: String = "",
    val lastEliminatedName: String = "",
    val lastEliminatedRole: String = "",
    val discussionSeconds: Long = 90L,
    val nightSeconds: Long = 35L,
    val voteSeconds: Long = 30L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val phaseEnum: GamePhase
        get() = enumValues<GamePhase>().firstOrNull { it.name == phase } ?: GamePhase.LOBBY

    val statusEnum: RoomStatus
        get() = enumValues<RoomStatus>().firstOrNull { it.name == status } ?: RoomStatus.WAITING

    val visibilityEnum: RoomVisibility
        get() = enumValues<RoomVisibility>().firstOrNull { it.name == visibility } ?: RoomVisibility.PUBLIC

    val winnerEnum: WinnerTeam
        get() = enumValues<WinnerTeam>().firstOrNull { it.name == winnerTeam } ?: WinnerTeam.NONE
}

@Keep
@IgnoreExtraProperties
data class RoomPlayer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val roomId: String = "",
    val hostId: String = "",
    val displayName: String = "",
    val avatarKey: String = "fedora_gold",
    val seatNumber: Long = 1L,
    val alive: Boolean = true,
    val ready: Boolean = false,
    val muted: Boolean = false,
    val speaking: Boolean = false,
    val revealedRole: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PlayerRole(
    @DocumentId val id: String = "",
    val userId: String = "",
    val roomId: String = "",
    val hostId: String = "",
    val role: String = MafiaRole.CITIZEN.name,
    val visibleToUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val roleEnum: MafiaRole
        get() = MafiaRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class GameAction(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val hostId: String = "",
    val actorId: String = "",
    val targetId: String = "",
    val actionType: String = ActionType.VOTE.name,
    val roundNumber: Long = 1L,
    val visibleToUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val actionTypeEnum: ActionType
        get() = ActionType.fromRaw(actionType)
}

@Keep
@IgnoreExtraProperties
data class InvestigationResult(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val hostId: String = "",
    val recipientId: String = "",
    val targetId: String = "",
    val targetName: String = "",
    val resultCode: String = CheckResultCode.INNOCENT.name,
    val roundNumber: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val resultEnum: CheckResultCode
        get() = CheckResultCode.fromRaw(resultCode)
}

@Keep
@IgnoreExtraProperties
data class RoomMessage(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val hostId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val channel: String = ChatChannel.GLOBAL.name,
    val visibleToUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val channelEnum: ChatChannel
        get() = ChatChannel.fromRaw(channel)
}

@Keep
@IgnoreExtraProperties
data class VoiceSignal(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val fromUserId: String = "",
    val toUserId: String = "",
    val signalType: String = SignalType.ICE.name,
    val payload: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val signalTypeEnum: SignalType
        get() = SignalType.fromRaw(signalType)
}

val AVATAR_KEYS = listOf(
    "fedora_gold",
    "badge_blue",
    "lantern_emerald",
    "rose_crimson",
    "mask_violet",
    "shield_silver",
)
