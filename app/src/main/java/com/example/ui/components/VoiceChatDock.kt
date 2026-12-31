package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.i18n.GameStrings
import com.example.data.model.GamePhase
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.DoctorEmerald
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.SalonSurface
import com.example.ui.theme.SpeakingGreen
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.VelvetCrimson
import com.example.voice.VoiceStatus

@Composable
fun VoiceChatDock(
    strings: GameStrings,
    voiceEnabled: Boolean,
    phase: GamePhase,
    isMafiaTeam: Boolean,
    isAlive: Boolean,
    voiceStatus: VoiceStatus,
    onStartVoice: () -> Unit,
    onToggleMute: () -> Unit,
    onPushToTalkChange: (Boolean) -> Unit,
    onToggleSpeaker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!voiceEnabled) return

    val context = LocalContext.current
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            micGranted = granted
            if (granted) onStartVoice()
        },
    )

    LaunchedEffect(micGranted) {
        if (micGranted) onStartVoice()
    }

    val channelLabel: String
    val channelColor: Color
    when {
        phase == GamePhase.NIGHT && isMafiaTeam && isAlive -> {
            channelLabel = strings.voiceChannelMafia
            channelColor = VelvetCrimson
        }
        phase == GamePhase.NIGHT -> {
            channelLabel = strings.voiceChannelMutedNight
            channelColor = MaterialTheme.colorScheme.onSurfaceVariant
        }
        !isAlive && phase != GamePhase.LOBBY && phase != GamePhase.GAME_OVER -> {
            channelLabel = strings.voiceChannelDead
            channelColor = MaterialTheme.colorScheme.onSurfaceVariant
        }
        else -> {
            channelLabel = strings.voiceChannelGlobal
            channelColor = DoctorEmerald
        }
    }

    Surface(
        color = SalonSurface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, channelColor.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        if (!micGranted) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.MicOff,
                    contentDescription = null,
                    tint = AntiqueGold,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = strings.micPermissionRequired,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp).testTag("grant_mic_permission_button"),
                ) {
                    Text(strings.allowMic)
                }
            }
        } else {
            val canSpeak = voiceStatus.phaseAllowedToSpeak
            val isLive = canSpeak && !voiceStatus.micMuted
            val micBg by animateColorAsState(
                targetValue = when {
                    !canSpeak -> ElevatedCard
                    isLive -> SpeakingGreen.copy(alpha = 0.22f)
                    else -> VelvetCrimson.copy(alpha = 0.2f)
                },
                label = "micBg",
            )
            val micTint = when {
                !canSpeak -> MaterialTheme.colorScheme.onSurfaceVariant
                isLive -> SpeakingGreen
                else -> VelvetCrimson
            }

            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Mute/Unmute button (48dp touch target)
                IconButton(
                    onClick = onToggleMute,
                    enabled = canSpeak,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(micBg)
                        .testTag("voice_mute_button"),
                ) {
                    Icon(
                        imageVector = if (isLive) Icons.Filled.Mic else Icons.Filled.MicOff,
                        contentDescription = stringResource(R.string.cd_mic_toggle),
                        tint = micTint,
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = channelLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = channelColor,
                        maxLines = 1,
                    )
                    Text(
                        text = if (voiceStatus.connectedPeerCount > 0) {
                            "${strings.voiceConnected} (${voiceStatus.connectedPeerCount})"
                        } else if (voiceStatus.lastError != null) {
                            voiceStatus.lastError
                        } else {
                            strings.voiceConnecting
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }

                // Push-to-Talk hold chip (48dp height)
                var pttPressed by remember { mutableStateOf(false) }
                Surface(
                    color = if (pttPressed && canSpeak) AntiqueGold else ElevatedCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SurfaceStroke),
                    modifier = Modifier
                        .height(48.dp)
                        .pointerInput(canSpeak) {
                            if (!canSpeak) return@pointerInput
                            detectTapGestures(
                                onPress = {
                                    pttPressed = true
                                    onPushToTalkChange(true)
                                    tryAwaitRelease()
                                    pttPressed = false
                                    onPushToTalkChange(false)
                                }
                            )
                        }
                        .testTag("voice_ptt_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RecordVoiceOver,
                            contentDescription = strings.pttHold,
                            tint = if (pttPressed && canSpeak) Color(0xFF1B1402) else AntiqueGold,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                // Speaker/Earpiece toggle (48dp touch target)
                IconButton(
                    onClick = onToggleSpeaker,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ElevatedCard)
                        .testTag("voice_speaker_button"),
                ) {
                    Icon(
                        imageVector = if (voiceStatus.speakerEnabled) {
                            Icons.AutoMirrored.Filled.VolumeUp
                        } else {
                            Icons.Filled.Headphones
                        },
                        contentDescription = stringResource(R.string.cd_speaker_toggle),
                        tint = if (voiceStatus.speakerEnabled) AntiqueGold else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
