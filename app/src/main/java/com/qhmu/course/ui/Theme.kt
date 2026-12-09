package com.qhmu.course.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** 动效规范：弹簧参数写成数字，全 app 共用（与 iOS 版一致）。 */
object Motion {
    // 按压：ω=16, ζ=0.6
    val press = spring<Float>(dampingRatio = 0.6f, stiffness = 256f)
    // 页面/周次切换
    val page = spring<Float>(dampingRatio = 0.82f, stiffness = 200f)
    val appear = spring<Float>(dampingRatio = 0.85f, stiffness = 160f)
    val pressInt = spring<androidx.compose.ui.unit.IntOffset>(
        dampingRatio = 0.82f, stiffness = 200f
    )
}

enum class AppTheme(val label: String) {
    GLASS("玻璃"), INK("深青墨"), PAPER("宣纸"),
    THANGKA("唐卡"), GLACIER("冰川"), FOREST("墨绿")
}

data class Palette(
    val bg: Color, val text: Color, val sub: Color, val accent: Color,
    val tabOnBg: Color, val tabOnFg: Color,
    val soil: Color, val english: Color, val policy: Color,
    val mao: Color, val career: Color
)

fun paletteOf(theme: AppTheme): Palette = when (theme) {
    AppTheme.INK, AppTheme.GLASS -> Palette(
        bg = Color(0xFF0D1A24), text = Color(0xFFEEF3F0), sub = Color(0xFF8FA8A0),
        accent = Color(0xFFD9A441), tabOnBg = Color(0xFFEEF3F0), tabOnFg = Color(0xFF0D1A24),
        soil = Color(0xFF7A9B57), english = Color(0xFF5B8FB9), policy = Color(0xFF8A6BA8),
        mao = Color(0xFFB8734D), career = Color(0xFF4F8F8B)
    )
    AppTheme.PAPER -> Palette(
        bg = Color(0xFFF4F1EA), text = Color(0xFF22201C), sub = Color(0xFF737066),
        accent = Color(0xFFB23A2E), tabOnBg = Color(0xFF22201C), tabOnFg = Color(0xFFF4F1EA),
        soil = Color(0xFF5F7A45), english = Color(0xFF3D6B8E), policy = Color(0xFF73598F),
        mao = Color(0xFFA86138), career = Color(0xFF407A75)
    )
    AppTheme.THANGKA -> Palette(
        bg = Color(0xFF1B2340), text = Color(0xFFF0E9D8), sub = Color(0xFF9EA3B8),
        accent = Color(0xFFE3B34C), tabOnBg = Color(0xFFE3B34C), tabOnFg = Color(0xFF1B2340),
        soil = Color(0xFFC95F4A), english = Color(0xFF7FB0C9), policy = Color(0xFF9E7ABD),
        mao = Color(0xFFD98C4D), career = Color(0xFF59A899)
    )
    AppTheme.GLACIER -> Palette(
        bg = Color(0xFFE8EEF2), text = Color(0xFF16242E), sub = Color(0xFF667A87),
        accent = Color(0xFF1F7A8C), tabOnBg = Color(0xFF16242E), tabOnFg = Color(0xFFE8EEF2),
        soil = Color(0xFF6B8F5A), english = Color(0xFF4A7FB5), policy = Color(0xFF7A639E),
        mao = Color(0xFFB36B40), career = Color(0xFF33858A)
    )
    AppTheme.FOREST -> Palette(
        bg = Color(0xFF12241C), text = Color(0xFFE6EFE8), sub = Color(0xFF8CA896),
        accent = Color(0xFFC9A86A), tabOnBg = Color(0xFFE6EFE8), tabOnFg = Color(0xFF12241C),
        soil = Color(0xFF9DB873), english = Color(0xFF7BA7BC), policy = Color(0xFF9478AD),
        mao = Color(0xFFC28052), career = Color(0xFF619E8C)
    )
}

object ThemeState {
    var theme by mutableStateOf(AppTheme.GLASS)
    val pal: Palette get() = paletteOf(theme)
    val isGlass: Boolean get() = theme == AppTheme.GLASS
}

fun themedCourseColor(course: String, pal: Palette): Color = when {
    course.contains("土壤") -> pal.soil
    course.contains("综合英语") || course.contains("英语视听说") -> pal.english
    course.contains("公共政策") -> pal.policy
    course.contains("毛泽东") || course.contains("毛概") -> pal.mao
    course.contains("职业") -> pal.career
    else -> {
        val colors = listOf(pal.soil, pal.english, pal.policy, pal.mao, pal.career)
        colors[Math.floorMod(course.hashCode(), colors.size)]
    }
}
