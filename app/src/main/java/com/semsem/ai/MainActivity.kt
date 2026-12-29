package com.semsem.ai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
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

    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startListening()
            else viewModel.onVoiceError("من غير إذن الميكروفون ماقدرش أسمعك.")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        voice = VoiceController(this)

        setContent {
            SemsemTheme {
                val state by viewModel.state.collectAsState()
                var voiceStatus by remember { mutableStateOf(VoiceController.VoiceStatus.Loading) }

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

                HomeScreen(
                    state = state,
                    voiceStatus = voiceStatus,
                    onInputChange = viewModel::onInputChange,
                    onSend = viewModel::send,
                    onMic = { onMicPressed() },
                    onCancelListening = { stopListening() },
                    onRetry = viewModel::retryLast,
                    onSpeak = viewModel::speakAgain,
                    onConfirmAction = { viewModel.confirmAction(this@MainActivity) },
                    onCancelAction = viewModel::dismissAction,
                    onToggleVoice = viewModel::toggleVoice,
                    onClear = viewModel::clearConversation,
                    onDismissBanner = viewModel::dismissBanner,
                    onRefreshConnection = viewModel::refreshConnection
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshConnection()
    }

    private fun onMicPressed() {
        viewModel.refreshConnection()
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startListening() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startListening() {
        if (!voice.canListen()) {
            viewModel.onVoiceError("التعرف على الصوت مش متاح على الجهاز ده.")
            return
        }
        voice.stopSpeaking()
        viewModel.setListening(true)
        voice.listen(
            onPartial = { viewModel.onPartial(it) },
            onFinal = { viewModel.onVoiceResult(it) },
            onError = { viewModel.onVoiceError(it) }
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
}
