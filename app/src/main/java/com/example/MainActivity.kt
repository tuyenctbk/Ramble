package com.example

import com.example.review.InAppReviewAndShareManager

import androidx.activity.result.contract.ActivityResultContracts
import com.example.update.InAppUpdateController
import com.example.update.InAppUpdateHost

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.firebase.configureAppCheck
import com.example.ui.RambleApp
import com.example.ui.RambleViewModel
import com.example.ui.components.RambleSplashOverlay
import com.example.ui.theme.RambleTheme

sealed interface IncomingAppEvent {
    data class SharedAudio(val uri: Uri, val token: Long = System.nanoTime()) : IncomingAppEvent
    data class SharedText(
        val text: String,
        val subject: String? = null,
        val token: Long = System.nanoTime()
    ) : IncomingAppEvent
    data class OpenTasksInbox(val token: Long = System.nanoTime()) : IncomingAppEvent
    data class OpenDailyDigest(val token: Long = System.nanoTime()) : IncomingAppEvent
    data class OpenMorningPlan(val token: Long = System.nanoTime()) : IncomingAppEvent
    data class OpenTypeNote(val token: Long = System.nanoTime()) : IncomingAppEvent
}

class MainActivity : ComponentActivity() {
    private lateinit var inAppReviewAndShareManager: InAppReviewAndShareManager

    private lateinit var inAppUpdateController: InAppUpdateController

    private val inAppUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        inAppUpdateController.handleActivityResult(result.resultCode)
    }


    private var quickRecordTrigger by mutableIntStateOf(0)
    private var incomingEvent by mutableStateOf<IncomingAppEvent?>(null)
    private var showSplash by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        inAppReviewAndShareManager = InAppReviewAndShareManager(this).also {
            it.recordAppLaunch()
        }
        inAppUpdateController = InAppUpdateController(this).also {
            it.attach(inAppUpdateLauncher)
        }
        inAppUpdateController.checkForUpdates(manual = false, autoLaunchFlow = true)
        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
            showSplash = quickRecordTrigger == 0 && incomingEvent == null
        }

        setContent {
            InAppUpdateHost(controller = inAppUpdateController) {

            val viewModel: RambleViewModel = viewModel()
            val screenState by viewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(screenState.quotaState.biometricLockEnabled) {
                if (screenState.quotaState.biometricLockEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            RambleTheme(
                themeMode = screenState.quotaState.themeMode,
                textSizeScale = screenState.quotaState.textSizeScale
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    RambleApp(
                        viewModel = viewModel,
                        quickRecordTrigger = quickRecordTrigger,
                        onQuickRecordConsumed = { quickRecordTrigger = 0 },
                        incomingEvent = incomingEvent,
                        onIncomingEventConsumed = { incomingEvent = null }
                    )
                    RambleSplashOverlay(
                        visible = showSplash,
                        onFinished = { showSplash = false }
                    )
                }
            }
        
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        showSplash = false
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            ACTION_QUICK_RECORD -> {
                quickRecordTrigger++
            }
            ACTION_OPEN_TASKS -> {
                incomingEvent = IncomingAppEvent.OpenTasksInbox()
            }
            ACTION_OPEN_DIGEST -> {
                incomingEvent = IncomingAppEvent.OpenDailyDigest()
            }
            ACTION_MORNING_PLAN -> {
                incomingEvent = IncomingAppEvent.OpenMorningPlan()
            }
            ACTION_TYPE_NOTE -> {
                incomingEvent = IncomingAppEvent.OpenTypeNote()
            }
            Intent.ACTION_SEND -> {
                val mimeType = intent.type.orEmpty()
                when {
                    mimeType.startsWith("audio/") -> {
                        val streamUri = IntentCompat.getParcelableExtra(
                            intent,
                            Intent.EXTRA_STREAM,
                            Uri::class.java
                        )
                        if (streamUri != null) {
                            incomingEvent = IncomingAppEvent.SharedAudio(streamUri)
                        }
                    }
                    mimeType == "text/plain" -> {
                        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                        if (sharedText.isNotBlank()) {
                            incomingEvent = IncomingAppEvent.SharedText(sharedText, subject)
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_QUICK_RECORD = "com.soloprono.rambleaction.action.QUICK_RECORD"
        const val ACTION_OPEN_TASKS = "com.soloprono.rambleaction.action.OPEN_TASKS"
        const val ACTION_OPEN_DIGEST = "com.soloprono.rambleaction.action.OPEN_DIGEST"
        const val ACTION_MORNING_PLAN = "com.soloprono.rambleaction.action.MORNING_PLAN"
        const val ACTION_TYPE_NOTE = "com.soloprono.rambleaction.action.TYPE_NOTE"
    }

    override fun onStart() {
        super.onStart()
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onStart()
    }

    override fun onResume() {
        super.onResume()
        if (::inAppUpdateController.isInitialized) inAppUpdateController.resumeStalledUpdateIfNeeded()
    }

    override fun onStop() {
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        if (::inAppUpdateController.isInitialized) inAppUpdateController.onDestroy()
        super.onDestroy()
    }
}
