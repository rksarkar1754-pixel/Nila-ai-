package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.PermissionType
import com.example.ui.screens.MainAssistantScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.NilaTheme
import com.example.util.PermissionHelper
import com.example.viewmodel.AssistantViewModel

private enum class NilaRoute {
    HOME,
    SETTINGS
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before rendering UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val viewModel: AssistantViewModel = viewModel()
            val config by viewModel.config.collectAsStateWithLifecycle()
            val status by viewModel.status.collectAsStateWithLifecycle()
            val livePartialSpeech by viewModel.livePartialSpeech.collectAsStateWithLifecycle()
            val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
            val isMicMuted by viewModel.isMicMuted.collectAsStateWithLifecycle()
            val transcript by viewModel.transcript.collectAsStateWithLifecycle()
            val rawLogs by viewModel.rawLogs.collectAsStateWithLifecycle()
            val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
            val permissions by viewModel.permissions.collectAsStateWithLifecycle()

            var currentRoute by rememberSaveable { mutableStateOf(NilaRoute.HOME) }

            androidx.compose.runtime.LaunchedEffect(intent) {
                if (intent?.getBooleanExtra("trigger_listen", false) == true) {
                    intent.removeExtra("trigger_listen")
                    currentRoute = NilaRoute.HOME
                    viewModel.startListeningSession()
                }
            }

            val runtimePermissionsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                viewModel.refreshPermissions()
            }

            val safDocumentLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    viewModel.setOptionalDocumentUri(uri.toString())
                }
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.refreshPermissions()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            fun handlePermissionRequest(type: PermissionType) {
                when (type) {
                    PermissionType.MICROPHONE,
                    PermissionType.PHONE,
                    PermissionType.POST_NOTIFICATIONS -> {
                        runtimePermissionsLauncher.launch(PermissionHelper.runtimePermissionsToRequest())
                    }
                    PermissionType.ACCESSIBILITY -> PermissionHelper.openAccessibilitySettings(this)
                    PermissionType.NOTIFICATION_ACCESS -> PermissionHelper.openNotificationListenerSettings(this)
                    PermissionType.BATTERY_OPTIMIZATION -> PermissionHelper.openBatteryOptimizationSettings(this)
                    PermissionType.OVERLAY -> PermissionHelper.openOverlaySettings(this)
                    PermissionType.OPTIONAL_FILE_PICKER -> safDocumentLauncher.launch(arrayOf("*/*"))
                }
            }

            NilaTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = DeepNavyBg
                ) {
                    AnimatedContent(
                        targetState = currentRoute,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "nila_route_transition"
                    ) { route ->
                        when (route) {
                            NilaRoute.HOME -> {
                                MainAssistantScreen(
                                    config = config,
                                    status = status,
                                    livePartialSpeech = livePartialSpeech,
                                    audioLevel = audioLevel,
                                    isMicMuted = isMicMuted,
                                    transcript = transcript,
                                    rawLogs = rawLogs,
                                    pendingConfirmation = pendingConfirmation,
                                    onOpenSettings = { currentRoute = NilaRoute.SETTINGS },
                                    onToggleMainAction = { viewModel.toggleListeningSession() },
                                    onToggleMicMute = { viewModel.toggleMuteMic() },
                                    onClearTranscript = { viewModel.clearTranscript() },
                                    onSubmitTextCommand = { viewModel.submitTextCommand(it) },
                                    onConfirmPendingAction = { viewModel.confirmPendingAction() },
                                    onDismissPendingAction = { viewModel.dismissPendingAction() },
                                    onOpenPermissionSetup = { perm -> handlePermissionRequest(perm) }
                                )
                            }
                            NilaRoute.SETTINGS -> {
                                SettingsScreen(
                                    initialConfig = config,
                                    permissions = permissions,
                                    rawLogs = rawLogs,
                                    onSave = { updated ->
                                        viewModel.saveSettings(updated)
                                        currentRoute = NilaRoute.HOME
                                    },
                                    onCancel = { currentRoute = NilaRoute.HOME },
                                    onRequestAllPermissions = {
                                        runtimePermissionsLauncher.launch(
                                            PermissionHelper.runtimePermissionsToRequest()
                                        )
                                    },
                                    onRequestPermission = { perm -> handlePermissionRequest(perm) },
                                    onClearLogs = { viewModel.clearRawLogs() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
