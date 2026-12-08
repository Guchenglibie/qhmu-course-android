package com.qhmu.course.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qhmu.course.DayClass
import com.qhmu.course.KBDoc
import com.qhmu.course.KBEntry
import com.qhmu.course.PeriodTimes
import com.qhmu.course.Schedule
import com.qhmu.course.courseColor

@Composable
fun WeekScreen(state: AppState) {
    val doc = state.doc
    var weekOverride by remember { mutableStateOf<Int?>(null) }
    var detail by remember { mutableStateOf<DayClass?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp)
            .padding(top = 28.dp, bottom = 104.dp)
    ) {
        if (doc == null) {
            Text("周课表", color = TextPrimary, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "还没有课表数据，去「设置」登录拉取",
                color = TextSecondary,
                fontSize = 15.sp
            )
            return@Column
        }

        val current = Schedule.weekNumber(doc, Schedule.today())
        val shown = weekOverride ?: current.coerceIn(1, doc.totalWeeks)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    doc.semester?.let { "$it 学期" } ?: "",
                    color = TextSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "第 $shown 周",
                    color = TextPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            WeekButton(Icons.Filled.KeyboardArrowLeft, "上一周") {
                weekOverride = maxOf(shown - 1, 1)
            }
            Spacer(modifier = Modifier.width(10.dp))
            WeekButton(Icons.Filled.KeyboardArrowRight, "下一周") {
                weekOverride = minOf(shown + 1, doc.totalWeeks)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val headerHeight = 44.dp
            val rowH = ((maxHeight - headerHeight - 4.dp) / 10).coerceAtLeast(34.dp)
            Column {
                WeekdayHeader(doc, shown)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PeriodLabels(rowH)
                    for (wd in 0..6) {
                        DayColumn(
                            doc = doc,
                            weekday = wd,
                            week = shown,
                            rowH = rowH,
                            modifier = Modifier.weight(1f),
                            onTap = { detail = it }
                        )
                    }
                }
            }
        }
    }

    detail?.let { c ->
        CourseDetailDialog(c) { detail = null }
    }
}

@Composable
private fun WeekButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(99.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, Color.White.copy(alpha = 0.20f), shape)
            .clickable { onClick() }
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = description, tint = TextPrimary)
    }
}

@Composable
private fun WeekdayHeader(doc: KBDoc, week: Int) {
    val today = Schedule.today()
    val todayWd = Schedule.weekdayIndex(today)
    val isCurrentWeek = week == Schedule.weekNumber(doc, today)
    val monday = Schedule.mondayOfWeek(doc, week)
    val names = listOf("一", "二", "三", "四", "五", "六", "日")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Spacer(modifier = Modifier.width(20.dp))
        for (wd in 0..6) {
            val highlighted = isCurrentWeek && wd == todayWd
            val date = monday.plusDays(wd.toLong())
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (highlighted) Color.White else Color.Transparent)
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "周${names[wd]}",
                    color = if (highlighted) Color(0xFF17214A) else TextSecondary,
                    fontSize = 11.sp
                )
                Text(
                    "${date.dayOfMonth}",
                    color = if (highlighted) Color(0xFF17214A) else TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun PeriodLabels(rowH: Dp) {
    Column(modifier = Modifier.width(20.dp)) {
        for (u in 0 until 10) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowH),
                contentAlignment = Alignment.Center
            ) {
                Text("${u + 1}", color = TextTertiary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun DayColumn(
    doc: KBDoc,
    weekday: Int,
    week: Int,
    rowH: Dp,
    modifier: Modifier = Modifier,
    onTap: (DayClass) -> Unit
) {
    val classes = Schedule.classes(doc, weekday, week)
    Box(
        modifier = modifier.height(rowH * 10)
    ) {
        for (c in classes) {
            ClassBlock(c, rowH) { onTap(c) }
        }
    }
}

@Composable
private fun ClassBlock(c: DayClass, rowH: Dp, onTap: () -> Unit) {
    val entry: KBEntry = c.entry
    val height = rowH * entry.units.size - 4.dp
    val offsetY = rowH * entry.firstUnit + 2.dp
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .offset(y = offsetY)
            .height(height)
            .clip(shape)
            .background(courseColor(entry.course).copy(alpha = 0.55f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .clickable { onTap() }
            .padding(4.dp)
    ) {
        Text(
            entry.shortName,
            color = TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 13.sp
        )
        Text(
            entry.roomShort,
            color = TextPrimary.copy(alpha = 0.85f),
            fontSize = 9.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 11.sp
        )
    }
}

@Composable
private fun CourseDetailDialog(c: DayClass, onDismiss: () -> Unit) {
    val entry = c.entry
    val unitText = entry.units.joinToString(",") { "${it + 1}" } + "节"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.course) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (entry.teachers.isNotEmpty()) {
                    Text("教师：${entry.teachers.joinToString("、")}")
                }
                Text("教室：${entry.room}")
                Text("时间：周${listOf("一", "二", "三", "四", "五", "六", "日")[entry.weekday]} $unitText（${c.startText}-${c.endText}）")
                Text("周次：${Schedule.weeksText(entry.weeks)}")
                entry.code?.let { Text("课程代码：$it") }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

// 保持 PeriodTimes 引用，避免未使用警告误报（节次时间在详情与今日页使用）
@Suppress("unused")
private val periodCount = PeriodTimes.size
