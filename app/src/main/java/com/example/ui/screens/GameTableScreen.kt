package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.i18n.GameStrings
import com.example.data.model.ActionType
import com.example.data.model.ChatChannel
import com.example.data.model.CheckResultCode
import com.example.data.model.GameAction
import com.example.data.model.GamePhase
import com.example.data.model.GameRoom
import com.example.data.model.InvestigationResult
import com.example.data.model.MafiaRole
import com.example.data.model.PlayerRole
import com.example.data.model.RoomMessage
import com.example.data.model.RoomPlayer
import com.example.data.model.WinnerTeam
import com.example.ui.components.RoomChatSheet
import com.example.ui.components.VoiceChatDock
import com.example.ui.components.accentColor
import com.example.ui.components.artworkRes
import com.example.ui.components.avatarColorFor
import com.example.ui.components.avatarIconFor
import com.example.ui.components.icon
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.CommissarBlue
import com.example.ui.theme.DayAmberBottom
import com.example.ui.theme.DayAmberTop
import com.example.ui.theme.DoctorEmerald
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.NightSkyBottom
import com.example.ui.theme.NightSkyTop
import com.example.ui.theme.SalonSurface
import com.example.ui.theme.SpeakingGreen
import com.example.ui.theme.SurfaceStroke
import com.example.ui.theme.VelvetCrimson
import com.example.ui.theme.VoteCrimsonBottom
import com.example.ui.theme.VoteCrimsonTop
import com.example.voice.VoiceStatus
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun GameTableScreen(
    strings: GameStrings,
    room: GameRoom,
    players: List<RoomPlayer>,
    visibleRoles: List<PlayerRole>,
    visibleActions: List<GameAction>,
    checks: List<InvestigationResult>,
    messages: List<RoomMessage>,
    currentUserId: String,
    voiceStatus: VoiceStatus,
    busy: Boolean,
    onStartVoice: () -> Unit,
    onToggleMute: () -> Unit,
    onPushToTalkChange: (Boolean) -> Unit,
    onToggleSpeaker: () -> Unit,
    onSubmitAction: (ActionType, String) -> Unit,
    onAdvancePhase: () -> Unit,
    onSendMessage: (String, ChatChannel) -> Unit,
    onExitToHome: () -> Unit,
) {
    BackHandler(onBack = onExitToHome)

    val phase = room.phaseEnum
    val isHost = room.hostId == currentUserId
    val selfAlive = currentUserId in room.alivePlayerIds
    val myRole = visibleRoles.firstOrNull { it.userId == currentUserId }?.roleEnum ?: MafiaRole.CITIZEN
    val isMafiaTeam = myRole.belongsToMafia()
    val mafiaAllies = remember(visibleRoles, players) {
        val allyIds = visibleRoles.filter { it.roleEnum.belongsToMafia() && it.userId != currentUserId }.map { it.userId }.toSet()
        players.filter { it.userId in allyIds }
    }

    var roleRevealed by remember { mutableStateOf(phase == GamePhase.ROLE_REVEAL) }
    var selectedTargetId by remember(phase, room.roundNumber) { mutableStateOf<String?>(null) }
    var donActionMode by remember(phase, room.roundNumber) { mutableStateOf(ActionType.MAFIA_KILL) }
    var showChat by remember { mutableStateOf(false) }

    // Live countdown ticker synced to Firestore phaseEndTimeMs
    var secondsLeft by remember(room.phaseEndTimeMs) { mutableLongStateOf(0L) }
    LaunchedEffect(room.phaseEndTimeMs) {
        while (room.phaseEndTimeMs > 0L) {
            val remaining = ((room.phaseEndTimeMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            secondsLeft = remaining
            if (remaining == 0L) break
            delay(500L)
        }
    }

    val topBg by animateColorAsState(
        targetValue = when (phase) {
            GamePhase.NIGHT -> NightSkyTop
            GamePhase.VOTING -> VoteCrimsonTop
            GamePhase.DAY_DISCUSSION -> DayAmberTop
            else -> NightSkyTop
        },
        label = "topBg",
    )
    val bottomBg by animateColorAsState(
        targetValue = when (phase) {
            GamePhase.NIGHT -> NightSkyBottom
            GamePhase.VOTING -> VoteCrimsonBottom
            GamePhase.DAY_DISCUSSION -> DayAmberBottom
            else -> NightSkyBottom
        },
        label = "bottomBg",
    )

    val phaseTitle = when (phase) {
        GamePhase.ROLE_REVEAL -> strings.phaseReveal
        GamePhase.NIGHT -> strings.phaseNight
        GamePhase.DAY_DISCUSSION -> strings.phaseDay
        GamePhase.VOTING -> strings.phaseVoting
        GamePhase.GAME_OVER -> strings.phaseGameOver
        GamePhase.LOBBY -> strings.appTitle
    }
    val phaseIcon = when (phase) {
        GamePhase.NIGHT -> Icons.Filled.NightlightRound
        GamePhase.DAY_DISCUSSION -> Icons.Filled.WbSunny
        GamePhase.VOTING -> Icons.Filled.Gavel
        GamePhase.GAME_OVER -> Icons.Filled.EmojiEvents
        else -> Icons.Filled.RemoveRedEye
    }
    val phaseAccent = when (phase) {
        GamePhase.NIGHT -> CommissarBlue
        GamePhase.DAY_DISCUSSION -> AntiqueGold
        GamePhase.VOTING -> VelvetCrimson
        GamePhase.GAME_OVER -> AntiqueGold
        else -> AntiqueGold
    }

    // Current round public vote tally
    val voteCounts = remember(visibleActions, room.roundNumber) {
        visibleActions
            .filter { it.roundNumber == room.roundNumber && it.actionTypeEnum == ActionType.VOTE }
            .groupingBy { it.targetId }
            .eachCount()
    }

    // Determine my active action type for this phase
    val myActionType: ActionType? = when {
        !selfAlive -> null
        phase == GamePhase.VOTING -> ActionType.VOTE
        phase == GamePhase.NIGHT -> when (myRole) {
            MafiaRole.DON -> donActionMode
            MafiaRole.MAFIA -> ActionType.MAFIA_KILL
            MafiaRole.COMMISSAR -> ActionType.COMMISSAR_CHECK
            MafiaRole.DOCTOR -> ActionType.DOCTOR_HEAL
            MafiaRole.MANIAC -> ActionType.MANIAC_KILL
            MafiaRole.LOVER -> ActionType.LOVER_BLOCK
            MafiaRole.CITIZEN -> null
        }
        else -> null
    }

    val alreadySubmittedTarget = remember(visibleActions, room.roundNumber, myActionType, currentUserId) {
        if (myActionType == null) null
        else visibleActions.firstOrNull {
            it.roundNumber == room.roundNumber &&
                it.actorId == currentUserId &&
                it.actionTypeEnum == myActionType
        }?.targetId
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(topBg, bottomBg))),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Phase Top Header + Countdown Timer
            Surface(
                color = SalonSurface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, phaseAccent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onExitToHome, modifier = Modifier.testTag("game_exit_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                    Icon(phaseIcon, contentDescription = null, tint = phaseAccent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = phaseTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = phaseAccent,
                            maxLines = 1,
                        )
                        Text(
                            text = String.format(Locale.ROOT, strings.roundLabel, room.roundNumber.toInt()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (room.phaseEndTimeMs > 0L) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(phaseAccent.copy(alpha = 0.16f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "${secondsLeft}s",
                                style = MaterialTheme.typography.titleMedium,
                                color = phaseAccent,
                            )
                        }
                    }
                    IconButton(onClick = { showChat = true }, modifier = Modifier.testTag("game_chat_button")) {
                        Icon(
                            imageVector = Icons.Filled.ChatBubbleOutline,
                            contentDescription = stringResource(R.string.cd_chat_open),
                            tint = AntiqueGold,
                        )
                    }
                }
            }

            // Latest announcement banner
            if (room.lastAnnouncement.isNotBlank()) {
                Surface(
                    color = ElevatedCard.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = room.lastAnnouncement,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            // Tap-to-Reveal Secret Role Card
            SecretRoleCard(
                strings = strings,
                role = myRole,
                revealed = roleRevealed,
                allies = mafiaAllies,
                onToggle = { roleRevealed = !roleRevealed },
            )

            // Private investigation dossier verdicts (Commissar / Don)
            if (checks.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(checks, key = { it.id.ifBlank { "${it.targetId}_${it.roundNumber}" } }) { check ->
                        val positive = check.resultEnum == CheckResultCode.MAFIA || check.resultEnum == CheckResultCode.COMMISSAR
                        Surface(
                            color = if (positive) VelvetCrimson.copy(alpha = 0.2f) else DoctorEmerald.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (positive) VelvetCrimson else DoctorEmerald),
                        ) {
                            Text(
                                text = "T${check.roundNumber} • ${check.targetName}: ${check.resultEnum.label(strings)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (positive) VelvetCrimson else DoctorEmerald,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // Don dual-action switch during Night
            if (phase == GamePhase.NIGHT && myRole == MafiaRole.DON && selfAlive) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FilterChip(
                        selected = donActionMode == ActionType.MAFIA_KILL,
                        onClick = { donActionMode = ActionType.MAFIA_KILL },
                        label = { Text(strings.donKillTab) },
                        modifier = Modifier.testTag("don_kill_tab"),
                    )
                    FilterChip(
                        selected = donActionMode == ActionType.DON_CHECK,
                        onClick = { donActionMode = ActionType.DON_CHECK },
                        label = { Text(strings.donCheckTab) },
                        modifier = Modifier.testTag("don_check_tab"),
                    )
                }
            }

            // Interactive Player Table Grid
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(players, key = { it.userId }) { player ->
                    val isAlive = player.alive
                    val isSpeaking = player.userId in voiceStatus.speakingPeerIds || player.speaking
                    val isSelected = selectedTargetId == player.userId || alreadySubmittedTarget == player.userId
                    val isTargetable = myActionType != null && isAlive && (
                        myActionType == ActionType.DOCTOR_HEAL || player.userId != currentUserId
                        )
                    val votes = voteCounts[player.userId] ?: 0
                    val avatarColor = avatarColorFor(player.avatarKey)
                    val revealedRole = if (player.revealedRole.isNotBlank()) MafiaRole.fromRaw(player.revealedRole) else null

                    Surface(
                        color = if (isSelected) phaseAccent.copy(alpha = 0.18f) else SalonSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            width = if (isSpeaking || isSelected) 2.dp else 1.dp,
                            color = when {
                                isSpeaking -> SpeakingGreen
                                isSelected -> phaseAccent
                                !isAlive -> VelvetCrimson.copy(alpha = 0.3f)
                                else -> SurfaceStroke
                            },
                        ),
                        modifier = Modifier
                            .alpha(if (isAlive) 1f else 0.52f)
                            .clickable(enabled = isTargetable) { selectedTargetId = player.userId }
                            .testTag("table_player_${player.userId}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(avatarColor.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = avatarIconFor(player.avatarKey),
                                        contentDescription = null,
                                        tint = avatarColor,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                if (votes > 0 && phase == GamePhase.VOTING) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(VelvetCrimson)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "$votes",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = player.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    revealedRole != null -> revealedRole.displayName(strings)
                                    !isAlive -> strings.eliminated
                                    player.userId == currentUserId -> strings.youLabel
                                    else -> "#${player.seatNumber}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = revealedRole?.accentColor() ?: MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            if (player.muted && isAlive) {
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

            // Action submission / Host next phase bar
            if (phase != GamePhase.GAME_OVER) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (myActionType != null) {
                        val canConfirm = selectedTargetId != null
                        Button(
                            onClick = {
                                val target = selectedTargetId ?: return@Button
                                onSubmitAction(myActionType, target)
                            },
                            enabled = canConfirm,
                            colors = ButtonDefaults.buttonColors(containerColor = phaseAccent),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("confirm_action_button"),
                        ) {
                            Icon(
                                imageVector = if (phase == GamePhase.VOTING) Icons.Filled.HowToVote else Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    alreadySubmittedTarget != null && selectedTargetId == null -> strings.actionSubmitted
                                    phase == GamePhase.VOTING -> strings.submitVote
                                    else -> strings.actionConfirm
                                },
                                maxLines = 1,
                            )
                        }
                    }
                    if (isHost) {
                        Button(
                            onClick = onAdvancePhase,
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AntiqueGold,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("host_next_phase_button"),
                        ) {
                            Icon(Icons.Filled.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.nextPhase, maxLines = 1)
                        }
                    }
                }
            }

            // Real-time WebRTC Voice Chat Dock
            VoiceChatDock(
                strings = strings,
                voiceEnabled = room.voiceEnabled,
                phase = phase,
                isMafiaTeam = isMafiaTeam,
                isAlive = selfAlive,
                voiceStatus = voiceStatus,
                onStartVoice = onStartVoice,
                onToggleMute = onToggleMute,
                onPushToTalkChange = onPushToTalkChange,
                onToggleSpeaker = onToggleSpeaker,
            )
        }

        // Game Over Victory Overlay
        AnimatedVisibility(
            visible = phase == GamePhase.GAME_OVER,
            modifier = Modifier.align(Alignment.Center).padding(20.dp),
        ) {
            val winnerText = when (room.winnerEnum) {
                WinnerTeam.CITIZENS -> strings.winnerCitizens
                WinnerTeam.MAFIA -> strings.winnerMafia
                WinnerTeam.MANIAC -> strings.winnerManiac
                WinnerTeam.NONE -> strings.phaseGameOver
            }
            val winnerColor = when (room.winnerEnum) {
                WinnerTeam.CITIZENS -> DoctorEmerald
                WinnerTeam.MAFIA -> VelvetCrimson
                WinnerTeam.MANIAC -> com.example.ui.theme.ManiacViolet
                WinnerTeam.NONE -> AntiqueGold
            }
            Surface(
                color = SalonSurface.copy(alpha = 0.97f),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(2.dp, winnerColor),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        tint = AntiqueGold,
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = winnerText,
                        style = MaterialTheme.typography.headlineLarge,
                        color = winnerColor,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = room.lastAnnouncement,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = onExitToHome,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("game_over_home_button"),
                    ) {
                        Text(strings.backToHome)
                    }
                }
            }
        }
    }

    if (showChat) {
        val defaultChannel = when {
            phase == GamePhase.NIGHT && isMafiaTeam && selfAlive -> ChatChannel.MAFIA
            !selfAlive -> ChatChannel.GHOST
            else -> ChatChannel.GLOBAL
        }
        RoomChatSheet(
            strings = strings,
            messages = messages,
            currentUserId = currentUserId,
            isMafiaTeam = isMafiaTeam,
            isAlive = selfAlive,
            initialChannel = defaultChannel,
            onSendMessage = onSendMessage,
            onDismiss = { showChat = false },
        )
    }
}

@Composable
private fun SecretRoleCard(
    strings: GameStrings,
    role: MafiaRole,
    revealed: Boolean,
    allies: List<RoomPlayer>,
    onToggle: () -> Unit,
) {
    val accent = role.accentColor()
    val artRes = role.artworkRes()
    val previewPainter = if (LocalInspectionMode.current && artRes != null) {
        painterResource(artRes)
    } else {
        null
    }

    Surface(
        color = SalonSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (revealed) accent else SurfaceStroke),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .testTag("secret_role_card"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (revealed && artRes != null) {
                AsyncImage(
                    model = artRes,
                    contentDescription = stringResource(R.string.cd_role_artwork),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(46.dp)
                        .aspectRatio(3f / 4f)
                        .clip(RoundedCornerShape(10.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (revealed) accent.copy(alpha = 0.2f) else ElevatedCard),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (revealed) role.icon() else Icons.Filled.VisibilityOff,
                        contentDescription = null,
                        tint = if (revealed) accent else AntiqueGold,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (revealed) {
                    Text(
                        text = role.displayName(strings),
                        style = MaterialTheme.typography.titleLarge,
                        color = accent,
                    )
                    Text(
                        text = role.nightPrompt(strings),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                    if (allies.isNotEmpty()) {
                        Text(
                            text = "${strings.mafiaAllies}: ${allies.joinToString { it.displayName }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = VelvetCrimson,
                        )
                    }
                } else {
                    Text(
                        text = strings.secretRole,
                        style = MaterialTheme.typography.titleMedium,
                        color = AntiqueGold,
                    )
                    Text(
                        text = strings.holdToReveal,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
