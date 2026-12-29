package com.semsem.ai.data

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings

/**
 * Every action here uses an official Android route: an app-launch intent, a share
 * intent into the target app, or a public URL. Nothing automates taps inside
 * another app, because Android does not allow that for a sideloaded app.
 */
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
        "maps" to "com.google.android.apps.maps",
        "spotify" to "com.spotify.music"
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
        "maps" to "خرايط",
        "spotify" to "سبوتيفاي"
    )

    /** Actions that prepare content inside another app; the last tap stays with the user. */
    fun needsUserSend(action: AssistantAction): Boolean = when (action.type) {
        "send_whatsapp", "send_messenger", "post_facebook" -> true
        else -> false
    }

    fun describe(action: AssistantAction): String = when (action.type) {
        "open_app" -> "هفتح ${labels[action.app] ?: "التطبيق"}. تحب أفتحه؟"
        "open_settings" -> "هفتح إعدادات الموبايل. تحب أفتحها؟"
        "dial" -> "هفتح لوحة الاتصال. تحب أفتحها؟"
        "send_whatsapp" -> buildString {
            append("هجهّز رسالة")
            action.contact?.let { append(" لـ $it") }
            append(" على واتساب")
            action.message?.let { append(":\n«${it.take(220)}»") }
            if (isPhoneNumber(action.contact)) {
                append("\n\nهفتحلك الشات بتاع الرقم والرسالة مكتوبة، ودوس إرسال بنفسك.")
            } else {
                append("\n\nهفتحلك واتساب والرسالة جاهزة، واختار الشات من عندك، ودوس إرسال.")
            }
        }
        "send_messenger" -> buildString {
            append("هجهّز رسالة")
            action.contact?.let { append(" لـ $it") }
            append(" على ماسنجر")
            action.message?.let { append(":\n«${it.take(220)}»") }
            append("\n\nهفتحلك ماسنجر والرسالة مكتوبة، ودوس إرسال بنفسك.")
        }
        "post_facebook" -> buildString {
            append("هجهّز منشور على فيسبوك")
            action.message?.let { append(":\n«${it.take(220)}»") }
            append("\n\nهفتحلك نافذة المنشور والنص جاهز، ودوس نشر بنفسك.")
        }
        "play_music" -> "هفتحلك ${action.query?.let { "«$it»" } ?: "الأغنية"} في تطبيق الموسيقى أو يوتيوب. تحب أفتحه؟"
        else -> "أنفّذ الطلب ده؟"
    }

    fun run(context: Context, action: AssistantAction): String {
        return try {
            when (action.type) {
                "open_app" -> openApp(context, action)
                "open_settings" -> {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "فتحت الإعدادات."
                }
                "dial" -> {
                    context.startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "فتحت لوحة الاتصال."
                }
                "send_whatsapp" -> {
                    val phone = digitsOnly(action.contact)
                    if (phone != null) {
                        openUrl(
                            context,
                            "https://wa.me/" + phone + "?text=" + Uri.encode(action.message.orEmpty()),
                            "فتحت الشات بتاع $phone على واتساب والرسالة مكتوبة. دوس إرسال بنفسك.",
                            "واتساب مش متثبت على الجهاز."
                        )
                    } else {
                        shareText(
                            context,
                            targetPackage = packages.getValue("whatsapp"),
                            text = action.message.orEmpty(),
                            success = "فتحت واتساب والرسالة جاهزة، اختار الشات من عندك. دوس إرسال بنفسك.",
                            missing = "واتساب مش متثبت على الجهاز."
                        )
                    }
                }
                "send_messenger" -> shareText(
                    context,
                    targetPackage = packages.getValue("messenger"),
                    text = action.message.orEmpty(),
                    success = "فتحت ماسنجر والرسالة جاهزة. دوس إرسال بنفسك.",
                    missing = "ماسنجر مش متثبت على الجهاز."
                )
                "post_facebook" -> shareText(
                    context,
                    targetPackage = packages.getValue("facebook"),
                    text = action.message.orEmpty(),
                    success = "فتحت فيسبوك والمنشور جاهز. دوس نشر بنفسك.",
                    missing = "تطبيق فيسبوك مش متثبت على الجهاز."
                )
                "play_music" -> playMusic(context, action.query.orEmpty())
                else -> "الطلب ده مش مدعوم في النسخة دي."
            }
        } catch (t: Throwable) {
            "مقدرتش أنفّذ الطلب: ${t.message ?: "خطأ غير معروف"}."
        }
    }

    private fun openApp(context: Context, action: AssistantAction): String {
        val pkg = packages[action.app] ?: return "التطبيق ده مش مدعوم لسه."
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: return "التطبيق مش متثبت على الجهاز."
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return "فتحت ${labels[action.app] ?: "التطبيق"}."
    }

    private fun isPhoneNumber(contact: String?): Boolean = digitsOnly(contact) != null

    private fun digitsOnly(contact: String?): String? {
        if (contact == null) return null
        val digits = contact.filter { it.isDigit() }
        if (digits.length < 8) return null
        return if (contact.trim().startsWith("+")) "+" + digits else digits
    }

    private fun openUrl(context: Context, url: String, success: String, missing: String): String {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (view.resolveActivity(context.packageManager) == null) return missing
        context.startActivity(view)
        return success
    }

    private fun shareText(
        context: Context,
        targetPackage: String,
        text: String,
        success: String,
        missing: String
    ): String {
        if (text.isBlank()) return "مفيش نص أجهزه."
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            setPackage(targetPackage)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (send.resolveActivity(context.packageManager) == null) return missing
        context.startActivity(send)
        return success
    }

    private fun playMusic(context: Context, query: String): String {
        if (query.isBlank()) return "مقلتليش اسم الأغنية."
        val play = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (play.resolveActivity(context.packageManager) != null) {
            context.startActivity(play)
            return "طلبت من تطبيق الموسيقى يشغل «$query»."
        }
        val youtube = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(youtube)
        return "مفيش تطبيق موسيقى جاهز، ففتحتلك «$query» على يوتيوب."
    }
}
