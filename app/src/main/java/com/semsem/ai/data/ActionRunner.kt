package com.semsem.ai.data

import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Only these actions exist, and every one of them is confirmed by the user first. */
object ActionRunner {

    private val packages = mapOf(
        "whatsapp" to "com.whatsapp",
        "facebook" to "com.facebook.katana",
        "messenger" to "com.facebook.orca",
        "youtube" to "com.google.android.youtube",
        "instagram" to "com.instagram.android",
        "telegram" to "org.telegram.messenger",
        "tiktok" to "com.zhiliaoapp.musically",
        "gmail" to "com.google.android.gm",
        "maps" to "com.google.android.apps.maps"
    )

    private val labels = mapOf(
        "whatsapp" to "واتساب",
        "facebook" to "فيسبوك",
        "messenger" to "ماسنجر",
        "youtube" to "يوتيوب",
        "instagram" to "انستجرام",
        "telegram" to "تليجرام",
        "tiktok" to "تيك توك",
        "gmail" to "جيميل",
        "maps" to "خرايط"
    )

    fun describe(action: AssistantAction): String = when (action.type) {
        "open_app" -> "هفتح ${labels[action.app] ?: "التطبيق"}. تحب أفتحه؟"
        "open_settings" -> "هفتح إعدادات الموبايل. تحب أفتحها؟"
        "dial" -> "هفتح لوحة الاتصال. تحب أفتحها؟"
        else -> "أنفّذ الطلب ده؟"
    }

    fun run(context: Context, action: AssistantAction): String {
        return try {
            when (action.type) {
                "open_app" -> {
                    val pkg = packages[action.app] ?: return "التطبيق ده مش مدعوم لسه."
                    val intent = context.packageManager.getLaunchIntentForPackage(pkg)
                        ?: return "التطبيق مش متثبت على الجهاز."
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    "فتحت ${labels[action.app] ?: "التطبيق"}."
                }

                "open_settings" -> {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "فتحت الإعدادات."
                }

                "dial" -> {
                    context.startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "فتحت لوحة الاتصال."
                }

                else -> "الطلب ده مش مدعوم في النسخة دي."
            }
        } catch (t: Throwable) {
            "مقدرتش أنفّذ الطلب: ${t.message ?: "خطأ غير معروف"}."
        }
    }
}
