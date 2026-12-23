package com.paperdesk.bridge

import android.content.Context

object PrefsStore {
    private const val FILE_NAME = "paperdesk_bridge_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_BLOCK_OTP = "block_otp"
    private const val KEY_WIFI_ONLY = "wifi_only"
    private const val KEY_KINDLE_IP = "kindle_ip"
    private const val KEY_KINDLE_PORT = "kindle_port"
    private const val KEY_TOKEN = "pairing_token"
    private const val KEY_ALLOWED_PACKAGES = "allowed_packages"
    private const val KEY_FORWARD_CALLS = "forward_calls"
    private const val KEY_FORWARD_MEETINGS = "forward_meetings"
    private const val KEY_SYNC_MEDIA = "sync_media"
    private const val KEY_SYNC_PHONE_BATTERY = "sync_phone_battery"
    private const val KEY_SYNC_CALENDAR = "sync_calendar"

    const val DEFAULT_PORT = 8088
    const val DEFAULT_TOKEN = "pd_UTteWp3ZRw8WXBbD8NrWQL4b"
    const val DEFAULT_BLOCK_OTP = true

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)
    fun setEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, value).apply()
    }

    fun isBlockOtp(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BLOCK_OTP, DEFAULT_BLOCK_OTP)
    fun setBlockOtp(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_BLOCK_OTP, value).apply()
    }

    fun isWifiOnly(context: Context): Boolean = prefs(context).getBoolean(KEY_WIFI_ONLY, true)
    fun setWifiOnly(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_WIFI_ONLY, value).apply()
    }

    fun isForwardCalls(context: Context): Boolean = prefs(context).getBoolean(KEY_FORWARD_CALLS, true)
    fun setForwardCalls(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_FORWARD_CALLS, value).apply()
    }

    fun isForwardMeetings(context: Context): Boolean = prefs(context).getBoolean(KEY_FORWARD_MEETINGS, true)
    fun setForwardMeetings(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_FORWARD_MEETINGS, value).apply()
    }

    fun isSyncMedia(context: Context): Boolean = prefs(context).getBoolean(KEY_SYNC_MEDIA, true)
    fun setSyncMedia(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_SYNC_MEDIA, value).apply()
    }

    fun isSyncPhoneBattery(context: Context): Boolean = prefs(context).getBoolean(KEY_SYNC_PHONE_BATTERY, true)
    fun setSyncPhoneBattery(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_SYNC_PHONE_BATTERY, value).apply()
    }

    fun isSyncCalendar(context: Context): Boolean = prefs(context).getBoolean(KEY_SYNC_CALENDAR, false)
    fun setSyncCalendar(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_SYNC_CALENDAR, value).apply()
    }

    fun getKindleIp(context: Context): String =
        prefs(context).getString(KEY_KINDLE_IP, "")?.trim().orEmpty()
    fun setKindleIp(context: Context, ip: String) {
        prefs(context).edit().putString(KEY_KINDLE_IP, ip.trim()).apply()
    }

    fun getKindlePort(context: Context): Int =
        prefs(context).getInt(KEY_KINDLE_PORT, DEFAULT_PORT).coerceIn(1024, 65535)
    fun setKindlePort(context: Context, port: Int) {
        prefs(context).edit().putInt(KEY_KINDLE_PORT, port.coerceIn(1024, 65535)).apply()
    }

    fun getToken(context: Context): String =
        prefs(context).getString(KEY_TOKEN, DEFAULT_TOKEN)?.trim().orEmpty()
    fun setToken(context: Context, token: String) {
        prefs(context).edit().putString(KEY_TOKEN, token.trim()).apply()
    }

    fun getAllowedPackages(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_ALLOWED_PACKAGES, emptySet())?.toSet() ?: emptySet()
    fun setAllowedPackages(context: Context, packages: Set<String>) {
        prefs(context).edit().putStringSet(KEY_ALLOWED_PACKAGES, packages.toSet()).apply()
    }
}
