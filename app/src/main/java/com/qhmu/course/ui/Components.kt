package com.qhmu.course.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val TextPrimary: Color
    get() = if (ThemeState.isGlass) Color.White else ThemeState.pal.text
val TextSecondary: Color
    get() = if (ThemeState.isGlass) Color.White.copy(alpha = 0.72f) else ThemeState.pal.sub
val TextTertiary: Color
    get() = if (ThemeState.isGlass) Color.White.copy(alpha = 0.55f)
            else ThemeState.pal.sub.copy(alpha = 0.75f)

/** 深海军蓝渐变 + 蓝/紫/青柔光斑，模拟 iOS Liquid Glass 背景。 */
@Composable
fun GlassBackground(content: @Composable BoxScope.() -> Unit) {
    if (!ThemeState.isGlass) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ThemeState.pal.bg),
            content = content
        )
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF070B1E), Color(0xFF0B1026), Color(0xFF05070F))
                )
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF2A4BD8).copy(alpha = 0.38f), Color.Transparent),
                        center = Offset(120f, 180f),
                        radius = 620f
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF7A3AD8).copy(alpha = 0.30f), Color.Transparent),
                        center = Offset(980f, 520f),
                        radius = 680f
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF0E7C86).copy(alpha = 0.30f), Color.Transparent),
                        center = Offset(240f, 1650f),
                        radius = 720f
                    )
                )
        )
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    contentPadding: Int = 16,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    val glass = ThemeState.isGlass
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (glass) Color.White.copy(alpha = 0.09f)
                else ThemeState.pal.text.copy(alpha = 0.05f)
            )
            .border(
                1.dp,
                if (glass) Color.White.copy(alpha = 0.18f)
                else ThemeState.pal.text.copy(alpha = 0.08f),
                shape
            )
            .padding(contentPadding.dp),
        content = content
    )
}
