package com.example.recitationofwords.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey

@Composable
fun SettingsTab(
    viewModel: MainScreenViewModel,
    onItemClick: (NavKey) -> Unit,
) {
    val context = LocalContext.current
    val colorMode by viewModel.stickerColorMode.collectAsStateWithLifecycle()
    val memoryCurveEnabled by viewModel.memoryCurveEnabled.collectAsStateWithLifecycle()
    val fontSizeOffset by viewModel.stickerFontSizeOffset.collectAsStateWithLifecycle()
    val underlineEnabled by viewModel.stickerUnderline.collectAsStateWithLifecycle()
    val boldEnabled by viewModel.stickerBold.collectAsStateWithLifecycle()
    val themeColorKey by viewModel.themeColor.collectAsStateWithLifecycle()

    val prefs = remember { context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE) }
    var themeMode by remember { mutableStateOf(prefs.getString("theme_mode", "system") ?: "system") }

    DisposableEffect(Unit) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == "theme_mode") {
                themeMode = p.getString("theme_mode", "system") ?: "system"
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    var isAppBlockListOpen by remember { mutableStateOf(false) }
    var isWebDavSyncOpen by remember { mutableStateOf(false) }
    var isPreviewCardOpen by remember { mutableStateOf(false) }
    var hasUsedTempHide by remember {
        mutableStateOf(prefs.getBoolean("has_used_temp_hide", false))
    }

    if (isAppBlockListOpen) {
        AppBlockListDialog(viewModel = viewModel, context = context, onDismiss = { isAppBlockListOpen = false })
    }
    if (isWebDavSyncOpen) {
        WebDavSyncDialog(viewModel = viewModel, context = context, onDismiss = { isWebDavSyncOpen = false })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {



        // ── 2. 界面与贴片外观 ──
        // ── 2. 界面与主题 ──
        SettingsCard(title = "🎨 界面与主题") {

            // 深浅色主题设置 (白天/黑夜/自动)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("软件主题模式", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        text = when (themeMode) {
                            "light" -> "当前已锁定：白天明亮模式"
                            "dark" -> "当前已锁定：黑夜深色模式"
                            else -> "当前跟随系统：自动切换"
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("system" to "系统", "light" to "白天", "dark" to "黑夜").forEach { (mode, label) ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = {
                                prefs.edit().putString("theme_mode", mode).apply()
                            },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            // 软件主题颜色
            Text("全局主题颜色", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "个性化你喜好的全局主题色，营造舒适的视觉环境（支持左右滑动）",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "coral" to "珊瑚橙",
                    "blue" to "晴空蓝",
                    "green" to "复古绿",
                    "pink" to "蔷薇粉",
                    "purple" to "罗兰紫"
                ).forEach { (colorKey, label) ->
                    FilterChip(
                        selected = themeColorKey == colorKey,
                        onClick = { viewModel.setThemeColor(context, colorKey) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            // 记忆曲线开关
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("艾宾浩斯记忆曲线", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (memoryCurveEnabled) "已开启：单词按间隔重复规律出现" else "已关闭：所有单词始终高亮",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = memoryCurveEnabled,
                    onCheckedChange = { viewModel.setMemoryCurveEnabled(context, it) }
                )
            }
        }

        // ── 3. 悬浮贴片样式 ──
        SettingsCard(title = "🏷️ 悬浮贴片样式") {

            // 贴片效果预览区
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "效果实时预览（点击贴片预览释义，长按可隐藏5秒）",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    // 模拟宿主应用文本排版
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "在屏幕上 ",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )

                        // 预览贴片本体
                        val isDark = isSystemInDarkTheme()
                        val previewBg = when (colorMode) {
                            "white" -> Color.White
                            "black" -> Color.Black
                            "green" -> if (isDark) Color(0xFF1E3A1E) else Color(0xFF95EC69)
                            else -> { // theme
                                val t = com.example.recitationofwords.theme.AppThemeColor.fromKey(themeColorKey)
                                if (isDark) t.darkSurfaceVariant else t.surfaceVariant
                            }
                        }
                        val previewText = when (colorMode) {
                            "white" -> Color.Black
                            "black" -> Color.White
                            "green" -> if (isDark) Color(0xFFC0E0C0) else Color(0xFF203020)
                            else -> { // theme
                                val t = com.example.recitationofwords.theme.AppThemeColor.fromKey(themeColorKey)
                                if (isDark) t.darkPrimary else t.primary
                            }
                        }
                        // 基准 14sp + 偏移
                        val previewFontSize = (14 + fontSizeOffset).coerceIn(9, 22).sp

                        @OptIn(ExperimentalFoundationApi::class)
                        Box(
                            modifier = Modifier
                                .background(color = previewBg, shape = RoundedCornerShape(3.dp))
                                .combinedClickable(
                                    onClick = { isPreviewCardOpen = !isPreviewCardOpen },
                                    onLongClick = {
                                        prefs.edit().putBoolean("has_used_temp_hide", true).apply()
                                        hasUsedTempHide = true
                                        android.widget.Toast.makeText(context, "已临时隐藏贴片以防阻挡操作", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                )
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "study",
                                color = previewText,
                                fontSize = previewFontSize,
                                fontWeight = if (boldEnabled) FontWeight.Bold else FontWeight.Normal,
                                textDecoration = if (underlineEnabled) androidx.compose.ui.text.style.TextDecoration.Underline else androidx.compose.ui.text.style.TextDecoration.None
                            )
                        }

                        Text(
                            text = " 英语生词",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }

                    // 模拟卡片点击弹窗效果
                    AnimatedVisibility(
                        visible = isPreviewCardOpen,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Card(
                            modifier = Modifier
                                .padding(top = 12.dp)
                                .width(200.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            shape = RoundedCornerShape(10.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "study",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = "🔊", fontSize = 12.sp)
                                    }
                                    IconButton(
                                        onClick = { isPreviewCardOpen = false },
                                        modifier = Modifier.size(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                HorizontalDivider(thickness = 0.5.dp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "study -> [n.] 学习，研究；[v.] 学习，读书",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    lineHeight = 14.sp
                                )
                                if (!hasUsedTempHide) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "💡 提示：长按屏幕任意贴片可临时隐藏5秒避让阻挡",
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        lineHeight = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 贴片颜色
            Text("贴片背景颜色", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "选择悬浮贴片的背景颜色（“跟随主题”可与当前主题色完美匹配）",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("theme" to "跟随主题", "white" to "纯白", "green" to "微信绿", "black" to "纯黑").forEach { (value, label) ->
                    FilterChip(
                        selected = colorMode == value,
                        onClick = { viewModel.setStickerColorMode(context, value) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            // 贴片字号微调
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("贴片字号微调", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "当前偏移: ${if (fontSizeOffset >= 0) "+$fontSizeOffset" else fontSizeOffset} sp",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledIconButton(
                        onClick = {
                            if (fontSizeOffset > -3) viewModel.setStickerFontSizeOffset(context, fontSizeOffset - 1)
                        },
                        modifier = Modifier.size(32.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                    ) {
                        Text("-", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(text = "$fontSizeOffset", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    FilledIconButton(
                        onClick = {
                            if (fontSizeOffset < 5) viewModel.setStickerFontSizeOffset(context, fontSizeOffset + 1)
                        },
                        modifier = Modifier.size(32.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                    ) {
                        Text("+", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            // 显示下划线
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("贴片显示下划线", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("是否在悬浮贴片下方绘制强化下划线", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = underlineEnabled,
                    onCheckedChange = { viewModel.setStickerUnderline(context, it) }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            // 字体加粗
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("贴片字体加粗", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("让悬浮贴片内的英文单词更粗、更清晰", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = boldEnabled,
                    onCheckedChange = { viewModel.setStickerBold(context, it) }
                )
            }
        }

        // ── 隐私与数据 ──
        SettingsCard(title = "🛡️ 隐私与数据安全") {

            // App 黑名单
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("应用过滤黑名单", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "禁止高亮的 App（如银行、密码管理器）",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { isAppBlockListOpen = true },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) { Text("管理名单", fontSize = 12.sp) }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            // WebDAV
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("多端数据同步 (WebDAV)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "配置通用 WebDAV 备份和恢复词库",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { isWebDavSyncOpen = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) { Text("备份/恢复", fontSize = 12.sp) }
            }
        }

        Spacer(Modifier.height(80.dp))
    }
}

/** 通用设置分区 Card */
@Composable
private fun SettingsCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                title,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 14.dp)
            )
            content()
        }
    }
}
