package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.i18n.GameStrings
import com.example.data.model.ChatChannel
import com.example.data.model.RoomMessage
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.SalonSurface
import com.example.ui.theme.VelvetCrimson

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomChatSheet(
    strings: GameStrings,
    messages: List<RoomMessage>,
    currentUserId: String,
    isMafiaTeam: Boolean,
    isAlive: Boolean,
    initialChannel: ChatChannel,
    onSendMessage: (text: String, channel: ChatChannel) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeChannel by remember(initialChannel) { mutableStateOf(initialChannel) }
    var draft by remember { mutableStateOf("") }

    val availableChannels = remember(isMafiaTeam, isAlive) {
        buildList {
            add(ChatChannel.GLOBAL)
            if (isMafiaTeam) add(ChatChannel.MAFIA)
            if (!isAlive) add(ChatChannel.GHOST)
            add(ChatChannel.SYSTEM)
        }
    }

    val filtered = remember(messages, activeChannel) {
        messages.filter { it.channelEnum == activeChannel }
    }
    val listState = rememberLazyListState()

    LaunchedEffect(filtered.size) {
        if (filtered.isNotEmpty()) {
            listState.animateScrollToItem(filtered.lastIndex)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SalonSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 520.dp)
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                availableChannels.forEach { channel ->
                    val label = when (channel) {
                        ChatChannel.GLOBAL -> strings.chatGlobal
                        ChatChannel.MAFIA -> strings.chatMafia
                        ChatChannel.GHOST -> strings.chatGhost
                        ChatChannel.SYSTEM -> strings.chatSystem
                    }
                    FilterChip(
                        selected = activeChannel == channel,
                        onClick = { activeChannel = channel },
                        label = { Text(label) },
                        modifier = Modifier.testTag("chat_tab_${channel.name.lowercase()}"),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filtered, key = { it.id.ifBlank { "${it.senderId}_${it.text.hashCode()}" } }) { msg ->
                    val isMine = msg.senderId == currentUserId
                    val isSystem = msg.channelEnum == ChatChannel.SYSTEM
                    val isMafiaMsg = msg.channelEnum == ChatChannel.MAFIA
                    val bg = when {
                        isSystem -> AntiqueGold.copy(alpha = 0.14f)
                        isMafiaMsg -> VelvetCrimson.copy(alpha = 0.22f)
                        isMine -> MaterialTheme.colorScheme.primaryContainer
                        else -> ElevatedCard
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine && !isSystem) Arrangement.End else Arrangement.Start,
                    ) {
                        Surface(
                            color = bg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.padding(horizontal = 2.dp),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                if (!isMine || isSystem) {
                                    Text(
                                        text = msg.senderName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMafiaMsg) VelvetCrimson else AntiqueGold,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                }
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            if (activeChannel != ChatChannel.SYSTEM) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 300) draft = it },
                        placeholder = { Text(strings.chatPlaceholder) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("chat_message_input"),
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            val clean = draft.trim()
                            if (clean.isNotEmpty()) {
                                onSendMessage(clean, activeChannel)
                                draft = ""
                            }
                        },
                        enabled = draft.trim().isNotEmpty(),
                        modifier = Modifier
                            .background(AntiqueGold, RoundedCornerShape(12.dp))
                            .testTag("chat_send_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = strings.send,
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
