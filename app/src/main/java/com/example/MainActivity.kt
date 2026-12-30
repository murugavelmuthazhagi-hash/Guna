package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.signOut
import com.example.core.configureAppCheck
import com.example.data.AssistantMode
import com.example.data.CocoAiRepository
import com.example.data.FirestoreRepository
import com.example.data.SettingsRepository
import com.example.data.UiState
import com.example.ui.CocoRoute
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageCreatorScreen
import com.example.ui.screens.PlannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.CocoAiTheme
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.HistoryViewModel
import com.example.ui.viewmodel.ImageCreatorViewModel
import com.example.ui.viewmodel.PlannerViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.voice.VoiceSpeechManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory: configure App Check with launch intent before setContent, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val settingsRepository = remember(context) { SettingsRepository(context.applicationContext) }
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.provideFactory(settingsRepository)
            )
            val preferences by settingsViewModel.preferences.collectAsStateWithLifecycle()

            CocoAiTheme(themeMode = preferences.themeMode) {
                CocoAppRoot(
                    settingsViewModel = settingsViewModel
                )
            }
        }
    }
}

@Composable
private fun CocoAppRoot(
    settingsViewModel: SettingsViewModel
) {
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
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedCocoApp(
                uid = uid,
                userName = user.displayName.orEmpty(),
                userEmail = user.email.orEmpty(),
                settingsViewModel = settingsViewModel
            )
        }
    }
}

private data class NavTabItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
    val route: CocoRoute
)

@Composable
private fun AuthenticatedCocoApp(
    uid: String,
    userName: String,
    userEmail: String,
    settingsViewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val aiRepository = remember { CocoAiRepository() }
    val firestoreRepository = remember(context, uid) { FirestoreRepository(context.applicationContext) }
    val speechManager = remember(context, uid) { VoiceSpeechManager(context.applicationContext) }

    DisposableEffect(speechManager) {
        onDispose { speechManager.release() }
    }

    val chatViewModel: ChatViewModel = viewModel(
        key = "chat_$uid",
        factory = ChatViewModel.provideFactory(aiRepository, firestoreRepository)
    )
    val voiceChatViewModel: ChatViewModel = viewModel(
        key = "voice_chat_$uid",
        factory = ChatViewModel.provideFactory(aiRepository, firestoreRepository)
    )
    val imageCreatorViewModel: ImageCreatorViewModel = viewModel(
        key = "image_$uid",
        factory = ImageCreatorViewModel.provideFactory(aiRepository)
    )
    val plannerViewModel: PlannerViewModel = viewModel(
        key = "planner_$uid",
        factory = PlannerViewModel.provideFactory(firestoreRepository)
    )
    val historyViewModel: HistoryViewModel = viewModel(
        key = "history_$uid",
        factory = HistoryViewModel.provideFactory(firestoreRepository)
    )

    val prefs by settingsViewModel.preferences.collectAsStateWithLifecycle()
    val tasksState by plannerViewModel.tasksState.collectAsStateWithLifecycle()
    val historyState by historyViewModel.conversationsState.collectAsStateWithLifecycle()

    var currentRoute by remember { mutableStateOf<CocoRoute>(CocoRoute.Home) }
    var pendingQuickPrompt by remember { mutableStateOf<String?>(null) }

    val showToast: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val navigateToChat: (AssistantMode, String, String?) -> Unit = { mode, subject, convId ->
        chatViewModel.openSession(mode, subject, convId)
        currentRoute = CocoRoute.Chat(mode, subject, convId)
    }

    val navigateToVoice: () -> Unit = {
        if (voiceChatViewModel.uiState.value.mode != AssistantMode.VOICE) {
            voiceChatViewModel.startNewSession(AssistantMode.VOICE, "Voice")
        }
        currentRoute = CocoRoute.Voice
    }

    val tabs = listOf(
        NavTabItem("Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home", CocoRoute.Home),
        NavTabItem("Chat", Icons.AutoMirrored.Rounded.Chat, Icons.AutoMirrored.Outlined.Chat, "nav_chat", CocoRoute.Chat()),
        NavTabItem("Planner", Icons.AutoMirrored.Rounded.EventNote, Icons.AutoMirrored.Outlined.EventNote, "nav_planner", CocoRoute.Planner),
        NavTabItem("History", Icons.Rounded.History, Icons.Outlined.History, "nav_history", CocoRoute.History),
        NavTabItem("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings", CocoRoute.Settings)
    )

    val showBottomBar = currentRoute is CocoRoute.Home ||
        currentRoute is CocoRoute.Planner ||
        currentRoute is CocoRoute.History ||
        currentRoute is CocoRoute.Settings

    val isTabSelected: (NavTabItem) -> Boolean = { tab ->
        when {
            tab.route is CocoRoute.Home -> currentRoute is CocoRoute.Home
            tab.route is CocoRoute.Chat -> currentRoute is CocoRoute.Chat
            tab.route is CocoRoute.Planner -> currentRoute is CocoRoute.Planner
            tab.route is CocoRoute.History -> currentRoute is CocoRoute.History
            tab.route is CocoRoute.Settings -> currentRoute is CocoRoute.Settings
            else -> false
        }
    }

    val onTabClick: (NavTabItem) -> Unit = { tab ->
        if (tab.route is CocoRoute.Chat) {
            navigateToChat(AssistantMode.CHAT, "General", null)
        } else {
            currentRoute = tab.route
        }
    }

    val tasksList = (tasksState as? UiState.Success)?.data.orEmpty()
    val pendingTasks = tasksList.filter { !it.completed }
    val conversationsList = (historyState as? UiState.Success)?.data.orEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail && showBottomBar) {
                    Surface(
                        tonalElevation = 3.dp,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            tabs.forEach { tab ->
                                val selected = isTabSelected(tab)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { onTabClick(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        tabs.forEach { tab ->
                            val selected = isTabSelected(tab)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { onTabClick(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("${tab.testTag}_rail")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = currentRoute,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(180)) togetherWith
                                fadeOut(animationSpec = tween(150))
                        },
                        label = "route_transition"
                    ) { route ->
                        when (route) {
                            is CocoRoute.Home -> {
                                HomeScreen(
                                    userName = userName,
                                    pendingTaskCount = pendingTasks.size,
                                    nextTask = pendingTasks.firstOrNull(),
                                    recentConversation = conversationsList.firstOrNull(),
                                    conversationCount = conversationsList.size,
                                    onOpenChat = navigateToChat,
                                    onOpenVoice = navigateToVoice,
                                    onOpenImageCreator = { currentRoute = CocoRoute.ImageCreator },
                                    onOpenPlanner = { currentRoute = CocoRoute.Planner },
                                    onOpenHistory = { currentRoute = CocoRoute.History },
                                    onOpenSettings = { currentRoute = CocoRoute.Settings },
                                    onQuickPrompt = { prompt ->
                                        pendingQuickPrompt = prompt
                                        navigateToChat(AssistantMode.CHAT, "General", null)
                                    }
                                )
                            }
                            is CocoRoute.Chat -> {
                                ChatScreen(
                                    viewModel = chatViewModel,
                                    language = prefs.language,
                                    responseStyle = prefs.responseStyle,
                                    onBack = { currentRoute = CocoRoute.Home },
                                    onOpenVoice = navigateToVoice,
                                    onSpeakText = { text ->
                                        speechManager.speak(text, prefs.language)
                                    },
                                    onToastMessage = showToast,
                                    pendingInitialPrompt = pendingQuickPrompt,
                                    onInitialPromptConsumed = { pendingQuickPrompt = null }
                                )
                            }
                            is CocoRoute.Voice -> {
                                VoiceAssistantScreen(
                                    viewModel = voiceChatViewModel,
                                    speechManager = speechManager,
                                    language = prefs.language,
                                    responseStyle = prefs.responseStyle,
                                    autoSpeak = prefs.autoSpeakVoice,
                                    onToggleAutoSpeak = { enabled ->
                                        settingsViewModel.setAutoSpeakVoice(enabled)
                                    },
                                    onBack = { currentRoute = CocoRoute.Home }
                                )
                            }
                            is CocoRoute.ImageCreator -> {
                                ImageCreatorScreen(
                                    viewModel = imageCreatorViewModel,
                                    onBack = { currentRoute = CocoRoute.Home },
                                    onToastMessage = showToast
                                )
                            }
                            is CocoRoute.Planner -> {
                                PlannerScreen(
                                    viewModel = plannerViewModel,
                                    onBack = if (useRail) null else ({ currentRoute = CocoRoute.Home }),
                                    onToastMessage = showToast
                                )
                            }
                            is CocoRoute.History -> {
                                HistoryScreen(
                                    viewModel = historyViewModel,
                                    onBack = if (useRail) null else ({ currentRoute = CocoRoute.Home }),
                                    onOpenConversation = { conv ->
                                        navigateToChat(conv.assistantMode, conv.subject, conv.id)
                                    },
                                    onStartNewChat = {
                                        navigateToChat(AssistantMode.CHAT, "General", null)
                                    },
                                    onToastMessage = showToast
                                )
                            }
                            is CocoRoute.Settings -> {
                                SettingsScreen(
                                    viewModel = settingsViewModel,
                                    userName = userName,
                                    userEmail = userEmail,
                                    onBack = if (useRail) null else ({ currentRoute = CocoRoute.Home }),
                                    onSignOut = {
                                        speechManager.release()
                                        signOut(credentialManager, scope)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
