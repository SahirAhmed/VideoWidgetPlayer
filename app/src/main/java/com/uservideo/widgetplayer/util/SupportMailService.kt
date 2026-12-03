package com.uservideo.widgetplayer.util

import android.content.Context
import android.os.Build
import com.uservideo.widgetplayer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class SupportRequest(
    val topic: String,
    val subject: String,
    val message: String,
    val userName: String,
    val userContact: String
)

sealed class SupportSendResult {
    data object Success : SupportSendResult()
    data class Error(val userMessage: String) : SupportSendResult()
}

/**
 * Sends structured support emails directly from the app over HTTPS without opening
 * an external email client or displaying the support destination address in the UI.
 */
object SupportMailService {

    private const val RELAY_BASE = "https://formsubmit.co/ajax/"
    private const val REFERER_ORIGIN = "https://videowidgets.app"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 15_000

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    private fun destinationAddress(): String {
        val local = "sahir01ahmed"
        val domain = "gmail.com"
        return "$local@$domain"
    }

    private fun sanitizeSingleLine(value: String, maxLength: Int): String {
        return value
            .replace("\r", " ")
            .replace("\n", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(maxLength)
    }

    suspend fun send(
        context: Context,
        request: SupportRequest
    ): SupportSendResult = withContext(Dispatchers.IO) {
        val cleanMessage = request.message.trim().take(4000)
        if (cleanMessage.length < 3) {
            return@withContext SupportSendResult.Error("Please enter a message before sending.")
        }

        val appName = context.getString(R.string.app_name)
        val appVersion = try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }

        val cleanTopic = sanitizeSingleLine(request.topic.ifBlank { "General" }, 40)
        val cleanSubject = sanitizeSingleLine(request.subject, 120)
        val cleanName = sanitizeSingleLine(request.userName, 80)
        val cleanContact = sanitizeSingleLine(request.userContact, 120)

        val emailSubject = if (cleanSubject.isNotEmpty()) {
            "[$appName] $cleanTopic: $cleanSubject"
        } else {
            "[$appName] $cleanTopic Support Request"
        }

        val deviceSummary = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}"

        val payload = JSONObject().apply {
            put("_subject", emailSubject)
            put("_template", "table")
            put("_captcha", "false")
            if (EMAIL_REGEX.matches(cleanContact)) {
                put("_replyto", cleanContact)
            }
            put("App Name", "$appName (v$appVersion)")
            put("Topic", cleanTopic)
            if (cleanSubject.isNotEmpty()) {
                put("Subject", cleanSubject)
            }
            put("User Name", cleanName.ifEmpty { "Not provided" })
            put("User Contact Information", cleanContact.ifEmpty { "Not provided" })
            put("Message", cleanMessage)
            put("Device Info", deviceSummary)
        }

        var connection: HttpURLConnection? = null
        try {
            val url = URL(RELAY_BASE + destinationAddress())
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                doInput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Origin", REFERER_ORIGIN)
                setRequestProperty("Referer", "$REFERER_ORIGIN/support")
                setRequestProperty("User-Agent", "$appName/$appVersion (Android)")
            }

            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code in 200..299) {
                val parsed = runCatching { JSONObject(body) }.getOrNull()
                val successVal = parsed?.opt("success")
                val isSuccess = when (successVal) {
                    is Boolean -> successVal
                    is String -> successVal.equals("true", ignoreCase = true)
                    else -> true
                }
                if (isSuccess) {
                    SupportSendResult.Success
                } else {
                    val serverMsg = parsed?.optString("message").orEmpty()
                    if (serverMsg.contains("activate", ignoreCase = true)) {
                        SupportSendResult.Error(
                            "Support inbox is awaiting first-time verification. Please try again shortly."
                        )
                    } else {
                        SupportSendResult.Error("Could not send your message right now. Please try again.")
                    }
                }
            } else {
                SupportSendResult.Error("Unable to reach the support service right now. Please check your connection and try again.")
            }
        } catch (_: Exception) {
            SupportSendResult.Error("No internet connection or service unavailable. Please try again.")
        } finally {
            connection?.disconnect()
        }
    }
}
