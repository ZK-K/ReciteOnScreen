package com.example.recitationofwords.ui.main

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recitationofwords.data.WordMeaning
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey

@Composable
fun VocabTab(
    viewModel: MainScreenViewModel,
    onItemClick: (NavKey) -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()

    var listFilter by remember { mutableIntStateOf(0) }
    var addPanelExpanded by remember { mutableStateOf(false) }
    var isImportDialogOpen by remember { mutableStateOf(false) }
    var newWord by remember { mutableStateOf("") }
    var meaningsList by remember { mutableStateOf(listOf(WordMeaning("", ""))) }
    var importText by remember { mutableStateOf("") }

    // 在 Composable 根上下文（合法的 @Composable 环境）中进行过滤和 Memoize
    val filteredWords = remember(state, listFilter) {
        if (state is MainScreenUiState.Success) {
            val words = (state as MainScreenUiState.Success).data
            if (listFilter == 0) words.filter { it.status == 0 } else words.filter { it.status == 1 }
        } else {
            emptyList()
        }
    }

    // 批量导入对话框
    if (isImportDialogOpen) {
        AlertDialog(
            onDismissRequest = { isImportDialogOpen = false },
            title = { Text("批量导入生词") },
            text = {
                Column {
                    Text(
                        "支持格式：\n1. 单词, 释义  (apple, n. 苹果)\n2. 单词 释义  (apple n. 苹果)\n3. 纯单词列表（每行一个）\n\n请在下方粘贴文本：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        placeholder = { Text("请输入或粘贴文本...") },
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        maxLines = 20
                    )
                    importProgress?.let { (done, total) ->
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { if (total > 0) done.toFloat() / total else 0f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("导入中... $done / $total", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (importText.isNotBlank()) {
                        viewModel.importWords(importText) { count ->
                            Toast.makeText(context, "成功导入 $count 个生词！", Toast.LENGTH_SHORT).show()
                            isImportDialogOpen = false
                            importText = ""
                        }
                    }
                }) { Text("开始导入") }
            },
            dismissButton = {
                TextButton(onClick = { isImportDialogOpen = false }) { Text("取消") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        // ── 0. 内置词书馆横幅 ──
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "📚 内置词馆",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "精选高中、大学、考研词书，一键导入去重",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    Button(
                        onClick = { onItemClick(com.example.recitationofwords.BookLibrary) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("进入词馆", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // ── 顶栏：过滤 Chips + 操作按钮 ──
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 过滤 Chips
                if (state is MainScreenUiState.Success) {
                    val words = (state as MainScreenUiState.Success).data
                    val (activeCount, masteredCount) = remember(words) {
                        words.count { it.status == 0 } to words.count { it.status == 1 }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = listFilter == 0,
                            onClick = { listFilter = 0 },
                            label = { Text("📖 学习中 ($activeCount)") }
                        )
                        FilterChip(
                            selected = listFilter == 1,
                            onClick = { listFilter = 1 },
                            label = { Text("✅ 已掌握 ($masteredCount)") }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // 操作按钮行
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { addPanelExpanded = !addPanelExpanded },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (addPanelExpanded) "收起" else "添加单词", fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = { isImportDialogOpen = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("📥 批量导入", fontSize = 13.sp)
                    }
                }

                // 快捷操作（演示 + 清空）
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = {
                            viewModel.loadDemoWords()
                            Toast.makeText(context, "已导入演示词库", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("演示词库", fontSize = 12.sp)
                    }
                    TextButton(
                        onClick = {
                            viewModel.clearAll()
                            Toast.makeText(context, "词库已清空", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("清空词库", fontSize = 12.sp)
                    }
                }
            }
        }

        // ── 添加单词面板（可折叠）──
        item {
            AnimatedVisibility(
                visible = addPanelExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "添加新单词",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        OutlinedTextField(
                            value = newWord,
                            onValueChange = { newWord = it },
                            label = { Text("英文单词") },
                            placeholder = { Text("apple") },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        )
                        Text("释义：", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        meaningsList.forEachIndexed { index, meaning ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = meaning.partOfSpeech,
                                    onValueChange = {
                                        val l = meaningsList.toMutableList()
                                        l[index] = meaning.copy(partOfSpeech = it)
                                        meaningsList = l
                                    },
                                    label = { Text("词性") },
                                    placeholder = { Text("n.") },
                                    modifier = Modifier.width(80.dp).padding(end = 4.dp)
                                )
                                OutlinedTextField(
                                    value = meaning.definition,
                                    onValueChange = {
                                        val l = meaningsList.toMutableList()
                                        l[index] = meaning.copy(definition = it)
                                        meaningsList = l
                                    },
                                    label = { Text("中文解释") },
                                    placeholder = { Text("苹果") },
                                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                                )
                                if (meaningsList.size > 1) {
                                    IconButton(onClick = {
                                        val l = meaningsList.toMutableList()
                                        l.removeAt(index)
                                        meaningsList = l
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { meaningsList = meaningsList + WordMeaning("", "") }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("添加词性", fontSize = 13.sp)
                            }
                            Button(onClick = {
                                val valid = meaningsList.filter { it.definition.isNotBlank() }
                                if (newWord.isNotBlank() && valid.isNotEmpty()) {
                                    viewModel.addWord(newWord, valid)
                                    newWord = ""
                                    meaningsList = listOf(WordMeaning("", ""))
                                    addPanelExpanded = false
                                    Toast.makeText(context, "添加成功", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "请填入单词和至少一个释义", Toast.LENGTH_SHORT).show()
                                }
                            }) { Text("添加到词库") }
                        }
                    }
                }
            }
        }

        // ── 词单列表 ──
        when (val s = state) {
            MainScreenUiState.Loading -> item {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is MainScreenUiState.Error -> item {
                Text("加载出错: ${s.throwable.message}", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
            }
            is MainScreenUiState.Success -> {
                if (filteredWords.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    if (listFilter == 0) "📭" else "🎓",
                                    fontSize = 40.sp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    if (listFilter == 0) "还没有正在学习的单词\n点击上方「添加单词」开始吧" else "暂无已掌握的单词",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filteredWords, key = { it.id }) { word ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(word.word, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    word.meanings.forEach { m ->
                                        val text = if (m.partOfSpeech.isNotBlank()) "[${m.partOfSpeech}] ${m.definition}" else m.definition
                                        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (word.status == 1) {
                                        TextButton(
                                            onClick = { viewModel.updateWordStatus(word, 0) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) { Text("重新学习", fontSize = 11.sp) }
                                    } else {
                                        if (word.reviewCount > 0) {
                                            Text("已查${word.reviewCount}次", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                                        }
                                        TextButton(
                                            onClick = { viewModel.updateWordStatus(word, 1) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) { Text("已掌握", fontSize = 11.sp) }
                                    }
                                    IconButton(onClick = { viewModel.deleteWord(word) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f))
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }
}
