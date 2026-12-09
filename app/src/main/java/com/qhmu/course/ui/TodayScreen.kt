package com.qhmu.course.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qhmu.course.DayClass
import com.qhmu.course.KBDoc
import com.qhmu.course.Schedule
import com.qhmu.course.ShanghaiZone
import com.qhmu.course.courseColor
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(state: AppState, goSettings: () -> Unit) {
    var now by remember { mutableStateOf(LocalDateTime.now(ShanghaiZone)) }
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
            .padding(horizontal = 18.dp)
            .padding(top = 28.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        val dateText = now.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA))
        Text(dateText, color = TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text("今日课程", color = TextPrimary, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)

        if (doc == null) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        if (state.busy) "正在加载课表…" else "还没有课表数据",
                        color = TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!state.busy) {
                        Button(onClick = goSettings) { Text("去设置登录拉取") }
                    }
                }
            }
        } else {
            TodayContent(doc, now)
        }

        state.errorMessage?.let {
            Text(it, color = Color(0xFFFF9F43), fontSize = 13.sp)
        }
    }
}

@Composable
private fun TodayContent(doc: KBDoc, now: LocalDateTime) {
    val today = now.toLocalDate()
    val week = Schedule.weekNumber(doc, today)
    val weekday = Schedule.weekdayIndex(today)
    val classes = Schedule.classes(doc, weekday, week)
    val nowMin = now.hour * 60 + now.minute
    val current = classes.firstOrNull { it.startMin <= nowMin && nowMin < it.endMin }
    val next = classes.firstOrNull { it.startMin > nowMin }
    val focus = current ?: next

    Text(
        "第 $week 周 · 今日 ${classes.size} 节",
        color = TextSecondary,
        fontSize = 15.sp
    )

    if (focus != null) {
        AppearIn(0) { HeroCard(focus, current != null, nowMin) }
    } else {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                if (classes.isEmpty()) "今日无课，好好休息" else "今日课程已结束",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }

    classes.forEachIndexed { i, c ->
        AppearIn(i + 1) {
            ClassRow(c, past = c.endMin <= nowMin, isCurrent = current == c)
        }
    }
}

@Composable
private fun HeroCard(c: DayClass, isCurrent: Boolean, nowMin: Int) {
    val color = courseColor(c.entry.course)
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(
                        if (isCurrent) Color(0xFF2E9E5B).copy(alpha = 0.35f)
                        else Color(0xFF3A7BD5).copy(alpha = 0.35f)
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    if (isCurrent) "正在上课" else "下一节",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                countdownText(c, isCurrent, nowMin),
                color = TextSecondary,
                fontSize = 13.sp
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(c.entry.course, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "${c.startText}-${c.endText} · ${c.entry.room}",
            color = TextSecondary,
            fontSize = 15.sp
        )
        if (c.entry.teachers.isNotEmpty()) {
            Text(
                c.entry.teachers.joinToString("、"),
                color = TextTertiary,
                fontSize = 13.sp
            )
        }
        if (isCurrent && c.endMin > c.startMin) {
            Spacer(modifier = Modifier.height(12.dp))
            val progress = ((nowMin - c.startMin).toFloat() / (c.endMin - c.startMin).toFloat())
                .coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color.White.copy(alpha = 0.15f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(6.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(color)
                )
            }
        }
    }
}

private fun countdownText(c: DayClass, isCurrent: Boolean, nowMin: Int): String {
    val diff = if (isCurrent) c.endMin - nowMin else c.startMin - nowMin
    val text = when {
        diff < 60 -> "$diff 分钟"
        diff % 60 == 0 -> "${diff / 60} 小时"
        else -> "${diff / 60} 小时 ${diff % 60} 分钟"
    }
    return if (isCurrent) "还剩 $text" else "$text 后开始"
}

@Composable
private fun ClassRow(c: DayClass, past: Boolean, isCurrent: Boolean) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (past) 0.45f else 1f),
        contentPadding = 14
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 6.dp, height = 44.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(courseColor(c.entry.course))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    c.entry.course,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Bold
                )
                Text(
                    "${c.startText}-${c.endText} · ${c.entry.roomShort}",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            }
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF2E9E5B))
                )
            }
        }
    }
}
