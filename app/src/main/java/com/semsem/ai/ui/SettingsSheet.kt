package com.semsem.ai.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.semsem.ai.Permissions
import com.semsem.ai.R
import com.semsem.ai.VoiceController

private enum class Restricted { Notifications, Accessibility }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    voiceEnabled: Boolean,
    voiceStatus: VoiceController.VoiceStatus,
    backgroundEnabled: Boolean,
    onToggleVoice: () -> Unit,
    onToggleBackground: (Boolean) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var accessibilityOn by remember { mutableStateOf(Permissions.accessibilityEnabled(context)) }
    var notificationsOn by remember { mutableStateOf(Permissions.notificationAccessEnabled(context)) }
    var confirmClear by remember { mutableStateOf(false) }
    var guide by remember { mutableStateOf<Restricted?>(null) }
    var pending by remember { mutableStateOf<Restricted?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityOn = Permissions.accessibilityEnabled(context)
                notificationsOn = Permissions.notificationAccessEnabled(context)
                when (pending) {
                    Restricted.Notifications -> if (!notificationsOn) guide = Restricted.Notifications
                    Restricted.Accessibility -> if (!accessibilityOn) guide = Restricted.Accessibility
                    null -> {}
                }
                pending = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Brand.Surface,
        contentColor = Brand.Text,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Brand.Muted) }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
        ) {
            Text("الإعدادات", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Brand.Text)
            Spacer(Modifier.height(14.dp))

            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_volume), null, tint = Brand.Primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("الرد بالصوت", color = Brand.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(voiceStatusText(voiceStatus), color = Brand.Muted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = voiceEnabled,
                        onCheckedChange = { onToggleVoice() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Brand.OnPrimary,
                            checkedTrackColor = Brand.Primary,
                            uncheckedThumbColor = Brand.Muted,
                            uncheckedTrackColor = Brand.SurfaceHigh
                        )
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Notifications, null, tint = Brand.Primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("شغال في الخلفية", color = Brand.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "إشعار ثابت في شريط الإشعارات فيه زرار «اتكلم» يفتح التطبيق وبيبعت الرسالة لوحده. الميكروفون مش شغال في الخلفية.",
                            color = Brand.Muted,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = backgroundEnabled,
                        onCheckedChange = { onToggleBackground(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Brand.OnPrimary,
                            checkedTrackColor = Brand.Primary,
                            uncheckedThumbColor = Brand.Muted,
                            uncheckedTrackColor = Brand.SurfaceHigh
                        )
                    )
                }
                Text(
                    "تقدر كمان تضيف «SEMSEM AI» في أزرار التحكم السريع من شريط الإشعارات، وتدوس عليه في أي وقت.",
                    color = Brand.Muted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            Spacer(Modifier.height(10.dp))
            Text("الصلاحيات (اختيارية)", color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
            SettingsCard {
                PermissionRow(
                    icon = Icons.Filled.Lock,
                    title = "إمكانية الوصول",
                    subtitle = "مش شغالة في 1.0.1. لو شغلتها: مش بتنفّذ أي حاجة من غير موافقتك.",
                    enabled = accessibilityOn,
                    onOpen = {
                        pending = Restricted.Accessibility
                        Permissions.openAccessibilitySettings(context)
                    },
                    onHelp = { guide = Restricted.Accessibility }
                )
                HorizontalDivider(color = Brand.SurfaceHigh, modifier = Modifier.padding(vertical = 10.dp))
                PermissionRow(
                    icon = Icons.Filled.Notifications,
                    title = "قراءة الإشعارات",
                    subtitle = "التطبيق مش بيقرأ ولا بيرفع أي إشعار في النسخة دي.",
                    enabled = notificationsOn,
                    onOpen = {
                        pending = Restricted.Notifications
                        Permissions.openNotificationSettings(context)
                    },
                    onHelp = { guide = Restricted.Notifications }
                )
            }

            guide?.let { kind ->
                Spacer(Modifier.height(10.dp))
                RestrictedGuide(
                    kind = kind,
                    onOpenAppInfo = { Permissions.openAppInfo(context) },
                    onDismiss = { guide = null }
                )
            }

            Spacer(Modifier.height(10.dp))
            Text("المحادثة", color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Delete, null, tint = Brand.Danger, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("مسح المحادثة", color = Brand.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("بتمسح كل الرسائل من على الجهاز.", color = Brand.Muted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { confirmClear = true }) {
                        Text("امسح", color = Brand.Danger, fontSize = 13.sp)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("عن التطبيق", color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, null, tint = Brand.Primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("SEMSEM AI — الإصدار 1.0.2", color = Brand.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "الردود بتتولد بموديل Gemini عن طريق سيرفر خاص، ومفتاح الموديل محفوظ على السيرفر مش على الموبايل. المحادثة بتتخزن على جهازك بس.",
                            color = Brand.Muted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = Brand.SurfaceHigh)
                Spacer(Modifier.height(10.dp))
                Text("تطوير أسامة شعيب مكي", color = Brand.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("SEMSEM AI", color = Brand.Muted, fontSize = 12.sp)
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Brand.Surface,
            titleContentColor = Brand.Text,
            textContentColor = Brand.Muted,
            title = { Text("مسح المحادثة؟") },
            text = { Text("كل الرسائل هتتمسح من على الجهاز ومش هترجع تاني.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClear()
                    onDismiss()
                }) { Text("امسح", color = Brand.Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("إلغاء", color = Brand.Muted) }
            }
        )
    }
}

@Composable
private fun RestrictedGuide(kind: Restricted, onOpenAppInfo: () -> Unit, onDismiss: () -> Unit) {
    Surface(
        color = Brand.SurfaceHigh,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, null, tint = Brand.Danger, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("المفتاح مقفول من أندرويد", color = Brand.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("تمام", color = Brand.Muted, fontSize = 12.sp) }
            }
            Text(
                "ده مش عطل في التطبيق: أندرويد 13 بيمنع تشغيل الصلاحيات دي للتطبيقات اللي مش من المتجر لحد ما تسمح بنفسك.",
                color = Brand.Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
            val steps = if (kind == Restricted.Notifications) listOf(
                "دوس «معلومات التطبيق» تحت.",
                "من النقط اللي فوق على اليمين اختار «السماح بالإعدادات المقيدة».",
                "ارجع لشاشة «إشعارات التطبيقات والأجهزة» وشغّل مفتاح SEMSEM AI."
            ) else listOf(
                "دوس «معلومات التطبيق» تحت.",
                "من النقط اللي فوق على اليمين اختار «السماح بالإعدادات المقيدة».",
                "ارجع لإعدادات إمكانية الوصول وشغّل مفتاح SEMSEM AI."
            )
            steps.forEachIndexed { index, step ->
                Row(Modifier.padding(bottom = 4.dp)) {
                    Text("${index + 1}.", color = Brand.Primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Text(step, color = Brand.Text, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (kind == Restricted.Notifications)
                    "SEMSEM AI مش بيقرأ ولا بيرفع أي إشعار في النسخة دي، وتقدر تقفل الصلاحية في أي وقت."
                else
                    "خدمة إمكانية الوصول مش بتنفّذ أي حاجة من غير موافقتك، ومش بتقرا الشاشة غير لما تطلب.",
                color = Brand.Muted,
                fontSize = 11.5.sp
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onOpenAppInfo, modifier = Modifier.padding(0.dp)) {
                Text("معلومات التطبيق", color = Brand.Primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(color = Brand.SurfaceHigh, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), content = content)
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onOpen: () -> Unit,
    onHelp: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Brand.Primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Brand.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                StatusPill(enabled)
            }
            Text(subtitle, color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            TextButton(onClick = onHelp, modifier = Modifier.padding(0.dp)) {
                Text("إزاي أشغّلها؟", color = Brand.Primary, fontSize = 12.sp)
            }
        }
        TextButton(onClick = onOpen) {
            Text(if (enabled) "تعديل" else "تشغيل", color = Brand.Primary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun StatusPill(enabled: Boolean) {
    Surface(
        color = if (enabled) Brand.Mint.copy(alpha = 0.18f) else Brand.Danger.copy(alpha = 0.16f),
        shape = CircleShape
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (enabled) {
                Icon(Icons.Filled.Check, null, tint = Brand.Mint, modifier = Modifier.size(11.dp))
                Spacer(Modifier.width(3.dp))
                Text("شغالة", color = Brand.Mint, fontSize = 10.sp)
            } else {
                Icon(Icons.Filled.Warning, null, tint = Brand.Danger, modifier = Modifier.size(11.dp))
                Spacer(Modifier.width(3.dp))
                Text("مقفولة", color = Brand.Danger, fontSize = 10.sp)
            }
        }
    }
}

private fun voiceStatusText(status: VoiceController.VoiceStatus): String = when (status) {
    VoiceController.VoiceStatus.Egyptian -> "صوت مصري جاهز على الجهاز"
    VoiceController.VoiceStatus.ArabicOnly -> "صوت عربي جاهز (مش مصري)"
    VoiceController.VoiceStatus.NoArabicVoice -> "مفيش صوت عربي متثبت — نزّل صوت عربي من إعدادات الموبايل"
    VoiceController.VoiceStatus.Loading -> "بيتحمّل..."
    VoiceController.VoiceStatus.Unavailable -> "الصوت مش متاح على الجهاز"
}
