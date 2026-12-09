package com.qhmu.course.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qhmu.course.DayClass
import com.qhmu.course.KBDoc
import com.qhmu.course.KBEntry
import com.qhmu.course.Schedule
import com.qhmu.course.ShanghaiZone
import kotlinx.coroutines.delay
import java.time.LocalDateTime

/** 按压回弹：按下去缩小 0.97，松手弹簧回弹（一个组件一个动词：按）。 */
fun Modifier.pressable(onClick: () -> Unit): Modifier = composedPressable(onClick)

@Composable
private fun Modifier.composedPressable(onClick: () -> Unit): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = Motion.press,
        label = "pressScale"
    )
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    try { awaitRelease() } finally { pressed = false }
                },
                onTap = { onClick() }
            )
        }
}

/** 入场：从下方淡入上浮，按序号错峰。 */
@Composable
fun AppearIn(index: Int, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 50L)
        shown = true
    }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = Motion.appear,
        label = "appear"
    )
    Box(
        modifier = Modifier
            .alpha(progress.coerceIn(0f, 1f))
            .offset(y = ((1f - progress) * 14).dp)
    ) { content() }
}

private val weekdayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

@Composable
fun ThemedTodayScreen(state: AppState, goSettings: () -> Unit) {
    val pal = ThemeState.pal
    var now by remember { mutableStateOf(LocalDateTime.now(ShanghaiZone)) }
    var detail by remember { mutableStateOf<KBEntry?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = LocalDateTime.now(ShanghaiZone)
        }
    }
    val doc = state.doc
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
            .padding(top = 28.dp, bottom = 110.dp)
    ) {
        val week = doc?.let { Schedule.weekNumber(it, now.toLocalDate()) } ?: 0
        Text("第 $week 周", color = pal.sub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                "${now.dayOfMonth}",
                color = pal.text, fontSize = 68.sp, fontWeight = FontWeight.ExtraBold
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.padding(bottom = 10.dp)) {
                Text(
                    "${now.monthValue}月 · ${weekdayNames[Schedule.weekdayIndex(now.toLocalDate())]}",
                    color = pal.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                )
                Text("青海民族大学", color = pal.sub, fontSize = 14.sp)
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(pal.text.copy(alpha = 0.14f))
        )
        Spacer(modifier = Modifier.height(20.dp))

        if (doc == null) {
            Text(
                if (state.busy) "正在加载课表…" else "还没有课表数据",
                color = pal.text, fontSize = 17.sp, fontWeight = FontWeight.Bold
            )
            if (!state.busy) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = goSettings) { Text("去设置登录拉取") }
            }
        } else {
            ThemedTodayContent(doc, now, pal) { detail = it }
        }
        state.errorMessage?.let {
            Spacer(modifier = Modifier.height(14.dp))
            Text(it, color = Color(0xFFFF9F43), fontSize = 13.sp)
        }
    }
    detail?.let { ThemedDetailDialog(it, pal) { detail = null } }
}

@Composable
private fun ThemedTodayContent(
    doc: KBDoc, now: LocalDateTime, pal: Palette, onDetail: (KBEntry) -> Unit
) {
    val today = now.toLocalDate()
    val week = Schedule.weekNumber(doc, today)
    val classes = Schedule.classes(doc, Schedule.weekdayIndex(today), week)
    val nowMin = now.hour * 60 + now.minute
    val current = classes.firstOrNull { it.startMin <= nowMin && nowMin < it.endMin }
    val next = classes.firstOrNull { it.startMin > nowMin }
    val focus = current ?: next

    if (classes.isEmpty()) {
        Text(
            if (week < 1) "还没开学" else "今日无课",
            color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold
        )
        return
    }
    if (focus != null) {
        AppearIn(0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable { onDetail(focus.entry) }
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(pal.accent)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (current != null) "正在上课" else "下一节",
                        color = pal.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        focus.entry.course, color = pal.text,
                        fontSize = 27.sp, fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "${focus.startText} – ${focus.endText} · ${focus.entry.roomShort}",
                        color = pal.sub, fontSize = 15.sp
                    )
                    if (focus.entry.teachers.isNotEmpty()) {
                        Text(
                            focus.entry.teachers.joinToString(" / "),
                            color = pal.sub, fontSize = 14.sp
                        )
                    }
                    if (current != null && focus.endMin > focus.startMin) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val progress = ((nowMin - focus.startMin).toFloat() /
                            (focus.endMin - focus.startMin).toFloat()).coerceIn(0f, 1f)
                        val animated by animateFloatAsState(
                            targetValue = progress,
                            animationSpec = Motion.page,
                            label = "progress"
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(pal.text.copy(alpha = 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animated.coerceIn(0f, 1f))
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(pal.accent)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        if (current != null) "还有 ${focus.endMin - nowMin} 分钟下课"
                        else "还有 ${focus.startMin - nowMin} 分钟上课",
                        color = pal.sub, fontSize = 13.sp
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(22.dp))
    } else {
        Text("今日课程已结束", color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
    }
    classes.forEachIndexed { i, c ->
        AppearIn(i + 1) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(pal.text.copy(alpha = 0.09f))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (c.endMin <= nowMin) 0.38f else 1f)
                        .pressable { onDetail(c.entry) }
                        .padding(vertical = 13.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(themedCourseColor(c.entry.course, pal))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.width(46.dp)) {
                        Text(c.startText, color = pal.sub, fontSize = 12.sp)
                        Text(c.endText, color = pal.sub, fontSize = 12.sp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            c.entry.course, color = pal.text,
                            fontSize = 16.sp, fontWeight = FontWeight.Bold
                        )
                        Text(
                            c.entry.roomShort +
                                if (next == c && current == null) " · 下一节" else "",
                            color = pal.sub, fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ThemedWeekScreen(state: AppState) {
    val pal = ThemeState.pal
    val doc = state.doc
    var detail by remember { mutableStateOf<KBEntry?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 28.dp, bottom = 110.dp)
    ) {
        if (doc == null) {
            Text("还没有课表数据，去「设置」登录拉取", color = pal.sub, fontSize = 15.sp)
        } else {
            ThemedWeekContent(doc, pal) { detail = it }
        }
    }
    detail?.let { ThemedDetailDialog(it, pal) { detail = null } }
}

@Composable
private fun ThemedWeekContent(doc: KBDoc, pal: Palette, onDetail: (KBEntry) -> Unit) {
    val today = LocalDateTime.now(ShanghaiZone).toLocalDate()
    val currentWeek = Schedule.weekNumber(doc, today)
    var week by remember {
        mutableIntStateOf(currentWeek.coerceIn(1, doc.totalWeeks.coerceAtLeast(1)))
    }
    var direction by remember { mutableIntStateOf(1) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "第 $week 周", color = pal.text,
            fontSize = 32.sp, fontWeight = FontWeight.ExtraBold
        )
        Spacer(modifier = Modifier.weight(1f))
        doc.semester?.let {
            Text("$it 学期", color = pal.sub, fontSize = 13.sp)
            Spacer(modifier = Modifier.width(10.dp))
        }
        WeekArrow("‹", pal) {
            direction = -1
            week = maxOf(week - 1, 1)
        }
        Spacer(modifier = Modifier.width(8.dp))
        WeekArrow("›", pal) {
            direction = 1
            week = minOf(week + 1, doc.totalWeeks.coerceAtLeast(1))
        }
    }
    Spacer(modifier = Modifier.height(14.dp))
    AnimatedContent(
        targetState = week,
        transitionSpec = {
            (slideInHorizontally(Motion.pressInt) { full -> direction * full / 3 } + fadeIn())
                .togetherWith(
                    slideOutHorizontally(Motion.pressInt) { full -> -direction * full / 3 } + fadeOut()
                )
        },
        label = "weekGrid"
    ) { shownWeek ->
        ThemedGrid(doc, shownWeek, pal, onDetail)
    }
}

@Composable
private fun WeekArrow(label: String, pal: Palette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(pal.text.copy(alpha = 0.08f))
            .pressable(onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ThemedGrid(doc: KBDoc, week: Int, pal: Palette, onDetail: (KBEntry) -> Unit) {
    val today = LocalDateTime.now(ShanghaiZone).toLocalDate()
    val isCurrentWeek = week == Schedule.weekNumber(doc, today)
    val todayWd = Schedule.weekdayIndex(today)
    val monday = Schedule.mondayOfWeek(doc, week)
    val names = listOf("一", "二", "三", "四", "五", "六", "日")
    val rowH = 52.dp

    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Spacer(modifier = Modifier.width(18.dp))
            for (wd in 0..6) {
                val highlighted = isCurrentWeek && wd == todayWd
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (highlighted) pal.accent else Color.Transparent)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "周${names[wd]}",
                        color = if (highlighted) pal.tabOnFg else pal.sub,
                        fontSize = 11.sp
                    )
                    Text(
                        monday.plusDays(wd.toLong()).dayOfMonth.toString(),
                        color = if (highlighted) pal.tabOnFg else pal.sub,
                        fontSize = 14.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(modifier = Modifier.width(18.dp)) {
                for (u in 0..9) {
                    Box(
                        modifier = Modifier.height(rowH),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Text(
                            "${u + 1}", color = pal.sub.copy(alpha = 0.7f),
                            fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
            for (wd in 0..6) {
                val classes = Schedule.classes(doc, wd, week)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(rowH * 10)
                ) {
                    for (c in classes) {
                        val height = rowH * c.entry.units.size - 4.dp
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = rowH * c.entry.firstUnit + 2.dp)
                                .height(height)
                                .clip(RoundedCornerShape(10.dp))
                                .background(themedCourseColor(c.entry.course, pal))
                                .pressable { onDetail(c.entry) }
                                .padding(4.dp)
                        ) {
                            Text(
                                c.entry.shortName, color = Color.White,
                                fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                maxLines = 3
                            )
                            Text(
                                c.entry.roomShort, color = Color.White.copy(alpha = 0.85f),
                                fontSize = 9.sp, maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemedDetailDialog(entry: KBEntry, pal: Palette, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = pal.bg,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(40.dp)
                        .background(themedCourseColor(entry.course, pal))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(entry.course, color = pal.text, fontWeight = FontWeight.ExtraBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailRow(
                    "时间",
                    "${weekdayNames[entry.weekday]} 第${entry.firstUnit + 1}-${entry.units.max() + 1}节",
                    pal
                )
                DetailRow("周次", Schedule.weeksText(entry.weeks), pal)
                DetailRow("教室", entry.room, pal)
                if (entry.teachers.isNotEmpty()) {
                    DetailRow("教师", entry.teachers.joinToString(" / "), pal)
                }
                entry.code?.let { DetailRow("课程代码", it, pal) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = pal.accent) }
        }
    )
}

@Composable
private fun DetailRow(k: String, v: String, pal: Palette) {
    Row {
        Text(k, color = pal.sub, fontSize = 14.sp, modifier = Modifier.width(72.dp))
        Text(v, color = pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** 设置页主题选择：六套，玻璃为原版。 */
@Composable
fun ThemePicker(state: AppState) {
    val pal = ThemeState.pal
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text("主题", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(12.dp))
        val themes = AppTheme.entries
        for (rowStart in themes.indices step 3) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (i in rowStart until minOf(rowStart + 3, themes.size)) {
                    val t = themes[i]
                    val selected = ThemeState.theme == t
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (selected) pal.text.copy(alpha = 0.14f)
                                else pal.text.copy(alpha = 0.05f)
                            )
                            .pressable { state.setTheme(t) }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ThemeSwatch(t)
                        Spacer(modifier = Modifier.height(7.dp))
                        Text(
                            t.label, color = TextPrimary, fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
            if (rowStart + 3 < themes.size) Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ThemeSwatch(theme: AppTheme) {
    if (theme == AppTheme.GLASS) {
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF2A4BD8), Color(0xFF7A3AD8), Color(0xFF0E7C86))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(width = 30.dp, height = 18.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.35f))
            )
        }
    } else {
        val pal = paletteOf(theme)
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(pal.bg)
                .border(1.dp, Color.Gray.copy(alpha = 0.3f), RoundedCornerShape(9.dp))
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(pal.accent)
            )
        }
    }
}
