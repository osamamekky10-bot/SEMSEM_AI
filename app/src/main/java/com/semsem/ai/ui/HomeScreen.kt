package com.semsem.ai.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.semsem.ai.ChatViewModel
import com.semsem.ai.R
import com.semsem.ai.VoiceController
import com.semsem.ai.data.ActionRunner
import com.semsem.ai.data.ChatMessage
import com.semsem.ai.data.Sender

@Composable
fun HomeScreen(
    state: ChatViewModel.UiState,
    voiceStatus: VoiceController.VoiceStatus,
    backgroundEnabled: Boolean,
    onInputChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onMic: () -> Unit,
    onCancelListening: () -> Unit,
    onRetry: () -> Unit,
    onSpeak: (String) -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onToggleVoice: () -> Unit,
    onToggleBackground: (Boolean) -> Unit,
    onClear: () -> Unit,
    onDismissBanner: () -> Unit,
    onRefreshConnection: () -> Unit
) {
    var showSettings by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val rowCount = state.messages.size
    val lastLength = state.messages.lastOrNull()?.text?.length ?: 0

    LaunchedEffect(rowCount, lastLength) {
        if (rowCount > 0) {
            runCatching { listState.scrollToItem(rowCount - 1) }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Brand.NavySoft, Brand.NavyDeep)))
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Header(online = !state.offline, onOpenSettings = { showSettings = true })

            if (state.offline) {
                NoticeBar(
                    text = "مفيش إنترنت. الردود مش هتشتغل دلوقتي.",
                    icon = { Icon(painterResource(R.drawable.ic_wifi_off), null, tint = Brand.Danger, modifier = Modifier.size(18.dp)) },
                    trailing = {
                        IconButton(onClick = onRefreshConnection, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Filled.Refresh, "اتأكد من النت", tint = Brand.Muted, modifier = Modifier.size(17.dp))
                        }
                    }
                )
            }

            state.banner?.let { message ->
                NoticeBar(
                    text = message,
                    icon = { Icon(Icons.Filled.Warning, null, tint = Brand.Danger, modifier = Modifier.size(18.dp)) },
                    trailing = {
                        IconButton(onClick = onDismissBanner, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Filled.Close, "إغلاق", tint = Brand.Muted, modifier = Modifier.size(17.dp))
                        }
                    }
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.messages.isEmpty()) {
                    item { EmptyState(onSuggestion = onSend) }
                }
                items(state.messages, key = { it.id }) { message ->
                    MessageBubble(message = message, onSpeak = onSpeak, onRetry = onRetry)
                }
            }

            InputBar(
                input = state.input,
                sending = state.sending,
                listening = state.listening,
                onInputChange = onInputChange,
                onSend = { onSend(state.input) },
                onMic = onMic
            )
        }

        if (state.listening) {
            ListeningOverlay(partial = state.partial, onCancel = onCancelListening)
        }

        state.pendingAction?.let { action ->
            AlertDialog(
                onDismissRequest = onCancelAction,
                containerColor = Brand.Surface,
                titleContentColor = Brand.Text,
                textContentColor = Brand.Muted,
                title = { Text("تأكيد التنفيذ", fontWeight = FontWeight.Bold) },
                text = { Text(ActionRunner.describe(action)) },
                confirmButton = {
                    TextButton(onClick = onConfirmAction) { Text("موافق", color = Brand.Primary, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = onCancelAction) { Text("إلغاء", color = Brand.Muted) }
                }
            )
        }

        if (showSettings) {
            SettingsSheet(
                voiceEnabled = state.voiceEnabled,
                voiceStatus = voiceStatus,
                backgroundEnabled = backgroundEnabled,
                onToggleVoice = onToggleVoice,
                onToggleBackground = onToggleBackground,
                onClear = onClear,
                onDismiss = { showSettings = false }
            )
        }
    }
}

@Composable
private fun Header(online: Boolean, onOpenSettings: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = RoundedCornerShape(14.dp), color = Brand.Surface, modifier = Modifier.size(44.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(38.dp)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("SEMSEM AI", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).background(if (online) Brand.Mint else Brand.Danger, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(if (online) "متصل" else "مفيش نت", color = Brand.Muted, fontSize = 12.sp)
            }
        }
        IconButton(onClick = onOpenSettings) {
            Icon(Icons.Filled.Settings, "الإعدادات", tint = Brand.Muted)
        }
    }
}

@Composable
private fun NoticeBar(text: String, icon: @Composable () -> Unit, trailing: @Composable () -> Unit) {
    Surface(
        color = Brand.SurfaceHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.width(10.dp))
            Text(text, color = Brand.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
            trailing()
        }
    }
}

@Composable
private fun EmptyState(onSuggestion: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(shape = RoundedCornerShape(26.dp), color = Brand.SurfaceHigh, modifier = Modifier.size(84.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_spark), null, tint = Brand.Mint, modifier = Modifier.size(38.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("أهلاً يا أسامة", color = Brand.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(
            "أنا سمسم، مساعدك الشخصي. اسألني أي حاجة أو دوس على الميكروفون واتكلم.",
            color = Brand.Muted,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp, start = 18.dp, end = 18.dp)
        )
        Spacer(Modifier.height(18.dp))
        SuggestionRow("افتح يوتيوب", Icons.Filled.PlayArrow, onSuggestion)
        SuggestionRow("إيه الأخبار النهارده؟", Icons.Filled.Info, onSuggestion)
        SuggestionRow("مين أنت؟", Icons.Filled.Person, onSuggestion)
    }
}

@Composable
private fun SuggestionRow(label: String, icon: ImageVector, onSuggestion: (String) -> Unit) {
    Surface(
        color = Brand.Surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .clickable { onSuggestion(label) }
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Brand.Primary, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(10.dp))
            Text(label, color = Brand.Text, fontSize = 14.sp)
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, onSpeak: (String) -> Unit, onRetry: () -> Unit) {
    val isUser = message.sender == Sender.USER
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(horizontalAlignment = if (isUser) Alignment.End else Alignment.Start) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = if (isUser) 18.dp else 6.dp,
                    bottomEnd = if (isUser) 6.dp else 18.dp
                ),
                color = when {
                    isUser -> Brand.Primary
                    message.isError -> Color(0xFF3A1F2B)
                    else -> Brand.Surface
                },
                modifier = Modifier.widthIn(max = 300.dp)
            ) {
                if (message.streaming && message.text.isEmpty()) {
                    TypingDots()
                } else {
                    Text(
                        text = if (message.streaming) message.text + " ▍" else message.text,
                        color = if (isUser) Brand.OnPrimary else Brand.Text,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
            if (!isUser && !message.streaming) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (message.isError) {
                        TextButton(onClick = onRetry) {
                            Icon(Icons.Filled.Refresh, null, tint = Brand.Primary, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("جرّب تاني", color = Brand.Primary, fontSize = 12.sp)
                        }
                    } else {
                        IconButton(onClick = { onSpeak(message.text) }, modifier = Modifier.size(30.dp)) {
                            Icon(painterResource(R.drawable.ic_volume), "اسمع الرد", tint = Brand.Muted, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TypingDots() {
    val transition = rememberInfiniteTransition(label = "typing")
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.2f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 550, delayMillis = index * 170),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot$index"
            )
            Box(Modifier.size(7.dp).background(Brand.Primary.copy(alpha = alpha), CircleShape))
        }
    }
}

@Composable
private fun InputBar(
    input: String,
    sending: Boolean,
    listening: Boolean,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onMic: () -> Unit
) {
    val canSend = input.isNotBlank() && !sending
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = RoundedCornerShape(24.dp), color = Brand.Surface, modifier = Modifier.weight(1f)) {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMic, enabled = !listening, modifier = Modifier.size(40.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_mic),
                        "اتكلم",
                        tint = if (listening) Brand.Muted else Brand.Primary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                BasicTextField(
                    value = input,
                    onValueChange = onInputChange,
                    textStyle = TextStyle(color = Brand.Text, fontSize = 15.sp),
                    cursorBrush = SolidColor(Brand.Primary),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (input.isEmpty()) {
                                Text("اكتب أو اتكلم...", color = Brand.Muted, fontSize = 15.sp)
                            }
                            inner()
                        }
                    }
                )
                Spacer(Modifier.width(6.dp))
            }
        }
        Spacer(Modifier.width(8.dp))
        Surface(shape = CircleShape, color = if (canSend) Brand.Primary else Brand.SurfaceHigh, modifier = Modifier.size(48.dp)) {
            IconButton(onClick = { if (canSend) onSend() }, enabled = canSend) {
                Icon(
                    painterResource(R.drawable.ic_send),
                    "ابعت",
                    tint = if (canSend) Brand.OnPrimary else Brand.Muted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ListeningOverlay(partial: String, onCancel: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "listening")
    val pulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse"
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF20B1020))
            .clickable(onClick = onCancel),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size((150 * pulse).dp)
                        .background(Brand.Primary.copy(alpha = 0.16f), CircleShape)
                )
                Surface(shape = CircleShape, color = Brand.PrimaryDeep, modifier = Modifier.size(96.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_mic), null, tint = Color.White, modifier = Modifier.size(42.dp))
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("بسمعك...", color = Brand.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                partial.ifBlank { "اتكلم براحتك، وأول ما تسكت هبعت الرسالة لوحدي" },
                color = Brand.Muted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, start = 32.dp, end = 32.dp)
            )
            Spacer(Modifier.height(22.dp))
            TextButton(onClick = onCancel) { Text("إلغاء", color = Brand.Danger, fontWeight = FontWeight.Bold) }
        }
    }
}
