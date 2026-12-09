package com.qhmu.course

import android.content.Context
import android.content.SharedPreferences
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class Store(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("qhmu", Context.MODE_PRIVATE)

    var cachedDoc: KBDoc?
        get() = prefs.getString(KEY_DOC, null)?.let { KBDoc.fromJson(it) }
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(KEY_DOC) else putString(KEY_DOC, value.toJson())
                apply()
            }
        }

    var username: String
        get() = prefs.getString(KEY_USERNAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_USERNAME, value).apply()

    /** 上次成功拉取课表的时间戳（毫秒），0 表示从未拉取。 */
    var lastFetchEpoch: Long
        get() = prefs.getLong(KEY_LAST_FETCH, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_FETCH, value).apply()

    fun savePassword(password: String) {
        prefs.edit().putString(KEY_PASSWORD_ENC, Crypto.encrypt(password)).apply()
    }

    fun savedPassword(): String? =
        prefs.getString(KEY_PASSWORD_ENC, null)?.let { Crypto.decrypt(it) }

    fun hasCredentials(): Boolean = username.isNotBlank() && savedPassword() != null

    var themeName: String
        get() = prefs.getString(KEY_THEME, "GLASS") ?: "GLASS"
        set(value) = prefs.edit().putString(KEY_THEME, value).apply()

    /** 高级设置：课表数据地址（JSON 直链）。填了就走它，不登录教务。 */
    var dataUrl: String
        get() = prefs.getString(KEY_DATA_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_DATA_URL, value).apply()

    /** 打开 app 时是否需要后台自动刷新：有数据源且（超过 6 小时或跨天）。 */
    fun shouldAutoRefresh(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!hasCredentials() && dataUrl.isBlank()) return false
        val last = lastFetchEpoch
        if (last <= 0L) return true
        if (nowMillis - last > SIX_HOURS_MS) return true
        val zone: ZoneId = ShanghaiZone
        val lastDay: LocalDate = Instant.ofEpochMilli(last).atZone(zone).toLocalDate()
        val today: LocalDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return lastDay != today
    }

    fun clearAll() {
        val theme = themeName
        prefs.edit().clear().putString(KEY_THEME, theme).apply()
    }

    companion object {
        private const val KEY_DOC = "kb_json"
        private const val KEY_USERNAME = "username"
        private const val KEY_PASSWORD_ENC = "password_enc"
        private const val KEY_LAST_FETCH = "last_fetch_epoch"
        private const val KEY_DATA_URL = "data_url"
        private const val KEY_THEME = "app_theme"
        private const val SIX_HOURS_MS = 6L * 60 * 60 * 1000
    }
}
