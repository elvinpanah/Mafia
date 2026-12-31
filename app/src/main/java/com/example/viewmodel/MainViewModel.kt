package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.firebase.unwrapFirestoreError
import com.example.data.model.GameRoom
import com.example.data.model.RoomVisibility
import com.example.data.model.UserProfile
import com.example.data.repository.MafiaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class MainViewModel(
    private val repository: MafiaRepository,
    val currentUserId: String,
    initialDisplayName: String,
) : ViewModel() {

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing profile", root)
            emit(UiState.Error(root.message ?: "Profil yüklənmədi"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    val publicRoomsState: StateFlow<UiState<List<GameRoom>>> = repository.observePublicWaitingRooms()
        .map<List<GameRoom>, UiState<List<GameRoom>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing public rooms", root)
            emit(UiState.Error(root.message ?: "Masalar yüklənmədi"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    val myRoomsState: StateFlow<UiState<List<GameRoom>>> = repository.observeMyRooms(currentUserId)
        .map<List<GameRoom>, UiState<List<GameRoom>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing my rooms", root)
            emit(UiState.Error(root.message ?: "Otaqlar yüklənmədi"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    init {
        viewModelScope.launch {
            try {
                repository.ensureProfile(initialDisplayName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "ensureProfile failed: ${e.message}")
            }
        }
    }

    private fun currentProfileOrDefault(fallbackName: String = "Oyunçu"): UserProfile {
        val loaded = (profileState.value as? UiState.Success)?.data
        return loaded ?: UserProfile(id = currentUserId, userId = currentUserId, displayName = fallbackName)
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun updateProfile(displayName: String, avatarKey: String, preferredLang: String) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.updateProfile(displayName, avatarKey, preferredLang)
            _busy.value = false
            result.onFailure { _actionMessage.value = it.localizedMessage ?: "Xəta baş verdi" }
        }
    }

    fun toggleLanguage(newLang: String) {
        val profile = currentProfileOrDefault()
        updateProfile(profile.displayName.ifBlank { "Oyunçu" }, profile.avatarKey, newLang)
    }

    fun quickMatch(onRoomReady: (String) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.quickMatch(currentProfileOrDefault())
            _busy.value = false
            result.onSuccess(onRoomReady)
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Matchmaking xətası" }
        }
    }

    fun createRoom(
        title: String,
        visibility: RoomVisibility,
        maxPlayers: Long,
        includeManiac: Boolean,
        includeLover: Boolean,
        voiceEnabled: Boolean,
        discussionSeconds: Long,
        nightSeconds: Long,
        voteSeconds: Long,
        onRoomCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.createRoom(
                title = title,
                visibility = visibility,
                maxPlayers = maxPlayers,
                includeManiac = includeManiac,
                includeLover = includeLover,
                voiceEnabled = voiceEnabled,
                discussionSeconds = discussionSeconds,
                nightSeconds = nightSeconds,
                voteSeconds = voteSeconds,
                hostProfile = currentProfileOrDefault(),
            )
            _busy.value = false
            result.onSuccess(onRoomCreated)
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Otaq yaradılmadı" }
        }
    }

    fun joinRoomByCode(code: String, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.joinRoomByCode(code, currentProfileOrDefault())
            _busy.value = false
            result.onSuccess(onJoined)
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Otağa qoşulmaq olmadı" }
        }
    }

    private companion object {
        const val TAG = "MainViewModel"
    }
}
