package com.semsem.ai.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/**
 * Talks to the SEMSEM AI gateway. The Gemini key lives on the server as a secret;
 * the phone never holds it.
 */
class ChatApi(private val endpoint: String = ENDPOINT) {

    sealed class Result {
        data class Ok(val reply: String, val action: AssistantAction?) : Result()
        data class Fail(val message: String, val kind: Kind) : Result()
        enum class Kind { NETWORK, SERVER, TIMEOUT }
    }

    fun send(history: List<ChatMessage>, userText: String): Result {
        val conn: HttpURLConnection = try {
            URL(endpoint).openConnection() as HttpURLConnection
        } catch (t: Throwable) {
            return Result.Fail("مش قادر أوصل للسيرفر.", Result.Kind.NETWORK)
        }
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15000
            conn.readTimeout = 45000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Accept", "application/json")

            val payload = JSONObject().apply {
                put("client", "android")
                put("version", "1.0.0")
                val arr = JSONArray()
                history.takeLast(10).filter { !it.isError }.forEach { m ->
                    arr.put(JSONObject().apply {
                        put("role", if (m.sender == Sender.USER) "user" else "model")
                        put("content", m.text)
                    })
                }
                arr.put(JSONObject().apply {
                    put("role", "user")
                    put("content", userText)
                })
                put("messages", arr)
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()

            if (code !in 200..299) {
                val message = try {
                    JSONObject(body).optString("error")
                } catch (t: Throwable) {
                    ""
                }
                return Result.Fail(
                    message.ifBlank { "السيرفر رد بخطأ ($code). جرّب تاني." },
                    Result.Kind.SERVER
                )
            }

            val obj = JSONObject(body)
            val reply = obj.optString("reply", "").trim()
            if (reply.isBlank()) return Result.Fail("وصل رد فاضي. جرّب تاني.", Result.Kind.SERVER)
            return Result.Ok(reply, AssistantAction.from(obj.optJSONObject("action")))
        } catch (t: SocketTimeoutException) {
            return Result.Fail("الرد اتأخر شوية. جرّب تاني.", Result.Kind.TIMEOUT)
        } catch (t: Throwable) {
            return Result.Fail("مش قادر أوصل للسيرفر. اتأكد من النت وجرّب تاني.", Result.Kind.NETWORK)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val ENDPOINT = "https://semsem-ai.pages.dev/api/chat"
    }
}
