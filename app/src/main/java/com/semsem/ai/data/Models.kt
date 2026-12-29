package com.semsem.ai.data

import org.json.JSONObject
import java.util.UUID

enum class Sender { USER, ASSISTANT }

data class AssistantAction(
    val type: String,
    val app: String? = null,
    val contact: String? = null,
    val message: String? = null,
    val query: String? = null
) {
    companion object {
        private fun clean(value: String?): String? =
            value?.trim()?.takeIf { it.isNotEmpty() && it != "null" && it != "none" }

        fun from(obj: JSONObject?): AssistantAction? {
            if (obj == null) return null
            val type = obj.optString("type", "none")
            if (type.isBlank() || type == "none") return null
            return AssistantAction(
                type = type,
                app = clean(obj.optString("app", ""))?.lowercase(),
                contact = clean(obj.optString("contact", "")),
                message = clean(obj.optString("message", "")),
                query = clean(obj.optString("query", ""))
            )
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
                put("contact", action.contact ?: "")
                put("message", action.message ?: "")
                put("query", action.query ?: "")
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
