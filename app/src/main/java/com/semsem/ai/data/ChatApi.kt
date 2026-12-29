package com.semsem.ai.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/**
 * Streams the answer from the SEMSEM AI gateway (Cloudflare Pages Function).
 * The Gemini key lives on the server as a secret; the phone never holds it.
 */
class ChatApi(private val endpoint: String = ENDPOINT) {

    enum class FailKind { NETWORK, SERVER, TIMEOUT }

    sealed class StreamResult {
        data class Ok(val text: String, val action: AssistantAction?) : StreamResult()
        data class Failure(
            val message: String,
            val kind: FailKind,
            val partial: String = ""
        ) : StreamResult()
    }

    fun stream(
        history: List<ChatMessage>,
        userText: String,
        onDelta: (String) -> Unit
    ): StreamResult {
        var received = ""
        val conn: HttpURLConnection = try {
            URL(endpoint).openConnection() as HttpURLConnection
        } catch (t: Throwable) {
            return StreamResult.Failure("مش قادر أوصل للسيرفر.", FailKind.NETWORK)
        }

        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 20000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Accept", "text/event-stream")
            conn.setRequestProperty("User-Agent", "SEMSEM-AI/" + VERSION + " (Android)")

            val payload = JSONObject().apply {
                put("client", "android")
                put("version", VERSION)
                val arr = JSONArray()
                history.takeLast(8)
                    .filter { !it.isError && !it.streaming && it.text.isNotBlank() }
                    .forEach { m ->
                        arr.put(JSONObject().apply {
                            put("role", if (m.sender == Sender.USER) "user" else "model")
                            put("content", m.text.take(1500))
                        })
                    }
                arr.put(JSONObject().apply {
                    put("role", "user")
                    put("content", userText.take(1500))
                })
                put("messages", arr)
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            if (code !in 200..299) {
                val body = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val serverMessage = try {
                    JSONObject(body).optString("error")
                } catch (t: Throwable) {
                    ""
                }
                return StreamResult.Failure(
                    serverMessage.ifBlank {
                        when (code) {
                            403 -> "السيرفر رفض الطلب. جرّب تاني."
                            429 -> "الخدمة مزحومة شوية. جرّب تاني بعد لحظة."
                            in 500..599 -> "السيرفر مش قادر يرد دلوقتي. جرّب تاني."
                            else -> "حصلت مشكلة في السيرفر ($code). جرّب تاني."
                        }
                    },
                    FailKind.SERVER
                )
            }

            var action: AssistantAction? = null
            var finished = false
            var failure: String? = null

            val reader = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8))
            try {
                while (true) {
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val raw = line.removePrefix("data:").trim()
                    if (raw.isEmpty()) continue
                    val obj = try {
                        JSONObject(raw)
                    } catch (t: Throwable) {
                        continue
                    }
                    val delta = obj.optString("delta", "")
                    if (delta.isNotEmpty()) {
                        received += delta
                        onDelta(delta)
                    }
                    val error = obj.optString("error", "")
                    if (error.isNotEmpty()) {
                        failure = error
                        break
                    }
                    if (obj.optBoolean("done", false)) {
                        action = AssistantAction.from(obj.optJSONObject("action"))
                        finished = true
                        break
                    }
                }
            } finally {
                try {
                    reader.close()
                } catch (t: Throwable) {
                }
            }

            if (failure != null) {
                return StreamResult.Failure(failure!!, FailKind.SERVER, received)
            }
            if (!finished && received.isBlank()) {
                return StreamResult.Failure("الرد اتأخر. جرّب تاني.", FailKind.TIMEOUT)
            }
            return StreamResult.Ok(received.trim(), action)
        } catch (t: SocketTimeoutException) {
            return StreamResult.Failure("الرد اتأخر. جرّب تاني.", FailKind.TIMEOUT, received)
        } catch (t: Throwable) {
            return StreamResult.Failure("الاتصال قطع. اتأكد من النت وجرّب تاني.", FailKind.NETWORK, received)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val ENDPOINT = "https://semsem-ai.pages.dev/api/chat"
        const val VERSION = "1.0.2"
    }
}
