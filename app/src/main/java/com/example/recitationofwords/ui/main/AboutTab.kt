package com.example.recitationofwords.ui.main

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AboutTab() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isChecking by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<Triple<String, String, String>?>(null) } // tag, body, downloadUrl

    // 动态获取当前应用版本名称
    val currentVersionName = remember {
        try {
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            packageInfo.versionName ?: "1.0.3"
        } catch (e: Exception) {
            "1.0.3"
        }
    }

    // 保存从远程获取的最新版本及日志描述
    var latestVersionInfo by remember { mutableStateOf<Pair<String, String>?>(null) }

    // 页面进入时默默静默检查一次更新，用于动态更新日志卡片
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                var tagName = ""
                var body = ""
                var success = false
                
                // 优先直接尝试 GitHub
                try {
                    val url = java.net.URL("https://api.github.com/repos/ZK-K/ReciteOnScreen/releases/latest")
                    val conn = url.openConnection() as java.net.HttpURLConnection
                    conn.requestMethod = "GET"
                    conn.connectTimeout = 4000
                    conn.readTimeout = 4000
                    conn.setRequestProperty("User-Agent", "QiaoQiaoJiDanCi-Updater")
                    conn.setRequestProperty("Accept", "application/vnd.github.v3+json")
                    if (conn.responseCode == 200) {
                        val text = conn.inputStream.bufferedReader().use { it.readText() }
                        val json = org.json.JSONObject(text)
                        tagName = json.getString("tag_name")
                        body = json.optString("body", "")
                        success = true
                    }
                } catch (e: Exception) {}

                // 备份通道 jsDelivr CDN
                if (!success) {
                    val url = java.net.URL("https://fastly.jsdelivr.net/gh/ZK-K/ReciteOnScreen@main/version.json")
                    val conn = url.openConnection() as java.net.HttpURLConnection
                    conn.requestMethod = "GET"
                    conn.connectTimeout = 4000
                    conn.readTimeout = 4000
                    conn.setRequestProperty("User-Agent", "QiaoQiaoJiDanCi-Updater")
                    if (conn.responseCode == 200) {
                        val text = conn.inputStream.bufferedReader().use { it.readText() }
                        val json = org.json.JSONObject(text)
                        tagName = json.getString("tag_name")
                        body = json.optString("body", "")
                        success = true
                    }
                }

                if (success) {
                    latestVersionInfo = Pair(tagName, body)
                }
            } catch (e: Exception) {}
        }
    }

    if (updateInfo != null) {
        UpdateDialog(
            newVersion = updateInfo!!.first,
            changelog = updateInfo!!.second,
            downloadUrl = updateInfo!!.third,
            onDismiss = { updateInfo = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        // ── App 头部展示 ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        )
                    )
                )
                .padding(vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // 极简风格的“屏幕”卡片 Logo
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "悄",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "WORDS",
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "悄悄记单词",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "版本 $currentVersionName",
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    fontSize = 13.sp
                )
            }
        }

        // ── 开发者的话 ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            )
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "开发初衷",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                Text(
                    text = "做这款 App 的想法很简单：我们每天花大把时间在微信聊天、刷抖音、看新闻或读小说上，那能不能利用这些碎片时间，无感地复习英语？\n\n" +
                           "软件通过“无障碍贴片”或者在已 Root 设备上的“LSPosed 文本级拦截”，把屏幕上的中文释义动态换成你的生词。你并不需要腾出专门的时间去背，而是在摸鱼时，不知不觉加深对这些单词的印象。\n\n" +
                           "所有的数据均保存在你自己的手机本地，我们也支持标准的 WebDAV 备份，不用担心任何隐私泄漏。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 22.sp
                )
            }
        }

        // ── 联系与反馈 ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
            )
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "💬 问题反馈与联系",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                Text(
                    text = "如果在软件使用过程中遇到任何问题、BUG 漏洞，或者有功能想法建议，欢迎联系开发者咨询与反馈：\n\n" +
                           "• 开发者 QQ: 3323086233",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 22.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val clip = android.content.ClipData.newPlainText("QQ Number", "3323086233")
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "已复制 QQ 号: 3323086233", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("复制 QQ 号", fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val qqNumber = "3323086233"
                            var launched = false
                            val intentsToTry = listOf(
                                "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$qqNumber&card_type=person&source=sharecard",
                                "mqqwpa://im/chat?chat_type=wpa&uin=$qqNumber&version=1&src_type=web",
                                "https://wpa.qq.com/msgrd?v=3&uin=$qqNumber&site=qq&menu=yes"
                            )

                            for (url in intentsToTry) {
                                try {
                                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(intent)
                                    launched = true
                                    break
                                } catch (e: Exception) {
                                    // 尝试下一个 URL
                                }
                            }

                            if (!launched) {
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                val clip = android.content.ClipData.newPlainText("QQ Number", qqNumber)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "未找到 QQ 应用，已复制 QQ 号: $qqNumber", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("发起 QQ 聊天", fontSize = 12.sp)
                    }
                }
            }
        }

        // ── 更新日志 ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            )
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "更新日志",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                
                val currentVerTag = if (currentVersionName.startsWith("v") || currentVersionName.startsWith("V")) {
                    currentVersionName
                } else {
                    "v$currentVersionName"
                }

                val latestInfo = latestVersionInfo
                if (latestInfo != null && isNewerVersion(currentVersionName, latestInfo.first)) {
                    // 1. 如果有新版本，显示最新版的动态日志
                    ChangelogItem(
                        version = "${latestInfo.first} (最新版本)",
                        date = "最新发布",
                        desc = latestInfo.second
                    )
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    Spacer(Modifier.height(10.dp))
                    // 2. 显示当前本地版本
                    ChangelogItem(
                        version = "$currentVerTag (当前版本)",
                        date = "当前版本",
                        desc = "《悄悄记单词》首个正式发布版本。支持系统级屏幕悬浮贴片与 LSPosed 底层挂载拦截；内置高中/考研词书馆；集成白天黑夜模式切换与 WebDAV 数据同步。"
                    )
                } else {
                    // 3. 只有一个版本，或者本地就是最新版，显示当前版本名
                    val displayDesc = if (latestInfo != null && latestInfo.first.replace("v", "").replace("V", "").trim() == currentVersionName.replace("v", "").replace("V", "").trim()) {
                        latestInfo.second
                    } else {
                        "《悄悄记单词》首个正式发布版本。支持系统级屏幕悬浮贴片与 LSPosed 底层挂载拦截；内置高中/考研词书馆；集成白天黑夜模式切换与 WebDAV 数据同步。"
                    }
                    ChangelogItem(
                        version = "$currentVerTag (当前版本)",
                        date = "当前版本",
                        desc = displayDesc
                    )
                }

                Spacer(Modifier.height(14.dp))

                Button(
                    onClick = {
                        if (isChecking) return@Button
                        isChecking = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                try {
                                    var tagName = ""
                                    var body = ""
                                    var downloadUrl = ""
                                    var success = false

                                    // 尝试通道 1：直接访问 GitHub API 检测新版
                                    try {
                                        val url = java.net.URL("https://api.github.com/repos/ZK-K/ReciteOnScreen/releases/latest")
                                        val conn = url.openConnection() as java.net.HttpURLConnection
                                        conn.requestMethod = "GET"
                                        conn.connectTimeout = 6000
                                        conn.readTimeout = 6000
                                        conn.setRequestProperty("User-Agent", "QiaoQiaoJiDanCi-Updater")
                                        conn.setRequestProperty("Accept", "application/vnd.github.v3+json")
                                        
                                        if (conn.responseCode == 200) {
                                            val text = conn.inputStream.bufferedReader().use { it.readText() }
                                            val json = org.json.JSONObject(text)
                                            tagName = json.getString("tag_name")
                                            body = json.optString("body", "")
                                            downloadUrl = json.getString("html_url")
                                             
                                            val assets = json.optJSONArray("assets")
                                            if (assets != null && assets.length() > 0) {
                                                for (i in 0 until assets.length()) {
                                                    val asset = assets.getJSONObject(i)
                                                    val name = asset.getString("name")
                                                    if (name.endsWith(".apk")) {
                                                        downloadUrl = asset.getString("browser_download_url")
                                                        break
                                                    }
                                                }
                                            }
                                            success = true
                                        }
                                    } catch (e: Exception) {
                                        // 接口网络受限或超时，静默转入通道 2
                                    }

                                    // 尝试通道 2（国内免翻墙镜像）：通过 jsDelivr CDN 获取根目录的 version.json，高速稳定
                                    if (!success) {
                                        val url = java.net.URL("https://fastly.jsdelivr.net/gh/ZK-K/ReciteOnScreen@main/version.json")
                                        val conn = url.openConnection() as java.net.HttpURLConnection
                                        conn.requestMethod = "GET"
                                        conn.connectTimeout = 6000
                                        conn.readTimeout = 6000
                                        conn.setRequestProperty("User-Agent", "QiaoQiaoJiDanCi-Updater")
                                         
                                        if (conn.responseCode == 200) {
                                            val text = conn.inputStream.bufferedReader().use { it.readText() }
                                            val json = org.json.JSONObject(text)
                                            tagName = json.getString("tag_name")
                                            body = json.optString("body", "")
                                            downloadUrl = json.getString("download_url")
                                            success = true
                                        }
                                    }

                                    if (success) {
                                        Triple(true, Triple(tagName, body, downloadUrl), null)
                                    } else {
                                        Triple(false, null, "Unable to query both update nodes")
                                    }
                                } catch (e: Exception) {
                                    Triple(false, null, e.message)
                                }
                            }
                            
                            isChecking = false
                            if (result.first) {
                                val data = result.second!!
                                val cleanCurrent = currentVersionName
                                if (isNewerVersion(cleanCurrent, data.first)) {
                                    updateInfo = data
                                } else {
                                    Toast.makeText(context, "当前已是最新版本 ($cleanCurrent)", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "检查更新失败，请重试", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = if (isChecking) "正在检查更新..." else "检查更新",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // ── 赞赏支持 ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
            )
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "支持作者",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Text(
                    text = "如果你觉得这个小工具好用，对你有所帮助，可以考虑请作者喝杯冰美式，这也是我持续优化和维护的动力！",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 16.dp),
                    lineHeight = 20.sp
                )

                // 动态检查本地 drawable 是否存在 zsm（赞赏码）图片，防范 Git 克隆编译报错
                val resId = remember {
                    context.resources.getIdentifier("zsm", "drawable", context.packageName)
                }

                if (resId != 0) {
                    Image(
                        painter = painterResource(id = resId),
                        contentDescription = "赞赏码",
                        modifier = Modifier
                            .size(160.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(160.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("☕", fontSize = 36.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "赞赏码筹备中",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // ── 开源致谢 ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
            )
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "开源致谢",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                Text(
                    text = "本应用完全在本地进行分词和匹配，感谢以下优秀的开源技术支持：\n\n" +
                           "• Jetpack Compose / M3\n" +
                           "• Room Database\n" +
                           "• LSPosed Framework / Xposed Bridge API\n" +
                           "• Kotlin Coroutines & Serialization",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 22.sp
                )
            }
        }

        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun ChangelogItem(version: String, date: String, desc: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(version, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(date, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
        }
        Spacer(Modifier.height(4.dp))
        Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun isNewerVersion(current: String, latest: String): Boolean {
    val cleanCurrent = current.replace("v", "").replace("V", "").trim()
    val cleanLatest = latest.replace("v", "").replace("V", "").trim()
    if (cleanCurrent == cleanLatest) return false
    
    val currentParts = cleanCurrent.split(".").mapNotNull { it.toIntOrNull() }
    val latestParts = cleanLatest.split(".").mapNotNull { it.toIntOrNull() }
    
    val length = maxOf(currentParts.size, latestParts.size)
    for (i in 0 until length) {
        val currVal = currentParts.getOrElse(i) { 0 }
        val latVal = latestParts.getOrElse(i) { 0 }
        if (latVal > currVal) return true
        if (currVal > latVal) return false
    }
    return false
}

@Composable
private fun UpdateDialog(
    newVersion: String,
    changelog: String,
    downloadUrl: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("📢 发现新版本", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "最新版本: $newVersion",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "更新内容:",
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState())
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(12.dp)
                ) {
                    Text(
                        text = changelog.ifEmpty { "没有提供更新说明。" },
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    try {
                        val intent = android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(downloadUrl)
                        )
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        Toast.makeText(context, "无法打开下载链接", Toast.LENGTH_SHORT).show()
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("前往下载", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("以后再说")
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp)
    )
}
