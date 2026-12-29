package com.semsem.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.semsem.ai.ui.HomeScreen
import com.semsem.ai.ui.SemsemTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: ChatViewModel by viewModels()
    private lateinit var voice: VoiceController
    private val listenRequest = mutableStateOf(false)
    private var backgroundEnabled = mutableStateOf(false)

    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startListening()
            else viewModel.onVoiceError("من غير إذن الميكروفون ماقدرش أسمعك. تقدر تكتب بدل ما تتكلم.")
        }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startBackgroundService()
            else {
                backgroundEnabled.value = false
                viewModel.onVoiceError("من غير إذن الإشعارات ماقدرش أشغّل الوضع في الخلفية.")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        voice = VoiceController(this)
        backgroundEnabled.value = getSharedPreferences("semsem_prefs", MODE_PRIVATE)
            .getBoolean("background_enabled", false)
        listenRequest.value = intent?.getBooleanExtra(EXTRA_START_LISTENING, false) == true

        setContent {
            SemsemTheme {
                val state by viewModel.state.collectAsState()
                var voiceStatus by remember { mutableStateOf(VoiceController.VoiceStatus.Loading) }
                val listen by listenRequest
                val background by backgroundEnabled

                LaunchedEffect(Unit) {
                    viewModel.speech.collect { text -> voice.speak(text) }
                }
                LaunchedEffect(Unit) {
                    var tries = 0
                    while (voice.status() == VoiceController.VoiceStatus.Loading && tries < 25) {
                        delay(300)
                        tries++
                    }
                    voiceStatus = voice.status()
                }
                LaunchedEffect(listen) {
                    if (listen) {
                        listenRequest.value = false
                        delay(250)
                        onMicPressed(false)
                    }
                }

                HomeScreen(
                    state = state,
                    voiceStatus = voiceStatus,
                    backgroundEnabled = background,
                    onInputChange = viewModel::onInputChange,
                    onSend = viewModel::send,
                    onMic = { onMicPressed(state.listening) },
                    onCancelListening = { stopListening() },
                    onRetry = viewModel::retryLast,
                    onSpeak = { text ->
                        if (voiceStatus == VoiceController.VoiceStatus.Egyptian ||
                            voiceStatus == VoiceController.VoiceStatus.ArabicOnly
                        ) {
                            viewModel.speakAgain(text)
                        } else {
                            viewModel.onVoiceError("مفيش صوت عربي على الجهاز، فمش هقدر أقرا الرد.")
                        }
                    },
                    onConfirmAction = { viewModel.confirmAction(this@MainActivity) },
                    onCancelAction = viewModel::dismissAction,
                    onToggleVoice = viewModel::toggleVoice,
                    onToggleBackground = { enabled -> setBackground(enabled) },
                    onClear = viewModel::clearConversation,
                    onDismissBanner = viewModel::dismissBanner,
                    onRefreshConnection = viewModel::refreshConnection
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_START_LISTENING, false)) {
            listenRequest.value = true
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshConnection()
        backgroundEnabled.value = getSharedPreferences("semsem_prefs", MODE_PRIVATE)
            .getBoolean("background_enabled", false)
    }

    private fun setBackground(enabled: Boolean) {
        if (enabled) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
            startBackgroundService()
        } else {
            stopService(Intent(this, SemsemService::class.java))
            backgroundEnabled.value = false
            getSharedPreferences("semsem_prefs", MODE_PRIVATE)
                .edit().putBoolean("background_enabled", false).apply()
        }
    }

    private fun startBackgroundService() {
        try {
            ContextCompat.startForegroundService(this, Intent(this, SemsemService::class.java))
            backgroundEnabled.value = true
        } catch (t: Throwable) {
            backgroundEnabled.value = false
            viewModel.onVoiceError("مقدرتش أشغّل الوضع في الخلفية على الجهاز ده.")
        }
    }

    private fun onMicPressed(listening: Boolean) {
        if (listening) {
            stopListening()
            return
        }
        viewModel.refreshConnection()
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startListening() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startListening() {
        if (!voice.canListen()) {
            viewModel.onVoiceError("التعرف على الصوت مش متاح على الجهاز ده. تقدر تكتب بدل ما تتكلم.")
            return
        }
        voice.stopSpeaking()
        viewModel.setListening(true)
        voice.listen(
            onPartial = { viewModel.onPartial(it) },
            onFinal = { viewModel.onVoiceResult(it) },
            onError = { viewModel.onVoiceError(it) },
            onSpeechEnd = { viewModel.onPartial("بجهّز رسالتك...") }
        )
    }

    private fun stopListening() {
        voice.cancelListening()
        viewModel.setListening(false)
    }

    override fun onDestroy() {
        voice.shutdown()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_START_LISTENING = "com.semsem.ai.START_LISTENING"
    }
}
