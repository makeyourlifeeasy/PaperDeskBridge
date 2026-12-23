package com.paperdesk.bridge

import android.Manifest
import android.app.Notification
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Build
import android.provider.CalendarContract
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class PaperDeskNotificationListener : NotificationListenerService() {

    private val executor = Executors.newSingleThreadExecutor()
    private val mediaScheduler = Executors.newSingleThreadScheduledExecutor()
    private var mediaPollFuture: ScheduledFuture<*>? = null
    @Volatile
    private var mediaLoopActive: Boolean = false
    private var consecutiveFailures: Int = 0
    private var activeCallKey: String? = null
    private var lastMediaSignature: String = ""
    private var lastBatteryPercent: Int = -1
    private var lastBatteryCharging: Boolean? = null
    private var lastBatterySentAtMs: Long = 0L
    private var lastCalendarSig: String = ""
    private var lastCalendarSentAtMs: Long = 0L
    private val recentSentSignatures = LinkedHashMap<String, Long>(64, 0.75f, true)

    override fun onListenerConnected() {
        super.onListenerConnected()
        startMediaSyncLoop()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        stopMediaSyncLoop()
    }

    private fun startMediaSyncLoop() {
        stopMediaSyncLoop()
        mediaLoopActive = true
        scheduleNextSyncTick(4L)
    }

    private fun scheduleNextSyncTick(delaySec: Long) {
        if (!mediaLoopActive || mediaScheduler.isShutdown) return
        val safeDelay = delaySec.coerceIn(4L, 60L)
        try {
            mediaPollFuture = mediaScheduler.schedule(
                {
                    val nextDelay = try {
                        tickMediaBridge()
                    } catch (_: Exception) {
                        15L
                    }
                    scheduleNextSyncTick(nextDelay)
                },
                safeDelay,
                TimeUnit.SECONDS
            )
        } catch (_: Exception) {
        }
    }

    private fun stopMediaSyncLoop() {
        mediaLoopActive = false
        mediaPollFuture?.cancel(false)
        mediaPollFuture = null
    }

    private fun resolveAppLabel(packageName: String): String {
        return try {
            val ai = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            packageName.substringAfterLast('.')
        }
    }

    private fun getPrimaryMediaController(): MediaController? {
        return try {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return null
            val comp = ComponentName(this, PaperDeskNotificationListener::class.java)
            val list = msm.getActiveSessions(comp)
            if (list.isEmpty()) return null
            list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
        } catch (_: Exception) {
            null
        }
    }

    private fun syncPhoneBatteryIfNeeded(ctx: Context, ip: String, port: Int, token: String) {
        if (!PrefsStore.isSyncPhoneBattery(ctx)) return
        try {
            val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level < 0 || scale <= 0) return
            val pct = ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val now = System.currentTimeMillis()
            val changed = (pct != lastBatteryPercent) || (charging != lastBatteryCharging)
            if (changed || (now - lastBatterySentAtMs) >= 300_000L) {
                lastBatteryPercent = pct
                lastBatteryCharging = charging
                lastBatterySentAtMs = now
                val devName = (Build.MODEL ?: "Android Phone").trim().ifEmpty { "Android Phone" }
                LanGuard.postPhoneBatteryToKindle(ip, port, token, pct, charging, devName)
            }
        } catch (_: Exception) {
        }
    }

    private fun syncTodayCalendarIfNeeded(ctx: Context, ip: String, port: Int, token: String) {
        if (!PrefsStore.isSyncCalendar(ctx)) return
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        val nowMs = System.currentTimeMillis()
        if ((nowMs - lastCalendarSentAtMs) < 60_000L && lastCalendarSig.isNotEmpty()) {
            return
        }
        try {
            val startCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(uriBuilder, startCal.timeInMillis)
            ContentUris.appendId(uriBuilder, endCal.timeInMillis)
            val projection = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.ALL_DAY
            )
            val arr = JSONArray()
            val sigBuilder = StringBuilder()
            val fmt = SimpleDateFormat("HH:mm", Locale.US)
            ctx.contentResolver.query(
                uriBuilder.build(),
                projection,
                null,
                null,
                CalendarContract.Instances.BEGIN + " ASC"
            )?.use { cursor ->
                while (cursor.moveToNext() && arr.length() < 8) {
                    val title = cursor.getString(0)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val beginMs = cursor.getLong(1)
                    val endMs = cursor.getLong(2)
                    val loc = cursor.getString(3)?.trim().orEmpty()
                    val allDay = cursor.getInt(4) == 1
                    val startStr = if (allDay) "All Day" else fmt.format(Date(beginMs))
                    val endStr = if (allDay) "" else fmt.format(Date(endMs))
                    val obj = JSONObject().apply {
                        put("title", title.take(64))
                        put("start_time", startStr)
                        put("end_time", endStr)
                        put("location", loc.take(48))
                    }
                    arr.put(obj)
                    sigBuilder.append(startStr).append('|').append(title).append(';')
                }
            }
            val sig = sigBuilder.toString()
            if (sig != lastCalendarSig || (nowMs - lastCalendarSentAtMs) >= 600_000L) {
                lastCalendarSig = sig
                lastCalendarSentAtMs = nowMs
                LanGuard.postCalendarToKindle(ip, port, token, arr)
            }
        } catch (_: Exception) {
        }
    }

    private fun tickMediaBridge(): Long {
        val ctx = applicationContext
        if (!PrefsStore.isEnabled(ctx)) return 15L
        val syncMedia = PrefsStore.isSyncMedia(ctx)
        val syncBattery = PrefsStore.isSyncPhoneBattery(ctx)
        val syncCalendar = PrefsStore.isSyncCalendar(ctx)
        if (!syncMedia && !syncBattery && !syncCalendar) return 20L
        if (PrefsStore.isWifiOnly(ctx) && !LanGuard.isOnWifi(ctx)) return 15L
        val ip = PrefsStore.getKindleIp(ctx)
        if (!LanGuard.isPrivateLanIpv4(ip)) return 15L
        val port = PrefsStore.getKindlePort(ctx)
        val token = PrefsStore.getToken(ctx)
        if (token.length < 8) return 15L

        // If we are in failure backoff, send only a single lightweight battery/media probe instead of stacking requests
        val inBackoff = consecutiveFailures > 0
        if (!inBackoff) {
            if (syncBattery) {
                syncPhoneBatteryIfNeeded(ctx, ip, port, token)
            }
            if (syncCalendar) {
                syncTodayCalendarIfNeeded(ctx, ip, port, token)
            }
        }

        if (!syncMedia) {
            if (inBackoff && syncBattery) {
                syncPhoneBatteryIfNeeded(ctx, ip, port, token)
                consecutiveFailures = 0
            }
            return 20L
        }

        val controller = getPrimaryMediaController()
        var isPlaying = false
        if (controller != null) {
            val md = controller.metadata
            val pb = controller.playbackState
            val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
            val artist = (
                md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                )?.trim().orEmpty()
            val album = md?.getString(MediaMetadata.METADATA_KEY_ALBUM)?.trim().orEmpty()
            isPlaying = (pb?.state == PlaybackState.STATE_PLAYING)
            val appName = resolveAppLabel(controller.packageName)
            val sig = "$appName|$title|$artist|$album|$isPlaying"
            if (!inBackoff && title.isNotEmpty() && sig != lastMediaSignature) {
                val res = LanGuard.postMediaToKindle(ip, port, token, appName, title, artist, album, isPlaying)
                if (res.ok) {
                    lastMediaSignature = sig
                    consecutiveFailures = 0
                } else {
                    consecutiveFailures++
                    return when {
                        consecutiveFailures <= 1 -> 15L
                        consecutiveFailures == 2 -> 30L
                        else -> 60L
                    }
                }
            }
        }

        // Only poll Kindle for queued Prev / Play-Pause / Next taps when a media session exists
        // (4s while playing, 15s while paused, zero command polls when idle with no media session)
        if (controller == null && !inBackoff) {
            return 15L
        }

        val poll = LanGuard.pollMediaCommandFromKindle(ip, port, token)
        if (!poll.reachable) {
            consecutiveFailures++
            return when {
                consecutiveFailures <= 1 -> 15L
                consecutiveFailures == 2 -> 30L
                else -> 60L
            }
        }
        consecutiveFailures = 0
        if (poll.command != null) {
            executeMediaCommand(controller, poll.command)
        }
        return if (isPlaying) 4L else 15L
    }

    private fun executeMediaCommand(controller: MediaController?, cmd: String) {
        try {
            if (controller != null) {
                val tc = controller.transportControls
                when (cmd) {
                    "prev" -> tc.skipToPrevious()
                    "next" -> tc.skipToNext()
                    "play_pause" -> {
                        if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) {
                            tc.pause()
                        } else {
                            tc.play()
                        }
                    }
                }
                return
            }
        } catch (_: Exception) {
            // Fall through to AudioManager hardware media key dispatch
        }
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val keyCode = when (cmd) {
                "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            }
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        } catch (_: Exception) {
        }
    }

    private fun isIncomingCall(item: StatusBarNotification, appName: String, title: String, text: String): Boolean {
        if (item.notification.category == Notification.CATEGORY_CALL) return true
        val comb = "$appName $title $text".lowercase()
        if (comb.contains("missed call")) return false
        return comb.contains("incoming call") || comb.contains("incoming voice call") || comb.contains("incoming video call")
    }

    private fun isMeetingReminder(item: StatusBarNotification, appName: String, title: String, text: String): Boolean {
        if (item.notification.category == Notification.CATEGORY_EVENT) return true
        val appL = appName.lowercase()
        val comb = "$title $text".lowercase()
        val isCalApp = appL.contains("calendar") || appL.contains("outlook") || appL.contains("meet") || appL.contains("zoom") || appL.contains("teams")
        return isCalApp && (comb.contains("in 5 min") || comb.contains("in 10 min") || comb.contains("in 15 min") || comb.contains("starting"))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        val ctx = applicationContext

        if (!PrefsStore.isEnabled(ctx)) return
        if (item.packageName == ctx.packageName) return

        val flags = item.notification.flags
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        // Never attempt to send over mobile data if Wi-Fi Only is enabled
        if (PrefsStore.isWifiOnly(ctx) && !LanGuard.isOnWifi(ctx)) return

        val ip = PrefsStore.getKindleIp(ctx)
        if (!LanGuard.isPrivateLanIpv4(ip)) return
        val port = PrefsStore.getKindlePort(ctx)
        val token = PrefsStore.getToken(ctx)
        if (token.length < 8) return

        val extras = item.notification.extras
        var title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        var text = (
            extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras?.getCharSequence(Notification.EXTRA_TEXT)
            )?.toString()?.trim().orEmpty()

        // Prefer the newest message in MessagingStyle threads (WhatsApp, Messages, Telegram, Slack)
        try {
            @Suppress("DEPRECATION")
            val msgParcels = extras?.getParcelableArray(Notification.EXTRA_MESSAGES)
            if (msgParcels != null && msgParcels.isNotEmpty()) {
                val lastBundle = msgParcels.lastOrNull() as? android.os.Bundle
                val latestMsgText = lastBundle?.getCharSequence("text")?.toString()?.trim().orEmpty()
                val latestSender = lastBundle?.getCharSequence("sender")?.toString()?.trim().orEmpty()
                if (latestMsgText.isNotEmpty()) {
                    text = latestMsgText
                }
                if (latestSender.isNotEmpty() && (title.isEmpty() || title.contains("messages", ignoreCase = true))) {
                    title = latestSender
                }
            }
        } catch (_: Exception) {
        }

        if (title.isEmpty() && text.isEmpty()) return

        val appName = resolveAppLabel(item.packageName)

        // 1. Incoming Phone Call Big Overlay (allowed even for ongoing ringing call notifications)
        if (PrefsStore.isForwardCalls(ctx) && isIncomingCall(item, appName, title, text)) {
            activeCallKey = item.key
            executor.execute {
                LanGuard.postOverlayToKindle(
                    ip = ip,
                    port = port,
                    token = token,
                    type = "call",
                    action = "show",
                    badge = "INCOMING CALL",
                    title = title.ifEmpty { "Incoming Call" },
                    subtitle = text.ifEmpty { appName },
                    meta = "$appName · LOCAL WI-FI"
                )
            }
            return
        }

        // Skip ongoing status notifications (e.g. VPN, downloads, media bar) for standard alerts
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        // Strict explicit allowlist: ONLY forward apps the user personally ticked
        val allowed = PrefsStore.getAllowedPackages(ctx)
        if (!allowed.contains(item.packageName)) return

        // First line of defense: drop OTP/2FA/Bank notifications on the phone before sending
        if (PrefsStore.isBlockOtp(ctx) && LanGuard.isSensitiveOtp(appName, item.packageName, title, text)) {
            return
        }

        // 2. Meeting Reminder Big Popup ("Starting in 5 min")
        if (PrefsStore.isForwardMeetings(ctx) && isMeetingReminder(item, appName, title, text)) {
            val minsMatch = Regex("""in\s+(\d+)\s*min""", RegexOption.IGNORE_CASE).find("$title $text")
            val badge = if (minsMatch != null) "STARTING IN ${minsMatch.groupValues[1]} MIN" else "MEETING REMINDER"
            executor.execute {
                LanGuard.postOverlayToKindle(
                    ip = ip,
                    port = port,
                    token = token,
                    type = "meeting",
                    action = "show",
                    badge = badge,
                    title = title.ifEmpty { "Upcoming Meeting" },
                    subtitle = text.ifEmpty { appName },
                    meta = "$appName · CALENDAR ALERT",
                    actionLabel = "ALL ALERTS",
                    actionTarget = "notifications"
                )
            }
            return
        }

        // Drop stale re-posted notifications (>2 min old) and identical re-posts so old alerts never cover new ones
        val nowMs = System.currentTimeMillis()
        val postTimeMs = if (item.postTime > 0L) item.postTime else nowMs
        if (nowMs - postTimeMs > 120_000L) return

        val dedupSig = "${item.key}|$title|$text"
        synchronized(recentSentSignatures) {
            val prevMs = recentSentSignatures[dedupSig]
            if (prevMs != null && (nowMs - prevMs) < 300_000L) return
            recentSentSignatures[dedupSig] = nowMs
            while (recentSentSignatures.size > 50) {
                val firstKey = recentSentSignatures.entries.iterator().next().key
                recentSentSignatures.remove(firstKey)
            }
        }

        // 3. Standard Local Wi-Fi Notification Popup & Inbox
        val postTsSec = postTimeMs / 1000L
        executor.execute {
            LanGuard.postNotificationToKindle(
                ip = ip,
                port = port,
                token = token,
                appName = appName,
                title = title.ifEmpty { appName },
                body = text,
                postTsSec = postTsSec
            )
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        if (activeCallKey != null && (item.key == activeCallKey || item.notification.category == Notification.CATEGORY_CALL)) {
            activeCallKey = null
            val ctx = applicationContext
            val ip = PrefsStore.getKindleIp(ctx)
            val port = PrefsStore.getKindlePort(ctx)
            val token = PrefsStore.getToken(ctx)
            if (LanGuard.isPrivateLanIpv4(ip) && token.length >= 8) {
                executor.execute {
                    LanGuard.postOverlayToKindle(
                        ip = ip,
                        port = port,
                        token = token,
                        type = "call",
                        action = "dismiss"
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopMediaSyncLoop()
        mediaScheduler.shutdownNow()
        executor.shutdownNow()
    }
}
