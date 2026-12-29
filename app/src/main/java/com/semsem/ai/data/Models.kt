package com.semsem.ai.data

import org.json.JSONObject
import java.util.UUID

enum class Sender { USER, ASSISTANT }

data class AssistantAction(
    val type: String,
    val app: String? = null
) {
    companion object {
        fun from(obj: JSONObject?): AssistantAction? {
            if (obj == null) return null
            val type = obj.optString("type", "none")
            if (type.isBlank() || type == "none") return null
            val app = obj.optString("app", "").takeIf { it.isNotBlank() && it != "none" && it != "null" }
            return AssistantAction(type, app?.lowercase())
        }
    }
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val sender: Sender,
    val text: String,
    val isError: Boolean = false,
    val streaming: Boolean = false,
    val action: AssistantAction? = null,
    val ts: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("sender", sender.name)
        put("text", text)
        put("isError", isError)
        put("ts", ts)
        if (action != null) {
            put("action", JSONObject().apply {
                put("type", action.type)
                put("app", action.app ?: "")
            })
        }
    }

    companion object {
        fun from(obj: JSONObject): ChatMessage = ChatMessage(
            id = obj.optString("id", UUID.randomUUID().toString()),
            sender = if (obj.optString("sender") == Sender.USER.name) Sender.USER else Sender.ASSISTANT,
            text = obj.optString("text", ""),
            isError = obj.optBoolean("isError", false),
            action = AssistantAction.from(obj.optJSONObject("action")),
            ts = obj.optLong("ts", System.currentTimeMillis())
        )
    }
}
