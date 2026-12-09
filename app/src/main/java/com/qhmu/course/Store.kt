package com.qhmu.course

import android.content.Context
import android.content.SharedPreferences
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class Store(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("qhmu", Context.MODE_PRIVATE)

    /** 当前展示学期（用户在设置里选的）；0 表示还没选过，跟随教务当前学期。 */
    var selectedSemesterId: Int
        get() = prefs.getInt(KEY_SELECTED_SEMESTER, 0)
        set(value) = prefs.edit().putInt(KEY_SELECTED_SEMESTER, value).apply()

    /** 教务系统认定的当前学期 id（每次登录从课表页读到）；0 表示未知。 */
    var currentSemesterId: Int
        get() = prefs.getInt(KEY_CURRENT_SEMESTER, 0)
        set(value) = prefs.edit().putInt(KEY_CURRENT_SEMESTER, value).apply()

    /** 缓存的学期列表（登录后从 dataQuery 接口拉取）。 */
    var semesterList: List<SemesterInfo>
        get() = SemesterInfo.listFromJson(prefs.getString(KEY_SEMESTER_LIST, null))
        set(value) = prefs.edit()
            .putString(KEY_SEMESTER_LIST, SemesterInfo.listToJson(value)).apply()

    /**
     * 当前展示的课表：优先取所选学期的分学期缓存；
     * 没有分学期缓存时回退到旧版单缓存（升级前的 kb_json）。
     */
    var cachedDoc: KBDoc?
        get() {
            val selected = selectedSemesterId
            if (selected > 0) {
                docForSemester(selected)?.let { return it }
            }
            return prefs.getString(KEY_DOC, null)?.let { KBDoc.fromJson(it) }
        }
        set(value) {
            if (value == null) {
                prefs.edit().remove(KEY_DOC).apply()
            } else {
                saveDoc(value)
            }
        }

    fun docForSemester(semesterId: Int): KBDoc? =
        prefs.getString(KEY_DOC_PREFIX + semesterId, null)?.let { KBDoc.fromJson(it) }

    /** 按学期分开缓存，切换学期不互相覆盖；同时更新旧版单缓存作兜底。 */
    fun saveDoc(doc: KBDoc) {
        prefs.edit().apply {
            putString(KEY_DOC, doc.toJson())
            doc.semesterId?.let { putString(KEY_DOC_PREFIX + it, doc.toJson()) }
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
        private const val KEY_DOC_PREFIX = "kb_json_sem_"
        private const val KEY_SELECTED_SEMESTER = "selected_semester_id"
        private const val KEY_CURRENT_SEMESTER = "current_semester_id"
        private const val KEY_SEMESTER_LIST = "semester_list"
        private const val KEY_USERNAME = "username"
        private const val KEY_PASSWORD_ENC = "password_enc"
        private const val KEY_LAST_FETCH = "last_fetch_epoch"
        private const val KEY_DATA_URL = "data_url"
        private const val KEY_THEME = "app_theme"
        private const val SIX_HOURS_MS = 6L * 60 * 60 * 1000
    }
}
