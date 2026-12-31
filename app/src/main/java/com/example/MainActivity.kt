package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.signOut
import com.example.core.i18n.stringsFor
import com.example.data.model.RoomStatus
import com.example.data.repository.MafiaRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.GameTableScreen
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RolesEncyclopediaScreen
import com.example.ui.screens.SalonHomeScreen
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.MafiyaTheme
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SalonSurface
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.RoomViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private const val ROUTE_HOME = "home"
private const val ROUTE_ROOM = "room/{roomId}"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MafiyaTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
private fun AppNavigation() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedApp(
                currentUserId = user.uid,
                initialDisplayName = user.displayName ?: "Oyunçu",
            )
        }
    }
}

@Composable
private fun AuthenticatedApp(
    currentUserId: String,
    initialDisplayName: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val mainVm: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                MainViewModel(MafiaRepository(db), currentUserId, initialDisplayName)
            }
        },
    )

    val profileState by mainVm.profileState.collectAsStateWithLifecycle()
    val publicRoomsState by mainVm.publicRoomsState.collectAsStateWithLifecycle()
    val myRoomsState by mainVm.myRoomsState.collectAsStateWithLifecycle()
    val busy by mainVm.busy.collectAsStateWithLifecycle()
    val actionMessage by mainVm.actionMessage.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val lang = profile?.preferredLang ?: "az"
    val strings = stringsFor(lang)
    val myActiveRoom = (myRoomsState as? UiState.Success)?.data?.firstOrNull {
        it.statusEnum != RoomStatus.FINISHED
    }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainVm.clearMessage()
    }

    var selectedTab by remember { mutableIntStateOf(0) }

    NavHost(
        navController = navController,
        startDestination = ROUTE_HOME,
        modifier = Modifier.fillMaxSize().background(ObsidianBlack),
    ) {
        composable(ROUTE_HOME) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = ObsidianBlack,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(containerColor = SalonSurface) {
                                NavigationBarItem(
                                    selected = selectedTab == 0,
                                    onClick = { selectedTab = 0 },
                                    icon = { Icon(if (selectedTab == 0) Icons.Filled.Groups else Icons.Outlined.Groups, null) },
                                    label = { Text(strings.navSalon) },
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 1,
                                    onClick = { selectedTab = 1 },
                                    icon = { Icon(if (selectedTab == 1) Icons.Filled.Shield else Icons.Outlined.Shield, null) },
                                    label = { Text(strings.navRoles) },
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 2,
                                    onClick = { selectedTab = 2 },
                                    icon = { Icon(if (selectedTab == 2) Icons.Filled.Person else Icons.Outlined.Person, null) },
                                    label = { Text(strings.navProfile) },
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (useRail) {
                            NavigationRail(containerColor = SalonSurface) {
                                NavigationRailItem(
                                    selected = selectedTab == 0,
                                    onClick = { selectedTab = 0 },
                                    icon = { Icon(if (selectedTab == 0) Icons.Filled.Groups else Icons.Outlined.Groups, null) },
                                    label = { Text(strings.navSalon) },
                                )
                                NavigationRailItem(
                                    selected = selectedTab == 1,
                                    onClick = { selectedTab = 1 },
                                    icon = { Icon(if (selectedTab == 1) Icons.Filled.Shield else Icons.Outlined.Shield, null) },
                                    label = { Text(strings.navRoles) },
                                )
                                NavigationRailItem(
                                    selected = selectedTab == 2,
                                    onClick = { selectedTab = 2 },
                                    icon = { Icon(if (selectedTab == 2) Icons.Filled.Person else Icons.Outlined.Person, null) },
                                    label = { Text(strings.navProfile) },
                                )
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            when (selectedTab) {
                                0 -> SalonHomeScreen(
                                    strings = strings,
                                    publicRoomsState = publicRoomsState,
                                    myActiveRoom = myActiveRoom,
                                    busy = busy,
                                    onQuickMatch = {
                                        mainVm.quickMatch { roomId ->
                                            navController.navigate("room/$roomId")
                                        }
                                    },
                                    onCreateRoom = { title, vis, maxP, maniac, lover, voice, disc, night, vote ->
                                        mainVm.createRoom(
                                            title, vis, maxP, maniac, lover, voice, disc, night, vote
                                        ) { roomId ->
                                            navController.navigate("room/$roomId")
                                        }
                                    },
                                    onJoinByCode = { code ->
                                        mainVm.joinRoomByCode(code) { roomId ->
                                            navController.navigate("room/$roomId")
                                        }
                                    },
                                    onOpenRoom = { roomId ->
                                        navController.navigate("room/$roomId")
                                    },
                                )
                                1 -> RolesEncyclopediaScreen(strings = strings)
                                2 -> ProfileScreen(
                                    strings = strings,
                                    profile = profile,
                                    busy = busy,
                                    onSave = { name, avatar, l -> mainVm.updateProfile(name, avatar, l) },
                                    onSignOut = {
                                        signOut(credentialManager, scope)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        composable(
            route = ROUTE_ROOM,
            arguments = listOf(navArgument("roomId") { type = NavType.StringType }),
        ) { entry ->
            val roomId = entry.arguments?.getString("roomId") ?: return@composable
            RoomRouteHost(
                roomId = roomId,
                currentUserId = currentUserId,
                displayName = profile?.displayName ?: initialDisplayName,
                lang = lang,
                onExit = { navController.popBackStack() },
            )
        }
    }
}

@Composable
private fun RoomRouteHost(
    roomId: String,
    currentUserId: String,
    displayName: String,
    lang: String,
    onExit: () -> Unit,
) {
    val strings = stringsFor(lang)
    val roomVm: RoomViewModel = viewModel(
        key = "${currentUserId}_$roomId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                RoomViewModel(app, MafiaRepository(db), roomId, currentUserId)
            }
        },
    )

    val roomState by roomVm.roomState.collectAsStateWithLifecycle()
    val players by roomVm.playersState.collectAsStateWithLifecycle()
    val roles by roomVm.visibleRolesState.collectAsStateWithLifecycle()
    val actions by roomVm.visibleActionsState.collectAsStateWithLifecycle()
    val checks by roomVm.checksState.collectAsStateWithLifecycle()
    val messages by roomVm.messagesState.collectAsStateWithLifecycle()
    val voiceStatus by roomVm.voiceStatus.collectAsStateWithLifecycle()
    val busy by roomVm.busy.collectAsStateWithLifecycle()
    val toast by roomVm.toast.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    LaunchedEffect(toast) {
        val msg = toast ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        roomVm.clearToast()
    }

    Scaffold(
        containerColor = ObsidianBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { _ ->
        when (val state = roomState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AntiqueGold)
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(text = state.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is UiState.Success -> {
                val room = state.data
                if (room == null) {
                    LaunchedEffect(Unit) { onExit() }
                } else if (room.statusEnum == RoomStatus.WAITING) {
                    LobbyScreen(
                        strings = strings,
                        room = room,
                        players = players,
                        messages = messages,
                        currentUserId = currentUserId,
                        voiceStatus = voiceStatus,
                        busy = busy,
                        onStartVoice = { roomVm.startVoiceIfPermitted() },
                        onToggleMute = { roomVm.toggleMute() },
                        onPushToTalkChange = { roomVm.setPushToTalkActive(it) },
                        onToggleSpeaker = { roomVm.toggleSpeaker() },
                        onToggleReady = { roomVm.toggleReady(it) },
                        onUpdateSettings = roomVm::updateSettings,
                        onStartGame = { roomVm.startGame() },
                        onSendMessage = { txt, ch -> roomVm.sendChatMessage(displayName, txt, ch) },
                        onLeave = { roomVm.leaveRoom(onExit) },
                        onCopied = { msg -> snackbarScope.launch { snackbarHostState.showSnackbar(msg) } },
                    )
                } else {
                    GameTableScreen(
                        strings = strings,
                        room = room,
                        players = players,
                        visibleRoles = roles,
                        visibleActions = actions,
                        checks = checks,
                        messages = messages,
                        currentUserId = currentUserId,
                        voiceStatus = voiceStatus,
                        busy = busy,
                        onStartVoice = { roomVm.startVoiceIfPermitted() },
                        onToggleMute = { roomVm.toggleMute() },
                        onPushToTalkChange = { roomVm.setPushToTalkActive(it) },
                        onToggleSpeaker = { roomVm.toggleSpeaker() },
                        onSubmitAction = { type, target -> roomVm.submitAction(type, target) },
                        onAdvancePhase = { roomVm.advancePhase(lang) },
                        onSendMessage = { txt, ch -> roomVm.sendChatMessage(displayName, txt, ch) },
                        onExitToHome = { onExit() },
                    )
                }
            }
        }
    }
}
