package com.semsem.ai.data

import android.content.Context
import org.json.JSONArray
import java.io.File

/** Keeps the conversation on the device only. */
class ChatStore(context: Context) {
    private val file = File(context.filesDir, "conversation.json")

    fun load(): List<ChatMessage> = try {
        if (!file.exists()) emptyList() else {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { ChatMessage.from(it) } }
        }
    } catch (t: Throwable) {
        emptyList()
    }

    fun save(messages: List<ChatMessage>) {
        try {
            val arr = JSONArray()
            messages.takeLast(60).forEach { arr.put(it.toJson()) }
            file.writeText(arr.toString())
        } catch (_: Throwable) {
        }
    }

    fun clear() {
        try {
            file.delete()
        } catch (_: Throwable) {
        }
    }
}
