package com.example.voice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.example.data.model.SignalType
import com.example.data.model.VoiceSignal
import com.example.data.repository.MafiaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

data class VoiceStatus(
    val initialized: Boolean = false,
    val connectedPeerCount: Int = 0,
    val speakerEnabled: Boolean = true,
    val micMuted: Boolean = false,
    val phaseAllowedToSpeak: Boolean = true,
    val speakingPeerIds: Set<String> = emptySet(),
    val lastError: String? = null,
)

/**
 * Real-time Peer-to-Peer WebRTC mesh audio manager backed by Firestore signaling.
 * Supports automatic phase gating (global day channel vs secret Mafia night channel),
 * mute/unmute, push-to-talk, speakerphone routing, and live audio-level detection via RTCStats.
 */
class WebRtcVoiceManager(
    context: Context,
    private val roomId: String,
    private val selfUserId: String,
    private val repository: MafiaRepository,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var factory: PeerConnectionFactory? = null
    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private val peerConnections = mutableMapOf<String, PeerConnection>()
    private val processedSignalIds = mutableSetOf<String>()
    private var statsJob: Job? = null

    private var allowedHearPeers: Set<String> = emptySet()
    private var canSpeakByPhase: Boolean = true
    private var userMuted: Boolean = false

    private val _status = MutableStateFlow(VoiceStatus())
    val status: StateFlow<VoiceStatus> = _status.asStateFlow()

    private val iceServers = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
    )

    fun start() {
        if (_status.value.initialized) return
        try {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
            )
            val audioDeviceModule = JavaAudioDeviceModule.builder(appContext)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()

            factory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(audioDeviceModule)
                .createPeerConnectionFactory()

            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            }
            localAudioSource = factory?.createAudioSource(constraints)
            localAudioTrack = factory?.createAudioTrack("mafiya_mic_$selfUserId", localAudioSource)
            applyMicEnabled()

            configureAudioMode(speaker = true)
            _status.value = _status.value.copy(initialized = true, lastError = null)
            startStatsPolling()
        } catch (e: Exception) {
            Log.w(TAG, "WebRTC initialization skipped or failed: ${e.message}", e)
            _status.value = _status.value.copy(
                initialized = false,
                lastError = e.localizedMessage ?: "Voice unavailable on this device",
            )
        }
    }

    fun syncPeers(allPeerIds: List<String>, hearablePeerIds: Set<String>, canSpeak: Boolean) {
        allowedHearPeers = hearablePeerIds
        canSpeakByPhase = canSpeak
        applyMicEnabled()

        if (!_status.value.initialized) return

        val remoteIds = allPeerIds.filter { it != selfUserId }.toSet()
        // Close departed peers
        val toClose = peerConnections.keys.filter { it !in remoteIds }
        toClose.forEach { peerId ->
            peerConnections.remove(peerId)?.close()
        }

        // Deterministic offerer rule prevents SDP glare: lexicographically smaller UID initiates Offer
        for (peerId in remoteIds) {
            if (!peerConnections.containsKey(peerId)) {
                val pc = createPeerConnection(peerId) ?: continue
                peerConnections[peerId] = pc
                if (selfUserId < peerId) {
                    createAndSendOffer(peerId, pc)
                }
            }
            updateRemoteTrackAudibility(peerId, peerId in allowedHearPeers)
        }

        _status.value = _status.value.copy(
            connectedPeerCount = peerConnections.count { (_, pc) ->
                pc.connectionState() == PeerConnection.PeerConnectionState.CONNECTED
            },
            phaseAllowedToSpeak = canSpeakByPhase,
        )
    }

    fun handleIncomingSignal(signal: VoiceSignal) {
        if (!_status.value.initialized) return
        if (signal.id.isNotBlank() && !processedSignalIds.add(signal.id)) return

        val peerId = signal.fromUserId
        if (peerId == selfUserId || peerId.isBlank()) return

        when (signal.signalTypeEnum) {
            SignalType.OFFER -> {
                val pc = peerConnections.getOrPut(peerId) {
                    createPeerConnection(peerId) ?: return
                }
                val sdp = parseSdp(signal.payload, SessionDescription.Type.OFFER) ?: return
                pc.setRemoteDescription(SimpleSdpObserver("setRemoteOffer"), sdp)
                pc.createAnswer(object : SimpleSdpObserver("createAnswer") {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        if (desc == null) return
                        pc.setLocalDescription(SimpleSdpObserver("setLocalAnswer"), desc)
                        sendSdp(peerId, SignalType.ANSWER, desc)
                    }
                }, MediaConstraints())
            }
            SignalType.ANSWER -> {
                val pc = peerConnections[peerId] ?: return
                val sdp = parseSdp(signal.payload, SessionDescription.Type.ANSWER) ?: return
                pc.setRemoteDescription(SimpleSdpObserver("setRemoteAnswer"), sdp)
            }
            SignalType.ICE -> {
                val pc = peerConnections[peerId] ?: return
                val candidate = parseIce(signal.payload) ?: return
                pc.addIceCandidate(candidate)
            }
            SignalType.BYE -> {
                peerConnections.remove(peerId)?.close()
            }
        }

        if (signal.id.isNotBlank()) {
            scope.launch(Dispatchers.IO) {
                repository.deleteSignal(roomId, signal.id)
            }
        }
    }

    fun setMuted(muted: Boolean) {
        userMuted = muted
        applyMicEnabled()
        _status.value = _status.value.copy(micMuted = muted)
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        configureAudioMode(enabled)
        _status.value = _status.value.copy(speakerEnabled = enabled)
    }

    private fun applyMicEnabled() {
        localAudioTrack?.setEnabled(!userMuted && canSpeakByPhase)
    }

    private fun updateRemoteTrackAudibility(peerId: String, audible: Boolean) {
        val pc = peerConnections[peerId] ?: return
        pc.receivers?.forEach { receiver ->
            val track = receiver.track()
            if (track is AudioTrack) {
                track.setEnabled(audible)
            }
        }
    }

    private fun createPeerConnection(peerId: String): PeerConnection? {
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val pc = factory?.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                val json = JSONObject().apply {
                    put("sdpMid", candidate.sdpMid)
                    put("sdpMLineIndex", candidate.sdpMLineIndex)
                    put("sdp", candidate.sdp)
                }.toString()
                scope.launch(Dispatchers.IO) {
                    repository.sendSignal(roomId, peerId, SignalType.ICE, json)
                }
            }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is AudioTrack) {
                    track.setEnabled(peerId in allowedHearPeers)
                }
            }
            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                val connected = peerConnections.count { (_, conn) ->
                    conn.connectionState() == PeerConnection.PeerConnectionState.CONNECTED
                }
                _status.value = _status.value.copy(connectedPeerCount = connected)
            }
        }) ?: return null

        localAudioTrack?.let { track ->
            pc.addTrack(track, listOf("mafiya_stream_$selfUserId"))
        }
        return pc
    }

    private fun createAndSendOffer(peerId: String, pc: PeerConnection) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        pc.createOffer(object : SimpleSdpObserver("createOffer") {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null) return
                pc.setLocalDescription(SimpleSdpObserver("setLocalOffer"), desc)
                sendSdp(peerId, SignalType.OFFER, desc)
            }
        }, constraints)
    }

    private fun sendSdp(peerId: String, type: SignalType, desc: SessionDescription) {
        val json = JSONObject().apply {
            put("type", desc.type.canonicalForm())
            put("sdp", desc.description)
        }.toString()
        scope.launch(Dispatchers.IO) {
            repository.sendSignal(roomId, peerId, type, json)
        }
    }

    private fun parseSdp(payload: String, fallback: SessionDescription.Type): SessionDescription? =
        try {
            val obj = JSONObject(payload)
            SessionDescription(fallback, obj.getString("sdp"))
        } catch (_: Exception) {
            null
        }

    private fun parseIce(payload: String): IceCandidate? =
        try {
            val obj = JSONObject(payload)
            IceCandidate(
                obj.optString("sdpMid"),
                obj.optInt("sdpMLineIndex"),
                obj.getString("sdp"),
            )
        } catch (_: Exception) {
            null
        }

    private fun startStatsPolling() {
        statsJob?.cancel()
        statsJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(550L)
                val activeSpeakers = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
                val snapshotConnections = peerConnections.toList()
                snapshotConnections.forEach { (peerId, pc) ->
                    try {
                        pc.getStats { report ->
                            var speaking = false
                            report.statsMap.values.forEach { stat ->
                                if (stat.type == "inbound-rtp") {
                                    val level = (stat.members["audioLevel"] as? Number)?.toDouble() ?: 0.0
                                    if (level > 0.04) speaking = true
                                }
                                if (stat.type == "media-source") {
                                    val level = (stat.members["audioLevel"] as? Number)?.toDouble() ?: 0.0
                                    if (level > 0.04 && !userMuted && canSpeakByPhase) {
                                        activeSpeakers.add(selfUserId)
                                    }
                                }
                            }
                            if (speaking && peerId in allowedHearPeers) {
                                activeSpeakers.add(peerId)
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
                delay(180L)
                _status.value = _status.value.copy(speakingPeerIds = activeSpeakers.toSet())
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun configureAudioMode(speaker: Boolean) {
        val am = audioManager ?: return
        try {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (speaker) {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                } else {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                val device = am.availableCommunicationDevices.firstOrNull { it.type == targetType }
                if (device != null) {
                    am.setCommunicationDevice(device)
                }
            } else {
                am.isSpeakerphoneOn = speaker
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio routing update failed: ${e.message}")
        }
    }

    fun release() {
        statsJob?.cancel()
        statsJob = null
        peerConnections.forEach { (_, pc) ->
            try {
                pc.close()
            } catch (_: Exception) {
            }
        }
        peerConnections.clear()
        try {
            localAudioTrack?.dispose()
            localAudioSource?.dispose()
            factory?.dispose()
        } catch (_: Exception) {
        }
        localAudioTrack = null
        localAudioSource = null
        factory = null
        try {
            audioManager?.let { am ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    am.clearCommunicationDevice()
                }
                am.mode = AudioManager.MODE_NORMAL
            }
        } catch (_: Exception) {
        }
        _status.value = VoiceStatus()
    }

    private open class SimpleSdpObserver(private val tag: String) : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {
            Log.w(TAG, "SDP create failure ($tag): $error")
        }
        override fun onSetFailure(error: String?) {
            Log.w(TAG, "SDP set failure ($tag): $error")
        }
    }

    companion object {
        private const val TAG = "WebRtcVoiceManager"
    }
}
