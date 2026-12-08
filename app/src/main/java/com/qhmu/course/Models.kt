package com.qhmu.course

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

val ShanghaiZone: ZoneId = ZoneId.of("Asia/Shanghai")

val PeriodTimes: List<Pair<String, String>> = listOf(
    "08:30" to "09:15",
    "09:25" to "10:10",
    "10:30" to "11:15",
    "11:25" to "12:10",
    "14:10" to "14:55",
    "15:05" to "15:50",
    "16:10" to "16:55",
    "17:05" to "17:50",
    "19:00" to "19:45",
    "19:55" to "20:40"
)

data class KBEntry(
    val course: String,
    val code: String?,
    val teachers: List<String>,
    val room: String,
    val weekday: Int, // 0=周一 … 6=周日
    val units: List<Int>, // 节次，0 起
    val weeks: List<Int> // 教学周
) {
    val firstUnit: Int get() = units.minOrNull() ?: 0
    val shortName: String
        get() = when (course) {
            "土壤科学与土地管理" -> "土壤学"
            "毛泽东思想和中国特色社会主义理论体系概论" -> "毛概"
            "职业能力提升规划" -> "职业规划"
            else -> course
        }
    val roomShort: String
        get() = room
            .replace("(东序校区(东))", "")
            .replace("(文实校区)", "")
            .trim()
}

data class KBDoc(
    val semester: String?,
    val week1Monday: String, // ISO yyyy-MM-dd
    val totalWeeks: Int,
    val fetched: String?,
    val entries: List<KBEntry>
) {
    fun toJson(): String {
        val root = JSONObject()
        root.put("semester", semester ?: JSONObject.NULL)
        root.put("week1_monday", week1Monday)
        root.put("total_weeks", totalWeeks)
        root.put("fetched", fetched ?: JSONObject.NULL)
        val arr = JSONArray()
        for (e in entries) {
            val o = JSONObject()
            o.put("course", e.course)
            o.put("code", e.code ?: JSONObject.NULL)
            o.put("teachers", JSONArray(e.teachers))
            o.put("room", e.room)
            o.put("weekday", e.weekday)
            o.put("units", JSONArray(e.units))
            o.put("weeks", JSONArray(e.weeks))
            arr.put(o)
        }
        root.put("entries", arr)
        return root.toString()
    }

    companion object {
        fun fromJson(text: String): KBDoc? = try {
            val root = JSONObject(text)
            val arr = root.getJSONArray("entries")
            val entries = ArrayList<KBEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                entries.add(
                    KBEntry(
                        course = o.getString("course"),
                        code = if (o.isNull("code")) null else o.optString("code"),
                        teachers = jsonStringList(o.optJSONArray("teachers")),
                        room = o.optString("room"),
                        weekday = o.getInt("weekday"),
                        units = jsonIntList(o.optJSONArray("units")),
                        weeks = jsonIntList(o.optJSONArray("weeks"))
                    )
                )
            }
            KBDoc(
                semester = if (root.isNull("semester")) null else root.optString("semester"),
                week1Monday = root.getString("week1_monday"),
                totalWeeks = root.optInt("total_weeks", 20),
                fetched = if (root.isNull("fetched")) null else root.optString("fetched"),
                entries = entries
            )
        } catch (e: Exception) {
            null
        }

        private fun jsonStringList(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).map { arr.optString(it) }
        }

        private fun jsonIntList(arr: JSONArray?): List<Int> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).map { arr.optInt(it) }
        }
    }
}

data class DayClass(
    val entry: KBEntry,
    val startText: String,
    val endText: String,
    val startMin: Int,
    val endMin: Int
)

object Schedule {
    fun today(): LocalDate = LocalDate.now(ShanghaiZone)

    /** 周一=0 … 周日=6 */
    fun weekdayIndex(date: LocalDate): Int = date.dayOfWeek.value - 1

    fun weekNumber(doc: KBDoc, date: LocalDate): Int {
        val week1 = LocalDate.parse(doc.week1Monday)
        val days = ChronoUnit.DAYS.between(week1, date)
        return (days / 7 + 1).toInt()
    }

    fun mondayOfWeek(doc: KBDoc, week: Int): LocalDate =
        LocalDate.parse(doc.week1Monday).plusDays(((week - 1) * 7).toLong())

    fun minutes(hm: String): Int {
        val parts = hm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    fun classes(doc: KBDoc, weekday: Int, week: Int): List<DayClass> =
        doc.entries
            .filter { it.weekday == weekday && it.weeks.contains(week) }
            .mapNotNull { e ->
                val first = e.units.minOrNull() ?: return@mapNotNull null
                val last = e.units.maxOrNull() ?: return@mapNotNull null
                if (first !in PeriodTimes.indices || last !in PeriodTimes.indices) {
                    return@mapNotNull null
                }
                val start = PeriodTimes[first].first
                val end = PeriodTimes[last].second
                DayClass(e, start, end, minutes(start), minutes(end))
            }
            .sortedBy { it.startMin }

    /** 教学周文本，如「第1-8周」或「第3,5,7周」 */
    fun weeksText(weeks: List<Int>): String {
        if (weeks.isEmpty()) return "—"
        val sorted = weeks.sorted()
        val ranges = ArrayList<String>()
        var start = sorted[0]
        var prev = sorted[0]
        for (w in sorted.drop(1)) {
            if (w == prev + 1) {
                prev = w
            } else {
                ranges.add(if (start == prev) "$start" else "$start-$prev")
                start = w
                prev = w
            }
        }
        ranges.add(if (start == prev) "$start" else "$start-$prev")
        return "第" + ranges.joinToString(",") + "周"
    }
}

fun courseColor(course: String): Color = when {
    course.contains("土壤") -> Color(0xFF2E9E5B)
    course.contains("综合英语") -> Color(0xFF3A7BD5)
    course.contains("公共政策") -> Color(0xFF8E5BD6)
    course.contains("毛泽东") || course.contains("毛概") -> Color(0xFFE08A2E)
    course.contains("职业") -> Color(0xFF1F9E8E)
    else -> {
        val palette = listOf(
            Color(0xFFD65B8E), Color(0xFF5B8ED6), Color(0xFF7BD63A),
            Color(0xFFD6B13A), Color(0xFF3AD6C8), Color(0xFFB13AD6)
        )
        palette[Math.floorMod(course.hashCode(), palette.size)]
    }
}
