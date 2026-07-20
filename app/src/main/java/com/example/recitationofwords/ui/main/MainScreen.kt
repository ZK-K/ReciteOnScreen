package com.example.recitationofwords.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.example.recitationofwords.core.MatchingEngine
import com.example.recitationofwords.data.DataRepository

// ──────────────────────────────────────────────────────
// Tab 定义
// ──────────────────────────────────────────────────────

private data class TabItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val tabs = listOf(
    TabItem("主页", Icons.Filled.Home, Icons.Outlined.Home),
    TabItem("词库", Icons.Filled.List, Icons.Outlined.List),
    TabItem("设置", Icons.Filled.Settings, Icons.Outlined.Settings),
    TabItem("关于", Icons.Filled.Info, Icons.Outlined.Info),
)

// ──────────────────────────────────────────────────────
// MainScreen 宿主（Scaffold + BottomNavigationBar）
// ──────────────────────────────────────────────────────

@Composable
fun MainScreen(
    repository: DataRepository,
    onItemClick: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MainScreenViewModel = viewModel { MainScreenViewModel(repository) },
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp,
                modifier = Modifier.border(
                    width = 0.5.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                )
            ) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = {
                            Icon(
                                imageVector = if (selectedTab == index) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label
                            )
                        },
                        label = { Text(tab.label, fontSize = 11.sp, fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal) },
                        alwaysShowLabel = true,
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                            unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                            indicatorColor = androidx.compose.ui.graphics.Color.Transparent
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> HomeTab(viewModel = viewModel, onItemClick = onItemClick)
                1 -> VocabTab(viewModel = viewModel, onItemClick = onItemClick)
                2 -> SettingsTab(viewModel = viewModel, onItemClick = onItemClick)
                3 -> AboutTab()
            }
        }
    }
}

// ──────────────────────────────────────────────────────
// 公共组件（被多个 Tab 共享使用）
// ──────────────────────────────────────────────────────

@Composable
fun ReplacedTextPreview(
    inputText: String,
    matches: List<MatchingEngine.Match>,
    onMatchClick: (explanation: String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (matches.isEmpty()) {
        Text(
            text = inputText,
            style = MaterialTheme.typography.bodyLarge,
            modifier = modifier
        )
        return
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainerColor = MaterialTheme.colorScheme.primaryContainer

    val annotatedString = remember(inputText, matches, primaryColor, primaryContainerColor) {
        buildAnnotatedString {
            var lastIdx = 0
            for (match in matches) {
                if (match.start > lastIdx) {
                    append(inputText.substring(lastIdx, match.start))
                }
                pushStringAnnotation(tag = "translation", annotation = match.explanation)
                withStyle(
                    style = SpanStyle(
                        color = primaryColor,
                        fontWeight = FontWeight.Bold,
                        background = primaryContainerColor.copy(alpha = 0.6f),
                        textDecoration = TextDecoration.Underline
                    )
                ) {
                    append(match.replacement)
                }
                pop()
                lastIdx = match.end
            }
            if (lastIdx < inputText.length) {
                append(inputText.substring(lastIdx))
            }
        }
    }

    ClickableText(
        text = annotatedString,
        style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        onClick = { offset ->
            annotatedString.getStringAnnotations(tag = "translation", start = offset, end = offset)
                .firstOrNull()?.let { onMatchClick(it.item) }
        },
        modifier = modifier
    )
}

// ──────────────────────────────────────────────────────
// AppBlockListDialog
// ──────────────────────────────────────────────────────

@Composable
fun AppBlockListDialog(
    viewModel: MainScreenViewModel,
    context: android.content.Context,
    onDismiss: () -> Unit
) {
    val apps by viewModel.installedApps.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoadingApps.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.loadInstalledApps(context)
    }

    val filteredApps = remember(apps, searchQuery) {
        apps.filter {
            it.label.contains(searchQuery, ignoreCase = true) ||
            it.packageName.contains(searchQuery, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("应用过滤黑名单", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(400.dp)) {
                Text(
                    text = "勾选的应用将彻底禁止背单词高亮气泡，以保障隐私敏感界面与特定软件体验。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索已安装应用...") },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    singleLine = true
                )

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (filteredApps.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("无匹配的应用", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                androidx.compose.ui.viewinterop.AndroidView(
                                    factory = { ctx ->
                                        android.widget.ImageView(ctx).apply {
                                            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                                        }
                                    },
                                    update = { imageView ->
                                        try {
                                            imageView.setImageDrawable(imageView.context.packageManager.getApplicationIcon(app.packageName))
                                        } catch (e: Exception) {
                                            imageView.setImageDrawable(null)
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = app.label, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        text = app.packageName,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Switch(
                                    checked = app.isBlocked,
                                    onCheckedChange = { viewModel.toggleAppBlock(context, app.packageName) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

// ──────────────────────────────────────────────────────
// WebDavSyncDialog
// ──────────────────────────────────────────────────────

@Composable
fun WebDavSyncDialog(
    viewModel: MainScreenViewModel,
    context: android.content.Context,
    onDismiss: () -> Unit
) {
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val prefs = remember { context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE) }
    var url by remember { mutableStateOf(prefs.getString("webdav_url", "") ?: "") }
    var username by remember { mutableStateOf(prefs.getString("webdav_username", "") ?: "") }
    var password by remember { mutableStateOf(prefs.getString("webdav_password", "") ?: "") }
    var passwordVisible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("WebDAV 多端同步", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "支持通过标准的 WebDAV 协议备份与合并恢复词库，多设备共享进度。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("服务器 URL (WebDAV 地址)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !isSyncing
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("账号 / 邮箱") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !isSyncing
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("应用密码 / Token") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !isSyncing,
                    visualTransformation = if (passwordVisible)
                        androidx.compose.ui.text.input.VisualTransformation.None
                    else
                        androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { passwordVisible = !passwordVisible }) {
                            Text(if (passwordVisible) "隐藏" else "显示", fontSize = 12.sp)
                        }
                    }
                )
                if (isSyncing) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("正在云端同步，请稍候...", fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (url.isNotBlank() && username.isNotBlank() && password.isNotBlank()) {
                            viewModel.backupToWebDav(context, url, username, password) { result ->
                                if (result.isSuccess) {
                                    android.widget.Toast.makeText(context, "备份成功！", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    android.widget.Toast.makeText(context, "备份失败: ${result.exceptionOrNull()?.message}", android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        } else {
                            android.widget.Toast.makeText(context, "请完整填写云同步配置", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !isSyncing
                ) { Text("备份生词本") }

                Button(
                    onClick = {
                        if (url.isNotBlank() && username.isNotBlank() && password.isNotBlank()) {
                            viewModel.restoreFromWebDav(context, url, username, password) { result ->
                                if (result.isSuccess) {
                                    val count = result.getOrThrow()
                                    android.widget.Toast.makeText(context, "恢复成功！合并/新增了 $count 个词汇！", android.widget.Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                } else {
                                    android.widget.Toast.makeText(context, "恢复失败: ${result.exceptionOrNull()?.message}", android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        } else {
                            android.widget.Toast.makeText(context, "请完整填写云同步配置", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !isSyncing,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) { Text("合并恢复") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSyncing) { Text("取消") }
        }
    )
}
