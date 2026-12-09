package com.qhmu.course.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qhmu.course.CaptchaRequiredException
import com.qhmu.course.EduApi
import com.qhmu.course.EduException
import com.qhmu.course.FetchResult
import com.qhmu.course.KBDoc
import com.qhmu.course.SemesterInfo
import com.qhmu.course.Store
import com.qhmu.course.Update
import com.qhmu.course.UpdateInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppState(context: Context) {
    val store = Store(context)

    init {
        ThemeState.theme = try {
            AppTheme.valueOf(store.themeName)
        } catch (e: Exception) {
            AppTheme.GLASS
        }
    }

    fun setTheme(theme: AppTheme) {
        ThemeState.theme = theme
        store.themeName = theme.name
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var doc by mutableStateOf<KBDoc?>(store.cachedDoc)
    var busy by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var lastFetchEpoch by mutableStateOf(store.lastFetchEpoch)

    /** 是否需要在登录卡里展示验证码输入（登录失败后置 true，成功后清除）。 */
    var captchaRequired by mutableStateOf(false)
    /** 验证码图片 JPEG 字节；新字节数组赋值即触发重组。 */
    var captchaImage by mutableStateOf<ByteArray?>(null)
    var captchaLoading by mutableStateOf(false)

    val loggedIn: Boolean get() = store.hasCredentials()

    /** 学期列表（最近的在前）；登录拉取后更新，平时用缓存。 */
    var semesters by mutableStateOf<List<SemesterInfo>>(store.semesterList)
    /** 当前展示的学期 id；0 表示跟随教务当前学期。 */
    var selectedSemesterId by mutableStateOf(store.selectedSemesterId)
    /** 教务认定的当前学期 id；0 表示未知。 */
    var currentSemesterId by mutableStateOf(store.currentSemesterId)

    /** 把一次登录拉取的结果落到状态与缓存。 */
    private fun applyResult(result: FetchResult) {
        doc = result.doc
        store.saveDoc(result.doc)
        result.doc.semesterId?.let {
            selectedSemesterId = it
            store.selectedSemesterId = it
        }
        if (result.semesters.isNotEmpty()) {
            semesters = result.semesters
            store.semesterList = result.semesters
        }
        if (result.currentSemesterId > 0) {
            currentSemesterId = result.currentSemesterId
            store.currentSemesterId = result.currentSemesterId
        }
        val now = System.currentTimeMillis()
        store.lastFetchEpoch = now
        lastFetchEpoch = now
        errorMessage = null
        captchaRequired = false
        captchaImage = null
    }

    /**
     * 切换学期：有该学期缓存先立刻显示，再用保存的凭证登录拉最新。
     * 数据地址模式下只有一个学期的 JSON，不支持切换。
     */
    fun switchSemester(semester: SemesterInfo) {
        if (busy) return
        if (dataUrl.isNotBlank()) {
            errorMessage = "数据地址模式只有一个学期，切换学期请清空数据地址后用教务登录"
            return
        }
        if (semester.id == selectedSemesterId && doc?.semesterId == semester.id) return
        store.docForSemester(semester.id)?.let { cached ->
            doc = cached
            selectedSemesterId = semester.id
            store.selectedSemesterId = semester.id
        }
        val username = store.username
        val password = store.savedPassword()
        if (username.isBlank() || password == null) {
            errorMessage = "还没有保存登录信息，请先在设置里登录"
            return
        }
        busy = true
        scope.launch {
            try {
                val result = EduApi.loginAndFetch(username, password, null, semester.id)
                applyResult(result)
                notice = "已切换到 ${semester.displayLabel}"
            } catch (e: CaptchaRequiredException) {
                captchaRequired = true
                errorMessage = "切换学期需要验证码，请在上方登录卡里填验证码登录一次"
                refreshCaptcha()
            } catch (e: EduException) {
                errorMessage = e.message
            } catch (e: Exception) {
                errorMessage = "切换失败，请检查网络后重试"
            } finally {
                busy = false
            }
        }
    }

    /** 高级设置里填的课表数据地址；非空时刷新走它，不登录教务。 */
    var dataUrl by mutableStateOf(store.dataUrl)

    fun saveDataUrl(url: String) {
        dataUrl = url.trim()
        store.dataUrl = dataUrl
        if (dataUrl.isNotBlank()) refresh()
    }

    /** 拉/换一张验证码图片（与登录共用 EduApi 会话）。 */
    fun refreshCaptcha() {
        if (captchaLoading) return
        captchaLoading = true
        scope.launch {
            try {
                captchaImage = EduApi.fetchCaptcha()
            } catch (e: EduException) {
                errorMessage = e.message
            } catch (e: Exception) {
                errorMessage = "验证码图片加载失败，点击图片重试"
            } finally {
                captchaLoading = false
            }
        }
    }

    /** 用保存的凭证重新登录拉取；失败保留旧数据并提示。 */
    fun refresh(silent: Boolean = false) {
        if (busy) return
        val username = store.username
        val password = store.savedPassword()
        val url = dataUrl
        if (url.isBlank() && (username.isBlank() || password == null)) {
            if (!silent) errorMessage = "还没有保存登录信息，请先在设置里登录"
            return
        }
        busy = true
        scope.launch {
            try {
                if (url.isNotBlank()) {
                    val fresh = EduApi.fetchFromUrl(url)
                    doc = fresh
                    store.saveDoc(fresh)
                    fresh.semesterId?.let {
                        selectedSemesterId = it
                        store.selectedSemesterId = it
                        currentSemesterId = it
                        store.currentSemesterId = it
                    }
                    val now = System.currentTimeMillis()
                    store.lastFetchEpoch = now
                    lastFetchEpoch = now
                    errorMessage = null
                    captchaRequired = false
                    captchaImage = null
                } else {
                    val target = selectedSemesterId.takeIf { it > 0 }
                    applyResult(EduApi.loginAndFetch(username, password!!, null, target))
                }
                if (!silent) notice = "课表已更新"
            } catch (e: CaptchaRequiredException) {
                // 后台自动刷新不弹验证码 UI：保留旧课表，提示手动登录。
                // 手动刷新（设置页按钮）则直接展示验证码供填写。
                if (silent) {
                    notice = "自动刷新需要验证码，请到设置里手动登录一次"
                    errorMessage = "自动刷新需要验证码，已保留旧课表，请到设置里手动登录"
                } else {
                    captchaRequired = true
                    errorMessage = e.message
                    refreshCaptcha()
                }
            } catch (e: EduException) {
                errorMessage = if (doc != null) {
                    "刷新失败，已保留旧课表：${e.message}"
                } else {
                    e.message
                }
            } catch (e: Exception) {
                errorMessage = if (doc != null) {
                    "刷新失败，已保留旧课表，请检查网络"
                } else {
                    "拉取失败，请检查网络后重试"
                }
            } finally {
                busy = false
            }
        }
    }

    fun login(username: String, password: String, captcha: String? = null) {
        if (busy) return
        busy = true
        errorMessage = null
        scope.launch {
            try {
                val target = selectedSemesterId.takeIf { it > 0 }
                val result = EduApi.loginAndFetch(username, password, captcha, target)
                store.username = username
                store.savePassword(password)
                applyResult(result)
                notice = "登录成功，课表已更新"
            } catch (e: CaptchaRequiredException) {
                captchaRequired = true
                errorMessage = e.message
                refreshCaptcha()
            } catch (e: EduException) {
                errorMessage = e.message
            } catch (e: Exception) {
                errorMessage = "拉取失败，请检查网络后重试"
            } finally {
                busy = false
            }
        }
    }

    fun logout() {
        store.clearAll()
        EduApi.resetSession()
        doc = null
        semesters = emptyList()
        selectedSemesterId = 0
        currentSemesterId = 0
        dataUrl = ""
        lastFetchEpoch = 0L
        captchaRequired = false
        captchaImage = null
        errorMessage = null
        notice = "已退出登录"
    }

    /** 打开 app 时：有凭证且超过 6 小时或跨天，后台自动刷新（先显示缓存）。 */
    fun autoRefreshIfNeeded() {
        if (store.shouldAutoRefresh()) {
            refresh(silent = true)
        }
    }
}

private data class TabItem(val label: String, val icon: ImageVector)

@Composable
fun App() {
    val context = LocalContext.current
    val state = remember { AppState(context) }
    var tab by remember { mutableIntStateOf(0) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateProgress by remember { mutableStateOf<Float?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main) }

    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.1"
        } catch (e: Exception) {
            "1.0.1"
        }
    }

    LaunchedEffect(Unit) {
        state.autoRefreshIfNeeded()
        try {
            updateInfo = Update.check(versionName)
        } catch (e: Exception) {
            // 静默检查失败不打扰
        }
    }

    GlassBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    when (tab) {
                        0 -> if (ThemeState.isGlass) {
                            TodayScreen(state) { tab = 2 }
                        } else {
                            ThemedTodayScreen(state) { tab = 2 }
                        }
                        1 -> if (ThemeState.isGlass) {
                            WeekScreen(state)
                        } else {
                            ThemedWeekScreen(state)
                        }
                        else -> SettingsScreen(
                            state = state,
                            onCheckUpdate = {
                                scope.launch {
                                    try {
                                        val info = Update.check(versionName)
                                        if (info != null) {
                                            updateInfo = info
                                        } else {
                                            state.notice = "已经是最新版本"
                                        }
                                    } catch (e: Exception) {
                                        state.errorMessage = "检查更新失败，请检查网络"
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // 底部悬浮玻璃胶囊导航（图标+文字横排）
            val tabs = listOf(
                TabItem("今日", Icons.Filled.Home),
                TabItem("周课表", Icons.Filled.DateRange),
                TabItem("设置", Icons.Filled.Settings)
            )
            val pillShape = RoundedCornerShape(99.dp)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 18.dp)
                    .clip(pillShape)
                    .background(
                        if (ThemeState.isGlass) Color.White.copy(alpha = 0.10f)
                        else ThemeState.pal.text.copy(alpha = 0.08f)
                    )
                    .border(
                        1.dp,
                        if (ThemeState.isGlass) Color.White.copy(alpha = 0.20f)
                        else ThemeState.pal.text.copy(alpha = 0.10f),
                        pillShape
                    )
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                tabs.forEachIndexed { index, item ->
                    val selected = tab == index
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(pillShape)
                            .background(
                                when {
                                    !selected -> Color.Transparent
                                    ThemeState.isGlass -> Color.White.copy(alpha = 0.20f)
                                    else -> ThemeState.pal.tabOnBg
                                }
                            )
                            .pressable { tab = index }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = when {
                                !selected -> TextPrimary
                                ThemeState.isGlass -> Color(0xFF4DA3FF)
                                else -> ThemeState.pal.tabOnFg
                            }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.label,
                            color = when {
                                !selected -> TextPrimary
                                ThemeState.isGlass -> Color(0xFF4DA3FF)
                                else -> ThemeState.pal.tabOnFg
                            },
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }

    state.notice?.let { msg ->
        AlertDialog(
            onDismissRequest = { state.notice = null },
            title = { Text("提示") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { state.notice = null }) { Text("好") }
            }
        )
    }

    updateInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { if (updateProgress == null) updateInfo = null },
            title = { Text("发现新版本 ${info.version}") },
            text = {
                Column {
                    Text("当前版本 $versionName，是否下载更新？")
                    val progress = updateProgress
                    if (progress != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("下载中 ${(progress * 100).toInt()}%")
                    }
                    updateError?.let {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(it, color = Color(0xFFFF9F43))
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = updateProgress == null,
                    onClick = {
                        if (!Update.canInstall(context)) {
                            updateError = "请先允许本应用安装未知应用，授权后回来再点下载"
                            Update.openInstallPermissionSettings(context)
                            return@Button
                        }
                        updateError = null
                        updateProgress = 0f
                        scope.launch {
                            try {
                                val file = Update.downloadApk(context, info.downloadUrl) { p ->
                                    updateProgress = p
                                }
                                updateProgress = null
                                updateInfo = null
                                Update.installApk(context, file)
                            } catch (e: Exception) {
                                updateProgress = null
                                updateError = e.message ?: "下载失败，请重试"
                            }
                        }
                    }
                ) { Text("下载并安装") }
            },
            dismissButton = {
                TextButton(
                    enabled = updateProgress == null,
                    onClick = { updateInfo = null }
                ) { Text("稍后") }
            }
        )
    }
}
