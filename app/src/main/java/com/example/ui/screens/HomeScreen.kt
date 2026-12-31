package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.i18n.GameStrings
import com.example.data.model.GameRoom
import com.example.data.model.RoomVisibility
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.DoctorEmerald
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SalonSurface
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.VelvetCrimson
import com.example.viewmodel.UiState

@Composable
fun SalonHomeScreen(
    strings: GameStrings,
    publicRoomsState: UiState<List<GameRoom>>,
    myActiveRoom: GameRoom?,
    busy: Boolean,
    onQuickMatch: () -> Unit,
    onCreateRoom: (
        title: String,
        visibility: RoomVisibility,
        maxPlayers: Long,
        includeManiac: Boolean,
        includeLover: Boolean,
        voiceEnabled: Boolean,
        discussionSec: Long,
        nightSec: Long,
        voteSec: Long,
    ) -> Unit,
    onJoinByCode: (String) -> Unit,
    onOpenRoom: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hero_noir)
    } else {
        null
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Hero Banner Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, AntiqueGold.copy(alpha = 0.28f)),
                    color = SalonSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                        AsyncImage(
                            model = R.drawable.img_hero_noir,
                            contentDescription = stringResource(R.string.cd_hero_banner),
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.45f to ObsidianBlack.copy(alpha = 0.35f),
                                        1f to ObsidianBlack.copy(alpha = 0.92f),
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(18.dp),
                        ) {
                            Text(
                                text = strings.appTitle,
                                style = MaterialTheme.typography.displayMedium,
                                color = Color(0xFFF3EFE6),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = strings.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD6CEBE),
                            )
                        }
                    }
                }
            }

            // Rejoin active room banner if present
            if (myActiveRoom != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, VelvetCrimson.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenRoom(myActiveRoom.id) }
                            .testTag("rejoin_active_room_card"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = myActiveRoom.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "#${myActiveRoom.id} • ${myActiveRoom.playerIds.size}/${myActiveRoom.maxPlayers}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = strings.join,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            // Primary Quick Match CTA + Create / Join Row
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onQuickMatch,
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("quick_match_button"),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.quickMatch, style = MaterialTheme.typography.titleMedium)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showCreateDialog = true },
                            enabled = !busy,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, AntiqueGold.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("create_room_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.createRoom, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { showJoinDialog = true },
                            enabled = !busy,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, SurfaceStroke),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("join_by_code_button"),
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.joinByCode, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Section Header: Public Tables
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Public,
                        contentDescription = null,
                        tint = AntiqueGold,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = strings.activeTables,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    val count = (publicRoomsState as? UiState.Success)?.data?.size ?: 0
                    Surface(
                        color = ElevatedCard,
                        shape = RoundedCornerShape(50.dp),
                    ) {
                        Text(
                            text = "$count",
                            style = MaterialTheme.typography.labelMedium,
                            color = AntiqueGold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Public rooms list
            when (publicRoomsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = AntiqueGold)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, tint = VelvetCrimson)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = publicRoomsState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
                is UiState.Success -> {
                    val rooms = publicRoomsState.data
                    if (rooms.isEmpty()) {
                        item {
                            Surface(
                                color = SalonSurface,
                                shape = MaterialTheme.shapes.large,
                                border = BorderStroke(1.dp, SurfaceStroke),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(AntiqueGold.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Group,
                                            contentDescription = null,
                                            tint = AntiqueGold,
                                            modifier = Modifier.size(28.dp),
                                        )
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = strings.noTablesTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = strings.noTablesSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        items(rooms, key = { it.id }) { room ->
                            PublicRoomCard(
                                room = room,
                                strings = strings,
                                onJoin = { onJoinByCode(room.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateRoomDialog(
            strings = strings,
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, visibility, maxP, maniac, lover, voice, disc, night, vote ->
                showCreateDialog = false
                onCreateRoom(title, visibility, maxP, maniac, lover, voice, disc, night, vote)
            },
        )
    }

    if (showJoinDialog) {
        JoinByCodeDialog(
            strings = strings,
            onDismiss = { showJoinDialog = false },
            onJoin = { code ->
                showJoinDialog = false
                onJoinByCode(code)
            },
        )
    }
}

@Composable
private fun PublicRoomCard(
    room: GameRoom,
    strings: GameStrings,
    onJoin: () -> Unit,
) {
    Surface(
        color = SalonSurface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, SurfaceStroke),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onJoin)
            .testTag("public_room_card_${room.id}"),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ElevatedCard),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${room.playerIds.size}/${room.maxPlayers}",
                    style = MaterialTheme.typography.titleSmall,
                    color = AntiqueGold,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = room.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "#${room.id}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (room.voiceEnabled) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = null,
                                tint = DoctorEmerald,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = strings.voiceOn,
                                style = MaterialTheme.typography.labelSmall,
                                color = DoctorEmerald,
                            )
                        }
                    }
                    if (room.includeManiac) {
                        Text(
                            text = strings.roleManiac,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onJoin,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.height(48.dp).testTag("join_room_btn_${room.id}"),
            ) {
                Text(strings.join)
            }
        }
    }
}

@Composable
private fun CreateRoomDialog(
    strings: GameStrings,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        visibility: RoomVisibility,
        maxPlayers: Long,
        includeManiac: Boolean,
        includeLover: Boolean,
        voiceEnabled: Boolean,
        discussionSec: Long,
        nightSec: Long,
        voteSec: Long,
    ) -> Unit,
) {
    var title by remember { mutableStateOf("Bakı Noir Masası") }
    var isPublic by remember { mutableStateOf(true) }
    var maxPlayers by remember { mutableFloatStateOf(10f) }
    var includeManiac by remember { mutableStateOf(true) }
    var includeLover by remember { mutableStateOf(true) }
    var voiceEnabled by remember { mutableStateOf(true) }
    var discussionSec by remember { mutableFloatStateOf(90f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SalonSurface,
        title = { Text(strings.createRoom, style = MaterialTheme.typography.headlineMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 40) title = it },
                    label = { Text(strings.roomNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_room_title_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isPublic,
                        onClick = { isPublic = true },
                        label = { Text(strings.publicRoom) },
                    )
                    FilterChip(
                        selected = !isPublic,
                        onClick = { isPublic = false },
                        label = { Text(strings.privateRoom) },
                    )
                }
                Column {
                    Text(
                        text = "${strings.playersCount}: ${maxPlayers.toInt()}",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Slider(
                        value = maxPlayers,
                        onValueChange = { maxPlayers = it },
                        valueRange = 4f..12f,
                        steps = 7,
                    )
                }
                Column {
                    Text(
                        text = "${strings.discussionTimer}: ${discussionSec.toInt()}",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Slider(
                        value = discussionSec,
                        onValueChange = { discussionSec = it },
                        valueRange = 45f..180f,
                        steps = 8,
                    )
                }
                ToggleRow(strings.includeManiac, includeManiac) { includeManiac = it }
                ToggleRow(strings.includeLover, includeLover) { includeLover = it }
                ToggleRow(strings.enableVoiceChat, voiceEnabled) { voiceEnabled = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        title,
                        if (isPublic) RoomVisibility.PUBLIC else RoomVisibility.PRIVATE,
                        maxPlayers.toLong(),
                        includeManiac,
                        includeLover,
                        voiceEnabled,
                        discussionSec.toLong(),
                        35L,
                        30L,
                    )
                },
                modifier = Modifier.testTag("confirm_create_room_button"),
            ) {
                Text(strings.create)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

@Composable
private fun JoinByCodeDialog(
    strings: GameStrings,
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit,
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SalonSurface,
        title = { Text(strings.joinByCode, style = MaterialTheme.typography.headlineMedium) },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { if (it.length <= 10) code = it.uppercase() },
                label = { Text(strings.roomCodeLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("join_code_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { onJoin(code) },
                enabled = code.trim().length >= 3,
                modifier = Modifier.testTag("confirm_join_code_button"),
            ) {
                Text(strings.join)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}
