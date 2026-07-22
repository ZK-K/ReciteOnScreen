package com.example.recitationofwords.ui.library

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recitationofwords.data.BookEntity
import com.example.recitationofwords.data.BookWordEntity
import com.example.recitationofwords.data.WordMeaning
import com.example.recitationofwords.data.DataRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Clear
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.Dialog

/**
 * 全局共享的 Json 解析器（顶层单例）。
 * 企业级最佳实践：Json 配置对象创建开销大，不应在 Composable 重组或方法调用中重复分配。
 * 与 DataRepository.kt 中的 sharedJson 逻辑相同，各自内部独立声明以避免跨模块循环依赖。
 */
private val libraryJson = Json { ignoreUnknownKeys = true }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookLibraryScreen(
    repository: DataRepository,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    var categories by remember { mutableStateOf(listOf("网络搜集1", "刘晓艳")) }
    var selectedTab by remember { mutableStateOf(0) }
    var books by remember { mutableStateOf(emptyList<BookEntity>()) }
    var isLoadingBooks by remember { mutableStateOf(true) }
    var importingBookId by remember { mutableStateOf<String?>(null) }
    
    // Map to hold word count for each book so we display it on the card
    var bookWordCounts by remember { mutableStateOf(emptyMap<String, Int>()) }

    var searchQuery by remember { mutableStateOf("") }
    var searchResultsBooks by remember { mutableStateOf(emptyList<BookEntity>()) }
    var searchResultsWords by remember { mutableStateOf(emptyList<BookWordEntity>()) }
    var isSearching by remember { mutableStateOf(false) }
    var importingWordId by remember { mutableStateOf<Int?>(null) }

    // ── 词书导入进度状态 ──
    // Pair<已处理数, 总数>，null 表示未在导入
    var importProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var importingBookName by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val dbCategories = repository.getCategories()
            if (dbCategories.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    categories = dbCategories
                }
            }
        }
    }

    LaunchedEffect(selectedTab, categories) {
        isLoadingBooks = true
        val currentCategory = categories.getOrNull(selectedTab) ?: categories.firstOrNull() ?: "网络搜集1"
        
        withContext(Dispatchers.IO) {
            val list = repository.getBooksByCategory(currentCategory)
            
            val bookDao = com.example.recitationofwords.data.PrepackagedDatabase.getDatabase(context).bookDao()
            val counts = list.associate { book ->
                book.id to bookDao.getWordCountForBook(book.id)
            }
            
            withContext(Dispatchers.Main) {
                books = list
                bookWordCounts = bookWordCounts + counts
                isLoadingBooks = false
            }
        }
    }

    LaunchedEffect(searchQuery) {
        if (searchQuery.trim().isBlank()) {
            searchResultsBooks = emptyList()
            searchResultsWords = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        
        isSearching = true
        delay(300) // 搜索防抖

        withContext(Dispatchers.IO) {
            val matchedBooks = repository.searchBooksInLibrary(searchQuery.trim())
            val matchedWords = repository.searchWordsInLibrary(searchQuery.trim())
            
            val bookDao = com.example.recitationofwords.data.PrepackagedDatabase.getDatabase(context).bookDao()
            val counts = matchedBooks.associate { book ->
                book.id to bookDao.getWordCountForBook(book.id)
            }
            
            withContext(Dispatchers.Main) {
                searchResultsBooks = matchedBooks
                searchResultsWords = matchedWords
                bookWordCounts = bookWordCounts + counts
                isSearching = false
            }
        }
    }

    // ── 导入进度对话框 ──
    if (importProgress != null) {
        ImportProgressDialog(
            bookName = importingBookName,
            current = importProgress!!.first,
            total = importProgress!!.second
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("内置词书馆", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Search Input Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("搜索词书或单词 (如: 四级, abandon)") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "清除")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            if (searchQuery.trim().isNotEmpty()) {
                // SEARCH RESULTS MODE
                if (isSearching) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("正在搜索...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else if (searchResultsBooks.isEmpty() && searchResultsWords.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("未找到匹配的词书或单词", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (searchResultsBooks.isNotEmpty()) {
                            item {
                                Text(
                                    text = "📚 匹配的词书",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                            items(searchResultsBooks, key = { "book_${it.id}" }) { book ->
                                val wordCount = bookWordCounts[book.id] ?: 0
                                val isImporting = importingBookId == book.id
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(book.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text("词汇量: $wordCount", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (isImporting) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        } else {
                                            IconButton(
                                                onClick = {
                                                    importingBookId = book.id
                                                    importingBookName = book.name
                                                    importProgress = Pair(0, wordCount.coerceAtLeast(1))
                                                    coroutineScope.launch {
                                                        withContext(Dispatchers.IO) {
                                                            repository.importBook(book.id) { current, total ->
                                                                // 进度回调：切回主线程更新 UI
                                                                coroutineScope.launch(Dispatchers.Main) {
                                                                    importProgress = Pair(current, total)
                                                                }
                                                            }
                                                        }
                                                        importProgress = null
                                                        Toast.makeText(context, "《${book.name}》已成功导入", Toast.LENGTH_SHORT).show()
                                                        importingBookId = null
                                                    }
                                                },
                                                enabled = importingBookId == null
                                            ) {
                                                Icon(Icons.Default.Add, contentDescription = "导入词书", tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (searchResultsWords.isNotEmpty()) {
                            item {
                                Text(
                                    text = "📖 匹配的单词",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                            items(searchResultsWords, key = { "word_${it.id}" }) { bookWord ->
                                val isImportingWord = importingWordId == bookWord.id
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(bookWord.word, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(formatMeaning(bookWord.meaning), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (isImportingWord) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        } else {
                                            Button(
                                                onClick = {
                                                    importingWordId = bookWord.id
                                                    coroutineScope.launch {
                                                        withContext(Dispatchers.IO) {
                                                            repository.importSingleWord(bookWord)
                                                        }
                                                        Toast.makeText(context, "已将 '${bookWord.word}' 添加至生词本", Toast.LENGTH_SHORT).show()
                                                        importingWordId = null
                                                    }
                                                },
                                                enabled = importingWordId == null,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                                            ) {
                                                Text("添加", fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // CATEGORY BROWSE MODE
                TabRow(selectedTabIndex = selectedTab) {
                    categories.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }

                if (isLoadingBooks) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (books.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("暂无可用词书", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(books, key = { it.id }) { book ->
                            val wordCount = bookWordCounts[book.id] ?: 0
                            val isImporting = importingBookId == book.id
                            
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = book.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "包含单词: ${wordCount} 个",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    
                                    Spacer(modifier = Modifier.width(8.dp))
                                    
                                    if (isImporting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                    } else {
                                        Button(
                                            onClick = {
                                                importingBookId = book.id
                                                importingBookName = book.name
                                                importProgress = Pair(0, wordCount.coerceAtLeast(1))
                                                coroutineScope.launch {
                                                    withContext(Dispatchers.IO) {
                                                        repository.importBook(book.id) { current, total ->
                                                            // 进度回调切回主线程
                                                            coroutineScope.launch(Dispatchers.Main) {
                                                                importProgress = Pair(current, total)
                                                            }
                                                        }
                                                    }
                                                    importProgress = null
                                                    Toast.makeText(
                                                        context,
                                                        "《${book.name}》已成功导入生词本（已自动去重合并）",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                    importingBookId = null
                                                }
                                            },
                                            enabled = importingBookId == null,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("导入生词", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 词书导入进度对话框。
 * 显示 LinearProgressIndicator 和实时"已导入 X / Y 词"文字。
 */
@Composable
private fun ImportProgressDialog(
    bookName: String,
    current: Int,
    total: Int
) {
    val progress = if (total > 0) current.toFloat() / total.toFloat() else 0f

    Dialog(onDismissRequest = { /* 导入中不允许关闭 */ }) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "正在导入词书",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "《$bookName》",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(20.dp))

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primaryContainer,
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (total > 0) "已处理 $current / $total 个词汇" else "准备中…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (progress > 0f) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "正在进行去重合并，请稍候…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

/**
 * 格式化词义 JSON 为可读字符串。
 * 使用文件级 libraryJson 单例，避免每次 LazyColumn 重组时重新分配 Json 对象。
 */
private fun formatMeaning(meaningJson: String): String {
    return try {
        val meanings: List<WordMeaning> = libraryJson.decodeFromString(meaningJson)
        meanings.joinToString(" / ") { m ->
            if (m.partOfSpeech.isNotBlank()) "[${m.partOfSpeech}] ${m.definition}" else m.definition
        }
    } catch (e: Exception) {
        meaningJson
    }
}
