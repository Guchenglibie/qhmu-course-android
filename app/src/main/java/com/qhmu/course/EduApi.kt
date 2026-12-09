package com.qhmu.course

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher

open class EduException(message: String) : Exception(message)

/** 登录需要（重新）输入图片验证码。UI 收到后展示验证码输入框并刷新图片。 */
class CaptchaRequiredException(message: String) : EduException(message)

/** 一次登录拉取的结果：课表 + 学期列表 + 教务当前学期 id。 */
data class FetchResult(
    val doc: KBDoc,
    val semesters: List<SemesterInfo>,
    val currentSemesterId: Int
)

private class MemoryCookieJar : CookieJar {
    private val store = ArrayList<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        for (cookie in cookies) {
            store.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
            store.add(cookie)
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        store.removeAll { it.expiresAt < now }
        return store.filter { it.matches(url) }
    }
}

object EduApi {
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
    private const val LOGIN_URL =
        "https://cas.qhmu.edu.cn/cas/login?service=https://jwxt.qhmu.edu.cn/eams/homeExt.action"
    private const val PUBLIC_KEY_URL = "https://cas.qhmu.edu.cn/cas/jwt/publicKey"
    private const val CAPTCHA_URL = "https://cas.qhmu.edu.cn/cas/captcha.jpg"

    // 验证码与登录 POST 必须共用同一会话（cookie jar）+ 同一 execution token，
    // 所以把最近一次登录尝试的 client/token 留住，供 fetchCaptcha 复用。
    private val sessionLock = Any()
    private var sessionClient: OkHttpClient? = null
    private var pendingExecution: String? = null

    /** 高级设置：从课表数据地址（JSON 直链）拉取，不登录教务。 */
    suspend fun fetchFromUrl(url: String): KBDoc = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url.trim())
            .header("User-Agent", UA)
            .build()
        val body = newClient().newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw EduException("数据地址请求失败（${response.code}）")
            }
            response.body?.string() ?: throw EduException("数据地址返回为空")
        }
        KBDoc.fromJson(body) ?: throw EduException("数据地址返回的不是课表 JSON")
    }

    /** 退出登录/登录成功后丢弃会话，下次重新建。 */
    fun resetSession() {
        synchronized(sessionLock) {
            sessionClient = null
            pendingExecution = null
        }
    }

    private fun extractExecution(html: String): String? =
        Regex("""name="execution"\s+value="([^"]+)"""").find(html)?.groupValues?.get(1)
    private const val COURSE_TABLE_PAGE = "https://jwxt.qhmu.edu.cn/eams/courseTableForStd.action"
    private const val COURSE_TABLE_ACTION =
        "https://jwxt.qhmu.edu.cn/eams/courseTableForStd!courseTable.action"

    // 学期列表接口（2026-12-09 实测）：返回 JS 风格对象，
    // semesters:{y13:[{id:322,schoolYear:"2026-2027",name:"1"}, …]}
    private const val SEMESTER_LIST_URL =
        "https://jwxt.qhmu.edu.cn/eams/dataQuery.action?dataType=semesterCalendar"

    private fun newClient(): OkHttpClient = OkHttpClient.Builder()
        .cookieJar(MemoryCookieJar())
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun get(client: OkHttpClient, url: String): Pair<String, String> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string() ?: ""
            return body to response.request.url.toString()
        }
    }

    private fun encryptPassword(password: String, pem: String): String {
        val base64 = pem
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replace("\\s".toRegex(), "")
        val keyBytes = Base64.getDecoder().decode(base64)
        val publicKey = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(keyBytes))
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        val encrypted = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
        return "__RSA__" + Base64.getEncoder().encodeToString(encrypted)
    }

    /**
     * 拉取验证码图片（JPEG 字节）。复用最近一次登录尝试的会话；
     * 若还没有会话，先打开登录页建立会话并拿到 execution token。
     */
    suspend fun fetchCaptcha(): ByteArray = withContext(Dispatchers.IO) {
        val client = synchronized(sessionLock) { sessionClient } ?: newClient().also {
            synchronized(sessionLock) { sessionClient = it }
        }
        if (synchronized(sessionLock) { pendingExecution } == null) {
            val (loginPage, _) = get(client, LOGIN_URL)
            val execution = extractExecution(loginPage)
                ?: throw EduException("登录页打开失败，请检查网络后重试")
            synchronized(sessionLock) { pendingExecution = execution }
        }
        val request = Request.Builder()
            .url("$CAPTCHA_URL?r=${System.currentTimeMillis()}")
            .header("User-Agent", UA)
            .header("Referer", LOGIN_URL)
            .build()
        client.newCall(request).execute().use { response ->
            val bytes = response.body?.bytes()
            if (!response.isSuccessful || bytes == null || bytes.isEmpty()) {
                throw EduException("验证码图片加载失败，点击图片重试")
            }
            bytes
        }
    }

    /**
     * 登录统一认证并拉取课表。[semesterId] 为空时拉教务当前学期，
     * 否则按所选学期拉（校历随学期切换）。同一次登录顺带刷新学期列表。
     * 失败抛 EduException（中文提示）；需要验证码时抛
     * CaptchaRequiredException，UI 应展示验证码并用 [fetchCaptcha]
     * 拉图（同一会话），再带 captcha 重试。
     */
    suspend fun loginAndFetch(
        username: String,
        password: String,
        captcha: String? = null,
        semesterId: Int? = null
    ): FetchResult =
        withContext(Dispatchers.IO) {
            // 带验证码重试时必须复用拉验证码图片的会话和 token，不能重开登录页。
            val reuse = if (!captcha.isNullOrBlank()) {
                synchronized(sessionLock) {
                    val c = sessionClient
                    val e = pendingExecution
                    if (c != null && e != null) c to e else null
                }
            } else {
                null
            }
            val client: OkHttpClient
            val execution: String
            if (reuse != null) {
                client = reuse.first
                execution = reuse.second
            } else {
                client = newClient()
                val (loginPage, _) = get(client, LOGIN_URL)
                execution = extractExecution(loginPage)
                    ?: throw EduException("登录页打开失败，请检查网络后重试")
                synchronized(sessionLock) {
                    sessionClient = client
                    pendingExecution = execution
                }
            }

            val (pem, _) = get(client, PUBLIC_KEY_URL)
            val encryptedPassword = try {
                encryptPassword(password, pem)
            } catch (e: Exception) {
                throw EduException("密码加密失败，请重试")
            }

            val form = FormBody.Builder()
                .add("username", username)
                .add("password", encryptedPassword)
                .add("captcha", captcha?.trim() ?: "")
                .add("currentMenu", "1")
                .add("failN", "-1")
                .add("mfaState", "")
                .add("execution", execution)
                .add("_eventId", "submit")
                .add("geolocation", "")
                .add("fpVisitorId", "")
                .build()
            val loginRequest = Request.Builder()
                .url(LOGIN_URL)
                .header("User-Agent", UA)
                .post(form)
                .build()
            val (loginResultPage, finalUrl) =
                client.newCall(loginRequest).execute().use { response ->
                    (response.body?.string() ?: "") to response.request.url.toString()
                }
            if (finalUrl.contains("cas/login")) {
                // 保留本会话供拉验证码图片；token 可能轮换，从失败页重新提取。
                synchronized(sessionLock) {
                    sessionClient = client
                    extractExecution(loginResultPage)?.let { pendingExecution = it }
                }
                throw captchaOrLoginError(loginResultPage, captchaSupplied = !captcha.isNullOrBlank())
            }
            resetSession()

            val (tablePage, _) = get(client, COURSE_TABLE_PAGE)
            val currentSemesterId = Regex("""semesterCalendar\(\{[^}]*value:"(\d+)"""")
                .find(tablePage)?.groupValues?.get(1)?.toIntOrNull()
                ?: throw EduException("没找到学期信息，教务系统可能改版了")
            val ids = Regex("""addInput\(form,"ids","(\d+)"\)""")
                .find(tablePage)?.groupValues?.get(1)
                ?: throw EduException("没找到学生信息，教务系统可能改版了")
            val targetSemesterId = semesterId ?: currentSemesterId

            // 校历紧跟课表页之后拉（与服务器抓取脚本同顺序，已实测可用），
            // 学期列表放最后拉，互不干扰。
            val (calendarPage, _) = get(
                client,
                "https://jwxt.qhmu.edu.cn/eams/schoolCalendar!search.action" +
                    "?semester.id=$targetSemesterId"
            )
            val calendar = parseCalendar(calendarPage)

            val tableForm = FormBody.Builder()
                .add("ignoreHead", "1")
                .add("setting.kind", "std")
                .add("startWeek", "")
                .add("semester.id", targetSemesterId.toString())
                .add("ids", ids)
                .build()
            val tableRequest = Request.Builder()
                .url(COURSE_TABLE_ACTION)
                .header("User-Agent", UA)
                .header("Referer", COURSE_TABLE_PAGE)
                .post(tableForm)
                .build()
            val tableHtml = client.newCall(tableRequest).execute().use { response ->
                response.body?.string() ?: ""
            }

            val entries = parseTimetable(tableHtml)
            if (entries.isEmpty()) {
                throw EduException(
                    if (targetSemesterId == currentSemesterId) {
                        "课表是空的，可能本学期还没排课"
                    } else {
                        "该学期还没有排课，可能还没公布，已保留当前课表"
                    }
                )
            }
            if (calendar == null) {
                throw EduException("没找到该学期的校历，可能还没公布，已保留当前课表")
            }

            // 学期列表：拉不到不影响课表本身，返回空列表由上层保留旧缓存。
            val semesters = try {
                val (listPage, _) = get(client, SEMESTER_LIST_URL)
                parseSemesterList(listPage)
            } catch (e: Exception) {
                emptyList()
            }
            val semesterLabel = semesters.firstOrNull { it.id == targetSemesterId }?.label
                ?: calendar.first

            FetchResult(
                doc = KBDoc(
                    semester = semesterLabel,
                    week1Monday = calendar.second.toString(),
                    totalWeeks = calendar.third,
                    fetched = LocalDate.now(ShanghaiZone).toString(),
                    entries = entries,
                    semesterId = targetSemesterId
                ),
                semesters = semesters,
                currentSemesterId = currentSemesterId
            )
        }

    /** 解析 dataQuery 学期列表：{id:322,schoolYear:"2026-2027",name:"1"} */
    private fun parseSemesterList(text: String): List<SemesterInfo> =
        Regex("""\{id:(\d+),schoolYear:"(\d{4}-\d{4})",name:"(\d+)"\}""")
            .findAll(text)
            .mapNotNull { m ->
                m.groupValues[1].toIntOrNull()?.let { id ->
                    SemesterInfo(id, m.groupValues[2], m.groupValues[3])
                }
            }
            .distinctBy { it.id }
            .sortedByDescending { it.id }
            .toList()

    /**
     * 解析校历页：返回 (学期标签?, 第1周周一, 总周数)。
     * 主格式（已实测）：<td>2026-2027 1</td> … Aug 31, 2026~Jan 15, 2027 (20)
     * 另兼容 ISO 日期写法，解析不到返回 null。
     */
    private fun parseCalendar(html: String): Triple<String?, LocalDate, Int>? {
        val label = Regex("""(\d{4}-\d{4})\s+(\d)\s*</td>""").find(html)?.let {
            "${it.groupValues[1]}-${it.groupValues[2]}"
        }
        val en = Regex(
            """([A-Z][a-z]{2} \d{1,2}, \d{4})~([A-Z][a-z]{2} \d{1,2}, \d{4})\s*\((\d+)\)"""
        ).find(html)
        if (en != null) {
            return try {
                val fmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
                Triple(
                    label,
                    LocalDate.parse(en.groupValues[1], fmt),
                    en.groupValues[3].toIntOrNull() ?: 20
                )
            } catch (e: Exception) {
                null
            }
        }
        val iso = Regex(
            """(\d{4}-\d{2}-\d{2})\s*[~至]\s*(\d{4}-\d{2}-\d{2})\s*[（(](\d+)[）)]"""
        ).find(html)
        if (iso != null) {
            return try {
                Triple(
                    label,
                    LocalDate.parse(iso.groupValues[1]),
                    iso.groupValues[3].toIntOrNull() ?: 20
                )
            } catch (e: Exception) {
                null
            }
        }
        return null
    }

    /**
     * 登录失败页分析。验证码在失败 3 次后出现（captchaSkipN=3），
     * 服务端计数跨会话累计，本地无法确知当前次数，所以任何登录失败都
     * 信号 UI 展示验证码（填对验证码不影响正常登录），文案按标记区分：
     * 验证码错误 / 明确要求验证码（isCaptchaShow、failN>=3）/ 疑似密码错误。
     */
    private fun captchaOrLoginError(html: String, captchaSupplied: Boolean): EduException {
        // 先剥掉脚本，避免页面 JS 里的文案误判；再提取服务端给出的错误原因。
        val text = html
            .replace(Regex("""(?s)<script.*?</script>"""), " ")
            .replace(Regex("""<[^>]+>"""), " ")
        val serverMsg = Regex(
            """(用户名或密码错误|学号或密码错误|密码错误|账号不存在|用户不存在|验证码错误|验证码不正确|验证码已过期|账号已被锁定|登录失败[^，。]{0,20})"""
        ).find(text)?.groupValues?.get(1)
        val captchaWrong = serverMsg != null && serverMsg.contains("验证码")
        if (captchaWrong) {
            return CaptchaRequiredException("验证码错误，请重新输入")
        }
        val captchaShown = Regex("""isCaptchaShow\D{0,12}(true|1)""").containsMatchIn(html)
        val failN = Regex("""name="failN"[^>]*value="(-?\d+)"""").find(html)
            ?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("""failN["']?\s*[:=]\s*["']?(-?\d+)""").find(html)
                ?.groupValues?.get(1)?.toIntOrNull()
        val reason = serverMsg ?: "学号或密码不对"
        return when {
            captchaShown || (failN != null && failN >= 3) ->
                CaptchaRequiredException(
                    if (captchaSupplied) {
                        "登录失败：$reason，请输入新的验证码后重试"
                    } else {
                        "登录失败次数较多，请输入验证码后重试"
                    }
                )
            captchaSupplied ->
                CaptchaRequiredException("登录失败：$reason，请输入新的验证码后重试")
            else ->
                CaptchaRequiredException("登录失败：$reason。如已多次失败，请输入验证码后重试")
        }
    }

    private data class Person(val id: String, val name: String, val lab: Boolean)

    private fun parsePeople(segment: String): List<Person> =
        Regex("""\{id:(\d+),name:"([^"]+)",lab:(true|false)""")
            .findAll(segment)
            .map { Person(it.groupValues[1], it.groupValues[2], it.groupValues[3] == "true") }
            .toList()

    private fun parseTimetable(html: String): List<KBEntry> {
        val blocks = html.split("var teachers =")
        if (blocks.size < 2) return emptyList()

        val courseNameRegex = Regex("""courseName \+= "([^"]*)";""")
        val activityRegex = Regex(
            """new TaskActivity\(actTeacherId\.join\(','\),actTeacherName\.join\(','\),"([^"]*)",courseName\+"[^"]*","[^"]*","([^"]*)","([01]{53})""""
        )
        val placementRegex = Regex("""index =(\d+)\*unitCount\+(\d+);""")

        // key -> entry（weeks 可变累积）
        class MutableEntry(
            val course: String,
            val code: String?,
            val teachers: List<String>,
            val room: String,
            val weekday: Int,
            val units: List<Int>,
            val weeks: MutableSet<Int>
        )

        val merged = LinkedHashMap<String, MutableEntry>()

        for (block in blocks.drop(1)) {
            val course = courseNameRegex.find(block)?.groupValues?.get(1) ?: continue
            val activity = activityRegex.find(block) ?: continue
            val code = activity.groupValues[1].ifBlank { null }
            val room = activity.groupValues[2]
            val bitmap = activity.groupValues[3]
            val weeks = bitmap.indices.filter { bitmap[it] == '1' }

            val actTeachersIndex = block.indexOf("var actTeachers")
            val teachersSegment =
                if (actTeachersIndex >= 0) block.substring(0, actTeachersIndex) else block
            val actSegment =
                if (actTeachersIndex >= 0) block.substring(actTeachersIndex) else ""
            val teachers = parsePeople(teachersSegment)
            val teacherIds = teachers.map { it.id }.toSet()
            val actTeachers = parsePeople(actSegment)
                .filter { !(it.lab && it.id !in teacherIds) }
            val teacherNames = (if (actTeachers.isNotEmpty()) actTeachers else teachers)
                .map { it.name }
                .distinct()

            val placements = HashMap<Int, MutableSet<Int>>()
            for (match in placementRegex.findAll(block)) {
                val weekday = match.groupValues[1].toIntOrNull() ?: continue
                val unit = match.groupValues[2].toIntOrNull() ?: continue
                placements.getOrPut(weekday) { mutableSetOf() }.add(unit)
            }

            for ((weekday, unitsSet) in placements) {
                val units = unitsSet.sorted()
                val key = listOf(
                    course, code ?: "", teacherNames.joinToString(","), room,
                    weekday.toString(), units.joinToString(",")
                ).joinToString("|")
                val existing = merged[key]
                if (existing != null) {
                    existing.weeks.addAll(weeks)
                } else {
                    merged[key] = MutableEntry(
                        course, code, teacherNames, room, weekday, units,
                        weeks.toMutableSet()
                    )
                }
            }
        }

        return merged.values.map {
            KBEntry(
                course = it.course,
                code = it.code,
                teachers = it.teachers,
                room = it.room,
                weekday = it.weekday,
                units = it.units,
                weeks = it.weeks.sorted()
            )
        }.sortedWith(compareBy({ it.weekday }, { it.firstUnit }, { it.course }))
    }
}
