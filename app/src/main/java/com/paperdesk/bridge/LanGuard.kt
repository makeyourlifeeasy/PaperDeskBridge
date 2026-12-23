package com.paperdesk.bridge

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class SendResult(val ok: Boolean, val message: String)
data class JsonResult(val ok: Boolean, val body: String, val message: String)
data class MediaPollResult(val reachable: Boolean, val command: String?)

object LanGuard {

    /**
     * Hard security guarantee: ONLY allows RFC-1918 private home LAN IPv4 addresses:
     *   - 10.0.0.0/8
     *   - 172.16.0.0/12
     *   - 192.168.0.0/16
     * Public IPs, domain names, and external URLs are strictly refused in code.
     */
    fun isPrivateLanIpv4(rawHost: String): Boolean {
        val host = rawHost.trim()
        val parts = host.split(".")
        if (parts.size != 4) return false
        val octets = parts.map { p ->
            if (p.isEmpty() || p.length > 3 || !p.all { it.isDigit() }) return false
            p.toIntOrNull() ?: return false
        }
        if (octets.any { it !in 0..255 }) return false
        val a = octets[0]
        val b = octets[1]
        return when {
            a == 10 -> true
            a == 192 && b == 168 -> true
            a == 172 && b in 16..31 -> true
            else -> false
        }
    }

    fun isOnWifi(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private val SENSITIVE_APPS = listOf(
        "authenticator", "authy", "duo", "okta", "1password", "bitwarden", "lastpass", "keepass",
        "bank", "chase", "amex", "paypal", "venmo", "zelle", "cash app", "wise", "revolut",
        "coinbase", "binance", "robinhood", "hdfc", "icici", "sbi", "axis", "gpay", "phonepe", "paytm"
    )

    private val SENSITIVE_PHRASES = listOf(
        "one-time", "one time", "verification code", "security code", "login code",
        "passcode", "2fa", "mfa", "otp", "do not share", "never share", "cvv",
        "atm pin", "upi pin", "mpin", "password reset", "sign-in code", "auth code"
    )

    private val CODE_CONTEXT = listOf(
        "code", "verify", "pin", "login", "sign in", "bank", "card", "account", "transfer", "debit", "credit"
    )

    private val NUMERIC_CODE_REGEX = Regex("""\b\d{4,8}\b""")

    fun isSensitiveOtp(appName: String, packageName: String, title: String, body: String): Boolean {
        val appLower = "$appName $packageName".lowercase()
        if (SENSITIVE_APPS.any { appLower.contains(it) }) return true
        val combined = "$appLower $title $body".lowercase()
        if (SENSITIVE_PHRASES.any { combined.contains(it) }) return true
        if (NUMERIC_CODE_REGEX.containsMatchIn(combined) && CODE_CONTEXT.any { combined.contains(it) }) {
            return true
        }
        return false
    }

    fun postJsonToKindle(
        ip: String,
        port: Int,
        token: String,
        path: String,
        payload: JSONObject
    ): SendResult {
        if (!isPrivateLanIpv4(ip)) {
            return SendResult(false, "Blocked: IP must be a private home LAN IP (192.168.x.x, 10.x.x.x, or 172.16-31.x.x).")
        }
        if (token.trim().length < 8) {
            return SendResult(false, "Enter your PaperDesk pairing token first.")
        }

        var conn: HttpURLConnection? = null
        return try {
            val url = URL("http://$ip:$port$path")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 2500
                readTimeout = 2500
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("X-PaperDesk-Token", token.trim())
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }
            val code = conn.responseCode
            try {
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            } catch (_: Exception) {
            }
            if (code in 200..299) {
                SendResult(true, "Delivered to Kindle (HTTP $code)")
            } else if (code == 401) {
                SendResult(false, "Rejected (401): Pairing token does not match your Kindle.")
            } else {
                SendResult(false, "Kindle returned HTTP $code")
            }
        } catch (e: Exception) {
            val msg = e.message ?: "timeout"
            SendResult(false, "Could not reach Kindle on LAN: $msg")
        } finally {
            conn?.disconnect()
        }
    }

    fun postNotificationToKindle(
        ip: String,
        port: Int,
        token: String,
        appName: String,
        title: String,
        body: String,
        postTsSec: Long = System.currentTimeMillis() / 1000L
    ): SendResult {
        val payload = JSONObject().apply {
            put("app", appName.take(36))
            put("title", title.take(96))
            put("body", body.take(220))
            put("ts", postTsSec)
        }
        return postJsonToKindle(ip, port, token, "/api/notify", payload)
    }

    fun postOverlayToKindle(
        ip: String,
        port: Int,
        token: String,
        type: String,
        action: String,
        badge: String = "",
        title: String = "",
        subtitle: String = "",
        meta: String = "",
        actionLabel: String = "",
        actionTarget: String = ""
    ): SendResult {
        val payload = JSONObject().apply {
            put("type", type)
            put("action", action)
            if (badge.isNotEmpty()) put("badge", badge.take(40))
            if (title.isNotEmpty()) put("title", title.take(80))
            if (subtitle.isNotEmpty()) put("subtitle", subtitle.take(120))
            if (meta.isNotEmpty()) put("meta", meta.take(80))
            if (actionLabel.isNotEmpty()) put("action_label", actionLabel.take(32))
            if (actionTarget.isNotEmpty()) put("action_target", actionTarget.take(24))
        }
        return postJsonToKindle(ip, port, token, "/api/overlay", payload)
    }

    fun postMediaToKindle(
        ip: String,
        port: Int,
        token: String,
        appName: String,
        title: String,
        artist: String,
        album: String,
        playing: Boolean
    ): SendResult {
        val payload = JSONObject().apply {
            put("app", appName.take(36))
            put("title", title.take(96))
            put("artist", artist.take(80))
            put("album", album.take(80))
            put("playing", playing)
        }
        return postJsonToKindle(ip, port, token, "/api/media", payload)
    }

    fun postPhoneBatteryToKindle(
        ip: String,
        port: Int,
        token: String,
        percent: Int,
        charging: Boolean,
        deviceName: String
    ): SendResult {
        val payload = JSONObject().apply {
            put("percent", percent.coerceIn(0, 100))
            put("charging", charging)
            put("device", deviceName.take(36))
        }
        return postJsonToKindle(ip, port, token, "/api/phone-battery", payload)
    }

    fun postCalendarToKindle(
        ip: String,
        port: Int,
        token: String,
        events: JSONArray
    ): SendResult {
        val payload = JSONObject().apply {
            put("events", events)
        }
        return postJsonToKindle(ip, port, token, "/api/calendar", payload)
    }

    fun pollMediaCommandFromKindle(ip: String, port: Int, token: String): MediaPollResult {
        if (!isPrivateLanIpv4(ip) || token.trim().length < 8) return MediaPollResult(false, null)
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("http://$ip:$port/api/media/command")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1000
                readTimeout = 1000
                useCaches = false
                setRequestProperty("Connection", "close")
                setRequestProperty("X-PaperDesk-Token", token.trim())
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) return MediaPollResult(true, null)
            val obj = JSONObject(raw)
            val cmd = obj.optString("command", "")
            val valid = if (cmd == "prev" || cmd == "play_pause" || cmd == "next") cmd else null
            MediaPollResult(true, valid)
        } catch (_: Exception) {
            MediaPollResult(false, null)
        } finally {
            conn?.disconnect()
        }
    }

    fun getJsonFromKindle(
        ip: String,
        port: Int,
        token: String,
        path: String
    ): JsonResult {
        if (!isPrivateLanIpv4(ip)) {
            return JsonResult(false, "", "Enter a private home Wi-Fi IP (192.168.x.x, 10.x.x.x, or 172.16-31.x.x).")
        }
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("http://$ip:$port$path")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3500
                useCaches = false
                if (token.trim().isNotEmpty()) {
                    setRequestProperty("X-PaperDesk-Token", token.trim())
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code in 200..299) {
                JsonResult(true, raw, "Connected")
            } else {
                JsonResult(false, raw, "Kindle returned HTTP $code")
            }
        } catch (e: Exception) {
            JsonResult(false, "", "Could not reach Kindle at http://$ip:$port. Make sure PaperDesk is open on your Kindle and both devices share home Wi-Fi.")
        } finally {
            conn?.disconnect()
        }
    }

    fun postConfigToKindle(
        ip: String,
        port: Int,
        token: String,
        path: String,
        payload: JSONObject? = null
    ): JsonResult {
        if (!isPrivateLanIpv4(ip)) {
            return JsonResult(false, "", "Enter a private home Wi-Fi IP (192.168.x.x, 10.x.x.x, or 172.16-31.x.x).")
        }
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("http://$ip:$port$path")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3000
                readTimeout = 3500
                useCaches = false
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (token.trim().isNotEmpty()) {
                    setRequestProperty("X-PaperDesk-Token", token.trim())
                }
            }
            val bodyStr = payload?.toString() ?: "{}"
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(bodyStr)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code in 200..299) {
                JsonResult(true, raw, "Saved to Kindle")
            } else {
                JsonResult(false, raw, "Kindle returned HTTP $code")
            }
        } catch (e: Exception) {
            JsonResult(false, "", "Failed to update Kindle. Check that PaperDesk is awake on home Wi-Fi.")
        } finally {
            conn?.disconnect()
        }
    }
}
