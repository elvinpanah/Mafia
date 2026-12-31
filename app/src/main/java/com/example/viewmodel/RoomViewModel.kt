package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.firebase.unwrapFirestoreError
import com.example.data.model.ActionType
import com.example.data.model.ChatChannel
import com.example.data.model.GameAction
import com.example.data.model.GamePhase
import com.example.data.model.GameRoom
import com.example.data.model.InvestigationResult
import com.example.data.model.MafiaRole
import com.example.data.model.PlayerRole
import com.example.data.model.RoomMessage
import com.example.data.model.RoomPlayer
import com.example.data.model.WinnerTeam
import com.example.data.repository.MafiaRepository
import com.example.voice.VoiceStatus
import com.example.voice.WebRtcVoiceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RoomViewModel(
    appContext: Context,
    private val repository: MafiaRepository,
    val roomId: String,
    val currentUserId: String,
) : ViewModel() {

    private val voiceManager = WebRtcVoiceManager(
        context = appContext,
        roomId = roomId,
        selfUserId = currentUserId,
        repository = repository,
        scope = viewModelScope,
    )

    val voiceStatus: StateFlow<VoiceStatus> = voiceManager.status

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private var statsRecorded = false

    val roomState: StateFlow<UiState<GameRoom?>> = repository.observeRoom(roomId)
        .map<GameRoom?, UiState<GameRoom?>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing room", root)
            emit(UiState.Error(root.message ?: "Otaq yüklənmədi"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val playersState: StateFlow<List<RoomPlayer>> = repository.observePlayers(roomId, currentUserId)
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing players", root)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val visibleRolesState: StateFlow<List<PlayerRole>> = repository.observeVisibleRoles(roomId, currentUserId)
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing roles", root)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val visibleActionsState: StateFlow<List<GameAction>> = repository.observeVisibleActions(roomId, currentUserId)
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing actions", root)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val checksState: StateFlow<List<InvestigationResult>> = repository.observeMyChecks(roomId, currentUserId)
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing checks", root)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val messagesState: StateFlow<List<RoomMessage>> = repository.observeMessages(roomId, currentUserId)
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing messages", root)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        // Observe incoming WebRTC SDP / ICE signals
        viewModelScope.launch {
            repository.observeIncomingSignals(roomId, currentUserId)
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing voice signals", root)
                }
                .collect { signals ->
                    signals.forEach { voiceManager.handleIncomingSignal(it) }
                }
        }

        // Automatically gate WebRTC voice peers by phase & alive/Mafia role
        viewModelScope.launch {
            combine(roomState, playersState, visibleRolesState) { rState, players, roles ->
                Triple((rState as? UiState.Success)?.data, players, roles)
            }.collect { (room, players, roles) ->
                if (room == null) return@collect
                val myRole = roles.firstOrNull { it.userId == currentUserId }?.roleEnum
                val selfAlive = currentUserId in room.alivePlayerIds
                val mafiaIds = roles.filter { it.roleEnum.belongsToMafia() }.map { it.userId }.toSet()
                val allPeerIds = players.map { it.userId }

                val (hearable, canSpeak) = when (room.phaseEnum) {
                    GamePhase.NIGHT -> {
                        if (myRole?.belongsToMafia() == true && selfAlive) {
                            mafiaIds to true
                        } else {
                            emptySet<String>() to false
                        }
                    }
                    GamePhase.DAY_DISCUSSION, GamePhase.VOTING, GamePhase.ROLE_REVEAL -> {
                        val alivePeers = room.alivePlayerIds.toSet()
                        alivePeers to selfAlive
                    }
                    GamePhase.LOBBY, GamePhase.GAME_OVER -> {
                        allPeerIds.toSet() to true
                    }
                }

                voiceManager.syncPeers(allPeerIds, hearable, canSpeak)

                // Record match outcome stats once when game ends
                if (room.phaseEnum == GamePhase.GAME_OVER && room.winnerEnum != WinnerTeam.NONE && !statsRecorded && myRole != null) {
                    statsRecorded = true
                    val won = when (room.winnerEnum) {
                        WinnerTeam.CITIZENS -> !myRole.belongsToMafia() && myRole != MafiaRole.MANIAC
                        WinnerTeam.MAFIA -> myRole.belongsToMafia()
                        WinnerTeam.MANIAC -> myRole == MafiaRole.MANIAC
                        WinnerTeam.NONE -> false
                    }
                    try {
                        repository.recordMatchResult(won, myRole.belongsToMafia())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    fun startVoiceIfPermitted() {
        voiceManager.start()
    }

    fun toggleMute() {
        val nextMuted = !voiceManager.status.value.micMuted
        voiceManager.setMuted(nextMuted)
        viewModelScope.launch {
            repository.updateVoiceState(roomId, muted = nextMuted, speaking = false)
        }
    }

    fun setPushToTalkActive(active: Boolean) {
        voiceManager.setMuted(!active)
        viewModelScope.launch {
            repository.updateVoiceState(roomId, muted = !active, speaking = active)
        }
    }

    fun toggleSpeaker() {
        voiceManager.setSpeakerEnabled(!voiceManager.status.value.speakerEnabled)
    }

    fun clearToast() {
        _toast.value = null
    }

    fun toggleReady(currentlyReady: Boolean) {
        viewModelScope.launch {
            repository.toggleReady(roomId, !currentlyReady)
                .onFailure { _toast.value = it.localizedMessage }
        }
    }

    fun updateSettings(
        includeManiac: Boolean,
        includeLover: Boolean,
        voiceEnabled: Boolean,
        discussionSeconds: Long,
        nightSeconds: Long,
        voteSeconds: Long,
    ) {
        viewModelScope.launch {
            repository.updateRoomSettings(
                roomId = roomId,
                includeManiac = includeManiac,
                includeLover = includeLover,
                voiceEnabled = voiceEnabled,
                discussionSeconds = discussionSeconds,
                nightSeconds = nightSeconds,
                voteSeconds = voteSeconds,
            ).onFailure { _toast.value = it.localizedMessage }
        }
    }

    fun startGame() {
        val room = (roomState.value as? UiState.Success)?.data ?: return
        val players = playersState.value
        viewModelScope.launch {
            _busy.value = true
            repository.startGame(room, players)
                .onFailure { _toast.value = it.localizedMessage ?: "Oyun başlamadı" }
            _busy.value = false
        }
    }

    fun advancePhase(lang: String) {
        val room = (roomState.value as? UiState.Success)?.data ?: return
        val players = playersState.value
        val rolesMap = visibleRolesState.value.associate { it.userId to it.roleEnum }
        val actions = visibleActionsState.value
        viewModelScope.launch {
            _busy.value = true
            val result = when (room.phaseEnum) {
                GamePhase.ROLE_REVEAL -> repository.advanceToPhase(
                    room = room,
                    phase = GamePhase.NIGHT,
                    durationSeconds = room.nightSeconds,
                    announcement = if (lang == "en") "Night falls on the city." else "Şəhərə gecə çökdü. Hamı yatır...",
                )
                GamePhase.NIGHT -> repository.resolveNightAndAdvance(room, players, rolesMap, actions, lang)
                GamePhase.DAY_DISCUSSION -> repository.advanceToPhase(
                    room = room,
                    phase = GamePhase.VOTING,
                    durationSeconds = room.voteSeconds,
                    announcement = if (lang == "en") "Voting has started! Choose carefully." else "Səsvermə başladı! Şübhələndiyiniz oyunçunu seçin.",
                )
                GamePhase.VOTING -> repository.resolveVoteAndAdvance(room, players, rolesMap, actions, lang)
                else -> Result.success(Unit)
            }
            _busy.value = false
            result.onFailure { _toast.value = it.localizedMessage }
        }
    }

    fun submitAction(actionType: ActionType, targetId: String) {
        val room = (roomState.value as? UiState.Success)?.data ?: return
        val roles = visibleRolesState.value
        val visible = when (actionType) {
            ActionType.VOTE -> room.playerIds
            ActionType.MAFIA_KILL -> roles.filter { it.roleEnum.belongsToMafia() }.map { it.userId }
            else -> listOf(currentUserId, room.hostId)
        }
        viewModelScope.launch {
            repository.submitAction(room, actionType, targetId, visible)
                .onFailure { _toast.value = it.localizedMessage }
        }
    }

    fun sendChatMessage(senderName: String, text: String, channel: ChatChannel) {
        val room = (roomState.value as? UiState.Success)?.data ?: return
        val roles = visibleRolesState.value
        val players = playersState.value
        val visible = when (channel) {
            ChatChannel.GLOBAL, ChatChannel.SYSTEM -> room.playerIds
            ChatChannel.MAFIA -> roles.filter { it.roleEnum.belongsToMafia() }.map { it.userId } + room.hostId
            ChatChannel.GHOST -> players.filter { !it.alive }.map { it.userId } + room.hostId
        }
        viewModelScope.launch {
            repository.sendMessage(room, senderName, text, channel, visible)
                .onFailure { _toast.value = it.localizedMessage }
        }
    }

    fun leaveRoom(onLeft: () -> Unit) {
        val room = (roomState.value as? UiState.Success)?.data
        viewModelScope.launch {
            voiceManager.release()
            if (room != null) {
                repository.leaveRoom(roomId, room)
            }
            onLeft()
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
    }

    private companion object {
        const val TAG = "RoomViewModel"
    }
}
