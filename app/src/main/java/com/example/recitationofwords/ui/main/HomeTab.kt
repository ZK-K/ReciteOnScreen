package com.example.recitationofwords.ui.main

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.navigation3.runtime.NavKey
import com.example.recitationofwords.core.MatchingEngine

@Composable
fun HomeTab(
    viewModel: MainScreenViewModel,
    onItemClick: (NavKey) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val overlayEnabledState by viewModel.overlayEnabled.collectAsStateWithLifecycle()
    val memoryCurveEnabled by viewModel.memoryCurveEnabled.collectAsStateWithLifecycle()
    val demoInput by viewModel.demoInput.collectAsStateWithLifecycle()
    val demoMatches by viewModel.demoMatches.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var isAccessibilityServiceRunning by remember { mutableStateOf(false) }
    var hasOverlayPermission by remember { mutableStateOf(false) }
    var selectedExplanation by remember { mutableStateOf<String?>(null) }
    var sandboxExpanded by remember { mutableStateOf(false) }

    val updateStatus = {
        isAccessibilityServiceRunning =
            com.example.recitationofwords.service.WordAccessibilityService.isServiceRunning()
        hasOverlayPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else true
        viewModel.checkOverlayState(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) updateStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (selectedExplanation != null) {
        AlertDialog(
            onDismissRequest = { selectedExplanation = null },
            title = { Text("单词释义") },
            text = { Text(selectedExplanation!!, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(onClick = { selectedExplanation = null }) { Text("确定") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        // ── Banner ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        )
                    )
                )
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Column {
                Text(
                    text = "悄悄记单词",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "让屏幕上的每一个字，都变成复习生词的卡片。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    fontSize = 13.sp
                )

                // 词量统计 Chips
                Spacer(Modifier.height(16.dp))
                if (state is MainScreenUiState.Success) {
                    val words = (state as MainScreenUiState.Success).data
                    val (activeCount, masteredCount) = remember(words) {
                        words.count { it.status == 0 } to words.count { it.status == 1 }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatChip("📖 学习中", activeCount, isLightBackground = true)
                        StatChip("✅ 已掌握", masteredCount, isLightBackground = true)
                    }
                }
            }
        }

        // ── 服务状态控制台 ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "⚙️ 服务状态",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // 无障碍服务
                ServiceStatusRow(
                    label = "无障碍服务",
                    isActive = isAccessibilityServiceRunning,
                    inactiveLabel = "未启用",
                    activeLabel = "运行中"
                ) {
                    Button(
                        onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) { Text("去开启", fontSize = 13.sp) }
                }

                Spacer(Modifier.height(8.dp))

                // 悬浮窗权限
                ServiceStatusRow(
                    label = "悬浮窗权限",
                    isActive = hasOverlayPermission,
                    inactiveLabel = "未授予",
                    activeLabel = "已授权"
                ) {
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) { Text("去授权", fontSize = 13.sp) }
                }

                Spacer(Modifier.height(8.dp))

                // LSPosed 模块模式
                val isLsposedActive = remember { com.example.recitationofwords.xposed.XposedCheck.isModuleActive() }
                ServiceStatusRow(
                    label = "LSPosed 模块模式",
                    isActive = isLsposedActive,
                    inactiveLabel = "未激活",
                    activeLabel = "已激活 (原生直接替换已生效 ✨)"
                ) {
                    Text(
                        text = "需在管理器中启用模块并勾选推荐应用，之后重启软件/目标 App 即可。",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(180.dp)
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                // 主开关
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("启用全局屏幕替换", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "退出 App 后自动在系统屏幕上高亮词汇",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = overlayEnabledState,
                        onCheckedChange = {
                            if (isAccessibilityServiceRunning && hasOverlayPermission) {
                                viewModel.toggleOverlay(context, it)
                            } else {
                                Toast.makeText(context, "请先开启无障碍服务并授予悬浮窗权限", Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                }
            }
        }

        // ── 替换效果沙盒（可折叠）──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // 折叠 Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "🔍 效果预览沙盒",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    val rotation by animateFloatAsState(
                        targetValue = if (sandboxExpanded) 180f else 0f,
                        label = "arrow"
                    )
                    IconButton(onClick = { sandboxExpanded = !sandboxExpanded }) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = if (sandboxExpanded) "收起" else "展开",
                            modifier = Modifier.rotate(rotation)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = sandboxExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = demoInput,
                            onValueChange = { viewModel.updateDemoInput(it) },
                            label = { Text("输入测试中文段落") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "替换效果预览（点击高亮词查看释义）：",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                                .padding(12.dp)
                        ) {
                            ReplacedTextPreview(
                                inputText = demoInput,
                                matches = demoMatches,
                                onMatchClick = { selectedExplanation = it }
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun StatChip(label: String, count: Int, isLightBackground: Boolean = false) {
    val bgColor = if (isLightBackground) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.2f)
    val textColor = if (isLightBackground) MaterialTheme.colorScheme.primary else Color.White
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label, color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(
                count.toString(),
                color = textColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun ServiceStatusRow(
    label: String,
    isActive: Boolean,
    inactiveLabel: String,
    activeLabel: String,
    actionButton: @Composable () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (isActive) Color(0xFF4CAF50) else Color(0xFFF44336))
            )
            Column {
                Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(
                    if (isActive) activeLabel else inactiveLabel,
                    fontSize = 12.sp,
                    color = if (isActive) Color(0xFF4CAF50) else Color(0xFFF44336)
                )
            }
        }
        if (!isActive) actionButton()
        else Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF4CAF50))
    }
}
