package com.qhmu.course.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qhmu.course.ShanghaiZone
import java.time.Instant
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(state: AppState, onCheckUpdate: () -> Unit) {
    val context = LocalContext.current
    var username by remember { mutableStateOf(state.store.username) }
    var password by remember { mutableStateOf("") }
    var captchaText by remember { mutableStateOf("") }
    // 高级设置隐藏入口：连点版本号 5 次；已填数据地址时常显。
    var versionTaps by remember { mutableStateOf(0) }
    val showAdvanced = versionTaps >= 5 || state.dataUrl.isNotBlank()
    var dataUrlText by remember(state.dataUrl) { mutableStateOf(state.dataUrl) }
    val captchaBitmap = remember(state.captchaImage) {
        state.captchaImage?.let { bytes ->
            try {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (e: Exception) {
                null
            }
        }
    }

    val versionText = remember {
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (android.os.Build.VERSION.SDK_INT >= 28) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION") info.versionCode.toLong()
            }
            "${info.versionName} ($code)"
        } catch (e: Exception) {
            "—"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 28.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("设置", color = TextPrimary, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)

        ThemePicker(state)

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("教务登录", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("学号") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("统一认证密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            if (state.captchaRequired) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = captchaText,
                        onValueChange = { captchaText = it },
                        label = { Text("验证码") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier
                            .width(112.dp)
                            .height(56.dp)
                            .clip(shape)
                            .background(Color.White.copy(alpha = 0.92f))
                            .clickable { state.refreshCaptcha() },
                        contentAlignment = Alignment.Center
                    ) {
                        val bitmap = captchaBitmap
                        when {
                            bitmap != null -> Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "验证码图片，点击刷新",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                            state.captchaLoading -> CircularProgressIndicator(
                                modifier = Modifier.height(20.dp),
                                strokeWidth = 2.dp
                            )
                            else -> Text("点击获取", color = Color.DarkGray, fontSize = 13.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "看不清点图片换一张。",
                    color = TextTertiary,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    state.login(
                        username.trim(),
                        password,
                        if (state.captchaRequired) captchaText.trim() else null
                    )
                    captchaText = ""
                },
                enabled = !state.busy && username.isNotBlank() && password.isNotEmpty() &&
                    (!state.captchaRequired || captchaText.isNotBlank()),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.height(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.height(0.dp))
                    Text("  拉取中…")
                } else {
                    Text("登录并拉取课表")
                }
            }
            state.errorMessage?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(it, color = Color(0xFFFF9F43), fontSize = 13.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "密码只保存在本机（加密存储），用于自动刷新课表；登录直连学校统一认证，不经过任何第三方服务器。",
                color = TextTertiary,
                fontSize = 12.sp
            )
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("课表数据", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(10.dp))
            val doc = state.doc
            StatusRow("学期", doc?.semester ?: "—")
            StatusRow("上次更新", formatLastFetch(state.lastFetchEpoch))
            StatusRow("课程条目", doc?.let { "${it.entries.size} 条" } ?: "—")
            StatusRow("登录状态", if (state.loggedIn) "已保存凭证" else "未登录")
            Spacer(modifier = Modifier.height(12.dp))
            Text("切换学期", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            when {
                state.dataUrl.isNotBlank() -> Text(
                    "数据地址模式只有一个学期；清空高级设置里的数据地址并用教务登录后可切换学期。",
                    color = TextTertiary,
                    fontSize = 12.sp
                )
                state.semesters.isEmpty() -> Text(
                    "登录并拉取一次课表后，这里会出现学期列表。",
                    color = TextTertiary,
                    fontSize = 12.sp
                )
                else -> {
                    state.semesters.take(10).forEach { semester ->
                        val isSelected = semester.id == state.selectedSemesterId ||
                            (state.selectedSemesterId == 0 &&
                                semester.id == state.currentSemesterId)
                        val isCurrent = semester.id == state.currentSemesterId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) Color.White.copy(alpha = 0.14f)
                                    else Color.Transparent
                                )
                                .clickable(enabled = !state.busy) {
                                    state.switchSemester(semester)
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                semester.displayLabel,
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold
                                else FontWeight.Normal
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            if (isCurrent) {
                                Text("当前学期", color = TextSecondary, fontSize = 12.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            if (isSelected) {
                                Text("已选中", color = Color(0xFF4DA3FF), fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "点选即切换：按所选学期拉课表和校历，各学期缓存分开保存。",
                        color = TextTertiary,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { state.refresh() },
                enabled = !state.busy && (state.loggedIn || state.dataUrl.isNotBlank()),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (state.busy) "刷新中…" else "立即刷新课表")
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "打开 app 时若距上次拉取超过 6 小时或已跨天，会在后台自动刷新；失败保留旧课表。",
                color = TextTertiary,
                fontSize = 12.sp
            )
            if (state.loggedIn) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { state.logout() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("退出登录（清除凭证和课表缓存）") }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("关于", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(10.dp))
            Box(modifier = Modifier.clickable { versionTaps++ }) {
                StatusRow("版本", versionText)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("仓库", color = TextSecondary, fontSize = 14.sp)
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/Guchenglibie/qhmu-course-android")
                    )
                    context.startActivity(intent)
                }) {
                    Text("github.com/Guchenglibie/qhmu-course-android", fontSize = 13.sp)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = onCheckUpdate,
                modifier = Modifier.fillMaxWidth()
            ) { Text("检查更新") }
        }

        if (showAdvanced) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("高级设置", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = dataUrlText,
                    onValueChange = { dataUrlText = it },
                    label = { Text("课表数据地址") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "填了就直接从这个地址拉课表 JSON，不再登录教务；清空恢复教务登录。",
                    color = TextTertiary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { state.saveDataUrl(dataUrlText) },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (state.busy) "拉取中…" else "保存并拉取") }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextSecondary, fontSize = 14.sp)
        Spacer(modifier = Modifier.weight(1f))
        Text(value, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatLastFetch(epochMillis: Long): String {
    if (epochMillis <= 0L) return "从未拉取"
    val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    return Instant.ofEpochMilli(epochMillis).atZone(ShanghaiZone).format(formatter)
}
