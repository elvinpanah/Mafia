package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.i18n.GameStrings
import com.example.data.model.ChatChannel
import com.example.data.model.GamePhase
import com.example.data.model.GameRoom
import com.example.data.model.RoomMessage
import com.example.data.model.RoomPlayer
import com.example.ui.components.RoomChatSheet
import com.example.ui.components.VoiceChatDock
import com.example.ui.components.avatarColorFor
import com.example.ui.components.avatarIconFor
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.DoctorEmerald
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.MidnightCharcoal
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SalonSurface
import com.example.ui.theme.SpeakingGreen
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.VelvetCrimson
import com.example.voice.VoiceStatus
import java.util.Locale

@Composable
fun LobbyScreen(
    strings: GameStrings,
    room: GameRoom,
    players: List<RoomPlayer>,
    messages: List<RoomMessage>,
    currentUserId: String,
    voiceStatus: VoiceStatus,
    busy: Boolean,
    onStartVoice: () -> Unit,
    onToggleMute: () -> Unit,
    onPushToTalkChange: (Boolean) -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleReady: (Boolean) -> Unit,
    onUpdateSettings: (
        includeManiac: Boolean,
        includeLover: Boolean,
        voiceEnabled: Boolean,
        discussionSec: Long,
        nightSec: Long,
        voteSec: Long,
    ) -> Unit,
    onStartGame: () -> Unit,
    onSendMessage: (String, ChatChannel) -> Unit,
    onLeave: () -> Unit,
    onCopied: (String) -> Unit,
) {
    BackHandler(onBack = onLeave)
    val context = LocalContext.current
    val isHost = room.hostId == currentUserId
    val selfPlayer = players.firstOrNull { it.userId == currentUserId }
    var showChat by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(MidnightCharcoal, ObsidianBlack)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onLeave,
                modifier = Modifier.testTag("lobby_leave_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = room.title,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${players.size}/${room.maxPlayers} ${strings.playersCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = { showChat = true },
                modifier = Modifier.testTag("lobby_chat_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.ChatBubbleOutline,
                    contentDescription = stringResource(R.string.cd_chat_open),
                    tint = AntiqueGold,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Shareable Room Code Card
        Surface(
            color = SalonSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, AntiqueGold.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cb?.setPrimaryClip(ClipData.newPlainText("Room Code", room.id))
                    onCopied(strings.codeCopied)
                }
                .testTag("copy_room_code_card"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = strings.waitingPlayers,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = room.id,
                        style = MaterialTheme.typography.displayMedium,
                        color = AntiqueGold,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_code),
                    tint = AntiqueGold,
                )
            }
        }

        // Host compact toggles
        if (isHost) {
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilterChip(
                    selected = room.includeManiac,
                    onClick = {
                        onUpdateSettings(
                            !room.includeManiac,
                            room.includeLover,
                            room.voiceEnabled,
                            room.discussionSeconds,
                            room.nightSeconds,
                            room.voteSeconds,
                        )
                    },
                    label = { Text(strings.roleManiac) },
                )
                FilterChip(
                    selected = room.includeLover,
                    onClick = {
                        onUpdateSettings(
                            room.includeManiac,
                            !room.includeLover,
                            room.voiceEnabled,
                            room.discussionSeconds,
                            room.nightSeconds,
                            room.voteSeconds,
                        )
                    },
                    label = { Text(strings.roleLover) },
                )
                FilterChip(
                    selected = room.voiceEnabled,
                    onClick = {
                        onUpdateSettings(
                            room.includeManiac,
                            room.includeLover,
                            !room.voiceEnabled,
                            room.discussionSeconds,
                            room.nightSeconds,
                            room.voteSeconds,
                        )
                    },
                    label = { Text(strings.voiceOn) },
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Player Seats Grid
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 148.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(players, key = { it.userId }) { player ->
                val isSpeaking = player.userId in voiceStatus.speakingPeerIds || player.speaking
                val isPlayerHost = player.userId == room.hostId
                val color = avatarColorFor(player.avatarKey)
                Surface(
                    color = SalonSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        width = if (isSpeaking) 2.dp else 1.dp,
                        color = if (isSpeaking) SpeakingGreen else if (player.ready) DoctorEmerald.copy(alpha = 0.5f) else SurfaceStroke,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(color.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = avatarIconFor(player.avatarKey),
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = player.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (isPlayerHost) {
                                    Icon(
                                        imageVector = Icons.Filled.WorkspacePremium,
                                        contentDescription = null,
                                        tint = AntiqueGold,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = strings.hostLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AntiqueGold,
                                    )
                                } else if (player.ready) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = DoctorEmerald,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = strings.ready,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DoctorEmerald,
                                    )
                                } else {
                                    Text(
                                        text = strings.notReady,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (player.muted) {
                                    Icon(
                                        imageVector = Icons.Filled.MicOff,
                                        contentDescription = null,
                                        tint = VelvetCrimson,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Persistent Voice Chat Dock
        VoiceChatDock(
            strings = strings,
            voiceEnabled = room.voiceEnabled,
            phase = GamePhase.LOBBY,
            isMafiaTeam = false,
            isAlive = true,
            voiceStatus = voiceStatus,
            onStartVoice = onStartVoice,
            onToggleMute = onToggleMute,
            onPushToTalkChange = onPushToTalkChange,
            onToggleSpeaker = onToggleSpeaker,
        )

        Spacer(Modifier.height(10.dp))

        // Bottom Primary Action
        if (isHost) {
            val canStart = players.size >= room.minPlayers.toInt()
            Button(
                onClick = onStartGame,
                enabled = canStart && !busy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AntiqueGold,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = ElevatedCard,
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("start_game_button"),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (canStart) {
                        strings.startGame
                    } else {
                        String.format(Locale.ROOT, strings.needMorePlayers, room.minPlayers.toInt())
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        } else {
            val ready = selfPlayer?.ready == true
            OutlinedButton(
                onClick = { onToggleReady(ready) },
                border = BorderStroke(1.dp, if (ready) DoctorEmerald else AntiqueGold),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("toggle_ready_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = if (ready) DoctorEmerald else AntiqueGold,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (ready) strings.ready else strings.notReady,
                    color = if (ready) DoctorEmerald else AntiqueGold,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }

    if (showChat) {
        RoomChatSheet(
            strings = strings,
            messages = messages,
            currentUserId = currentUserId,
            isMafiaTeam = false,
            isAlive = true,
            initialChannel = ChatChannel.GLOBAL,
            onSendMessage = onSendMessage,
            onDismiss = { showChat = false },
        )
    }
}
