package com.klearjournal.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.klearjournal.core.ui.theme.KlearJournalTheme
import com.klearjournal.feature.calendar.CalendarScreen
import com.klearjournal.feature.calendar.CalendarViewModel
import com.klearjournal.feature.editor.EditorScreen
import com.klearjournal.feature.editor.EditorViewModel
import com.klearjournal.feature.editor.ReaderScreen
import com.klearjournal.feature.settings.SettingsScreen
import com.klearjournal.feature.settings.SettingsViewModel
import com.klearjournal.feature.timeline.TimelineScreen
import com.klearjournal.feature.timeline.TimelineViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

private enum class JournalDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    TIMELINE("timeline", "Journal", Icons.Filled.Book),
    CALENDAR("calendar", "Calendar", Icons.Filled.CalendarMonth),
    SETTINGS("settings", "Settings", Icons.Filled.Settings),
}

class MainActivity : FragmentActivity() {

    private val sharedPhotoUris = MutableStateFlow<List<Uri>>(emptyList())
    private val openNewTodayTrigger = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)

        val container = (application as KlearJournalApp).container

        setContent {
            KlearJournalTheme {
                KlearJournalRoot(
                    activity = this,
                    container = container,
                    sharedUrisFlow = sharedPhotoUris,
                    openNewTodayFlow = openNewTodayTrigger,
                    onConsumeSharedUris = { sharedPhotoUris.value = emptyList() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == JournalWidgetProvider.ACTION_WIDGET_WRITE_TODAY) {
            openNewTodayTrigger.value += 1
            return
        }
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                }
            }
            else -> emptyList()
        }
        if (uris.isNotEmpty()) {
            sharedPhotoUris.value = uris
        }
    }
}

@Composable
private fun KlearJournalRoot(
    activity: FragmentActivity,
    container: JournalContainer,
    sharedUrisFlow: MutableStateFlow<List<Uri>>,
    openNewTodayFlow: MutableStateFlow<Int>,
    onConsumeSharedUris: () -> Unit,
) {
    val lockEnabled by container.repository.biometricLockEnabled.collectAsStateWithLifecycle(initialValue = false)
    var isUnlocked by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, lockEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && lockEnabled) {
                isUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun authenticate() {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(activity).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            isUnlocked = true
            return
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    isUnlocked = true
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock KlearJournal")
                .setSubtitle("Verify your identity to read your journal")
                .setAllowedAuthenticators(authenticators)
                .build(),
        )
    }

    if (lockEnabled && !isUnlocked) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text("KlearJournal is Locked", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = ::authenticate) {
                Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Unlock")
            }
        }
        return
    }

    val timelineViewModel: TimelineViewModel = viewModel(factory = TimelineViewModel.factory(container.repository))
    val calendarViewModel: CalendarViewModel = viewModel(factory = CalendarViewModel.factory(container.repository))
    val editorViewModel: EditorViewModel = viewModel(factory = EditorViewModel.factory(container.repository))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container.repository))

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = JournalDestination.entries.any { it.route == currentRoute }

    val incomingShared by sharedUrisFlow.collectAsStateWithLifecycle()
    val widgetTrigger by openNewTodayFlow.collectAsStateWithLifecycle()
    var pendingEditorUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pendingEditorPrompt by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(incomingShared) {
        if (incomingShared.isNotEmpty()) {
            pendingEditorUris = incomingShared
            pendingEditorPrompt = null
            onConsumeSharedUris()
            val today = LocalDate.now().toEpochDay()
            navController.navigate("editor/-1/$today")
        }
    }

    LaunchedEffect(widgetTrigger) {
        if (widgetTrigger > 0) {
            pendingEditorUris = emptyList()
            pendingEditorPrompt = null
            val today = LocalDate.now().toEpochDay()
            navController.navigate("editor/-1/$today")
        }
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    JournalDestination.entries.forEach { dest ->
                        NavigationBarItem(
                            selected = currentRoute == dest.route,
                            onClick = {
                                if (currentRoute != dest.route) {
                                    navController.navigate(dest.route) {
                                        popUpTo(JournalDestination.TIMELINE.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = JournalDestination.TIMELINE.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(JournalDestination.TIMELINE.route) {
                TimelineScreen(
                    viewModel = timelineViewModel,
                    onCreateEntry = { epochDay, prompt ->
                        pendingEditorUris = emptyList()
                        pendingEditorPrompt = prompt
                        navController.navigate("editor/-1/$epochDay")
                    },
                    onOpenEntry = { entryId ->
                        navController.navigate("reader/$entryId")
                    },
                )
            }
            composable(JournalDestination.CALENDAR.route) {
                CalendarScreen(
                    viewModel = calendarViewModel,
                    onCreateEntry = { epochDay ->
                        pendingEditorUris = emptyList()
                        pendingEditorPrompt = null
                        navController.navigate("editor/-1/$epochDay")
                    },
                    onOpenEntry = { entryId ->
                        navController.navigate("reader/$entryId")
                    },
                )
            }
            composable(JournalDestination.SETTINGS.route) {
                SettingsScreen(viewModel = settingsViewModel)
            }
            composable(
                route = "reader/{entryId}",
                arguments = listOf(navArgument("entryId") { type = NavType.LongType }),
            ) { entry ->
                val entryId = entry.arguments?.getLong("entryId") ?: return@composable
                ReaderScreen(
                    entryId = entryId,
                    viewModel = editorViewModel,
                    onEdit = {
                        pendingEditorUris = emptyList()
                        pendingEditorPrompt = null
                        navController.navigate("editor/$entryId/${LocalDate.now().toEpochDay()}")
                    },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = "editor/{entryId}/{epochDay}",
                arguments = listOf(
                    navArgument("entryId") { type = NavType.LongType },
                    navArgument("epochDay") { type = NavType.LongType },
                ),
            ) { entry ->
                val rawId = entry.arguments?.getLong("entryId") ?: -1L
                val epochDay = entry.arguments?.getLong("epochDay") ?: LocalDate.now().toEpochDay()
                EditorScreen(
                    entryId = rawId.takeIf { it > 0L },
                    initialEpochDay = epochDay,
                    initialSharedUris = pendingEditorUris,
                    initialPrompt = pendingEditorPrompt,
                    viewModel = editorViewModel,
                    onBack = {
                        pendingEditorUris = emptyList()
                        pendingEditorPrompt = null
                        navController.popBackStack()
                    },
                )
            }
        }
    }
}
