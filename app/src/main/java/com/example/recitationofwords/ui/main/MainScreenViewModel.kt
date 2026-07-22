package com.example.recitationofwords.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recitationofwords.core.MatchingEngine
import com.example.recitationofwords.data.DataRepository
import com.example.recitationofwords.data.WordEntity
import com.example.recitationofwords.data.WordMeaning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.recitationofwords.data.WebDavHelper

class MainScreenViewModel(private val repository: DataRepository) : ViewModel() {
    private val matchingEngine = MatchingEngine()

    // Demo states
    private val _demoInput = MutableStateFlow("我喜欢在屏幕上学习英语词汇，尤其是吃苹果和香蕉的时候。")
    val demoInput = _demoInput.asStateFlow()

    private val _demoMatches = MutableStateFlow<List<MatchingEngine.Match>>(emptyList())
    val demoMatches = _demoMatches.asStateFlow()

    private val _overlayEnabled = MutableStateFlow(false)
    val overlayEnabled = _overlayEnabled.asStateFlow()

    private val _stickerColorMode = MutableStateFlow("theme")
    val stickerColorMode = _stickerColorMode.asStateFlow()

    private val _memoryCurveEnabled = MutableStateFlow(true)
    val memoryCurveEnabled = _memoryCurveEnabled.asStateFlow()

    private val _stickerFontSizeOffset = MutableStateFlow(0)
    val stickerFontSizeOffset = _stickerFontSizeOffset.asStateFlow()

    private val _stickerUnderline = MutableStateFlow(true)
    val stickerUnderline = _stickerUnderline.asStateFlow()

    private val _stickerBold = MutableStateFlow(true)
    val stickerBold = _stickerBold.asStateFlow()

    private val _themeColor = MutableStateFlow("coral")
    val themeColor = _themeColor.asStateFlow()

    // Installed applications state and loading
    data class AppInfo(
        val packageName: String,
        val label: String,
        val isBlocked: Boolean
    )

    private val _installedApps = MutableStateFlow<List<AppInfo>>(emptyList())
    val installedApps = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps = _isLoadingApps.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing = _isSyncing.asStateFlow()

    // 导入进度状态
    private val _importProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val importProgress = _importProgress.asStateFlow()

    fun loadInstalledApps(context: android.content.Context) {
        viewModelScope.launch {
            _isLoadingApps.value = true
            val apps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val intent = android.content.Intent(android.content.Intent.ACTION_MAIN, null).apply {
                    addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                }
                val resolveInfos = pm.queryIntentActivities(intent, 0)
                val prefs = context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
                val blocked = prefs.getStringSet("blocked_packages", emptySet()) ?: emptySet()
                
                resolveInfos.mapNotNull { resolveInfo ->
                    val packageName = resolveInfo.activityInfo.packageName
                    val label = resolveInfo.loadLabel(pm).toString()
                    if (packageName == context.packageName) null
                    else AppInfo(packageName, label, blocked.contains(packageName))
                }.distinctBy { it.packageName }.sortedBy { it.label }
            }
            _installedApps.value = apps
            _isLoadingApps.value = false
        }
    }

    fun toggleAppBlock(context: android.content.Context, packageName: String) {
        val prefs = context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
        // 注意：getStringSet 返回的集合不能直接修改再 put 回去
        // 部分 Android 版本会因引用相同而跳过通知，需创建全新的 HashSet 实例
        val current = prefs.getStringSet("blocked_packages", emptySet()) ?: emptySet()
        val newBlocked = HashSet(current)  // 强制创建新对象引用
        if (newBlocked.contains(packageName)) {
            newBlocked.remove(packageName)
        } else {
            newBlocked.add(packageName)
        }
        // 先清除旧值再写入新值，保证 OnSharedPreferenceChangeListener 一定被触发
        prefs.edit()
            .remove("blocked_packages")
            .commit()
        prefs.edit()
            .putStringSet("blocked_packages", newBlocked)
            .apply()

        _installedApps.value = _installedApps.value.map { app ->
            if (app.packageName == packageName) {
                app.copy(isBlocked = newBlocked.contains(packageName))
            } else {
                app
            }
        }
    }

    fun backupToWebDav(
        context: android.content.Context,
        url: String,
        username: String,
        password: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            _isSyncing.value = true
            val result = withContext(Dispatchers.IO) {
                try {
                    val words = repository.words.first()
                    val jsonString = kotlinx.serialization.json.Json.encodeToString(
                        kotlinx.serialization.builtins.ListSerializer(WordEntity.serializer()),
                        words
                    )
                    
                    val prefs = context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
                    prefs.edit().apply {
                        putString("webdav_url", url)
                        putString("webdav_username", username)
                        putString("webdav_password", password)
                    }.apply()
                    
                    WebDavHelper.uploadBackup(url, username, password, jsonString)
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            _isSyncing.value = false
            onResult(result)
        }
    }
    
    fun restoreFromWebDav(
        context: android.content.Context,
        url: String,
        username: String,
        password: String,
        onResult: (Result<Int>) -> Unit
    ) {
        viewModelScope.launch {
            _isSyncing.value = true
            val result = withContext(Dispatchers.IO) {
                try {
                    val prefs = context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
                    prefs.edit().apply {
                        putString("webdav_url", url)
                        putString("webdav_username", username)
                        putString("webdav_password", password)
                    }.apply()

                    val downloadResult = WebDavHelper.downloadBackup(url, username, password)
                    if (downloadResult.isSuccess) {
                        val jsonContent = downloadResult.getOrThrow()
                        val remoteWords = kotlinx.serialization.json.Json.decodeFromString(
                            kotlinx.serialization.builtins.ListSerializer(WordEntity.serializer()),
                            jsonContent
                        )
                        
                        val localWords = repository.words.first()
                        val localWordsMap = localWords.associateBy { it.word.lowercase() }
                        val toInsertOrUpdate = mutableListOf<WordEntity>()
                        
                        for (remoteWord in remoteWords) {
                            val key = remoteWord.word.lowercase()
                            val localWord = localWordsMap[key]
                            if (localWord != null) {
                                val mergedMeanings = (localWord.meanings + remoteWord.meanings)
                                    .distinctBy { it.partOfSpeech.trim().lowercase() + ":" + it.definition.trim().lowercase() }
                                
                                val merged = localWord.copy(
                                    meanings = mergedMeanings,
                                    status = if (localWord.status == 1 || remoteWord.status == 1) 1 else 0,
                                    reviewCount = maxOf(localWord.reviewCount, remoteWord.reviewCount),
                                    lastReviewTime = maxOf(localWord.lastReviewTime, remoteWord.lastReviewTime)
                                )
                                if (merged != localWord) {
                                    toInsertOrUpdate.add(merged)
                                }
                            } else {
                                toInsertOrUpdate.add(remoteWord.copy(id = 0))
                            }
                        }
                        
                        if (toInsertOrUpdate.isNotEmpty()) {
                            repository.insertAll(toInsertOrUpdate)
                        }
                        
                        Result.success(toInsertOrUpdate.size)
                    } else {
                        Result.failure(downloadResult.exceptionOrNull() ?: Exception("Unknown error"))
                    }
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            _isSyncing.value = false
            onResult(result)
        }
    }

    fun checkOverlayState(context: android.content.Context) {
        val prefs = context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
        _overlayEnabled.value = prefs.getBoolean("overlay_enabled", false)
        _stickerColorMode.value = prefs.getString("sticker_color_mode", "theme") ?: "theme"
        _memoryCurveEnabled.value = prefs.getBoolean("memory_curve_enabled", true)
        _stickerFontSizeOffset.value = prefs.getInt("sticker_font_size_offset", 0)
        _stickerUnderline.value = prefs.getBoolean("sticker_underline", true)
        _stickerBold.value = prefs.getBoolean("sticker_bold", true)
        _themeColor.value = prefs.getString("theme_color", "coral") ?: "coral"
    }

    fun toggleOverlay(context: android.content.Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().putBoolean("overlay_enabled", enabled).apply()
        _overlayEnabled.value = enabled
        if (!enabled) {
            com.example.recitationofwords.service.OverlayManager.clearOverlays()
        }
    }

    fun setStickerColorMode(context: android.content.Context, mode: String) {
        val prefs = context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().putString("sticker_color_mode", mode).apply()
        _stickerColorMode.value = mode
    }

    fun setMemoryCurveEnabled(context: android.content.Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().putBoolean("memory_curve_enabled", enabled).apply()
        _memoryCurveEnabled.value = enabled
    }

    fun setStickerFontSizeOffset(context: android.content.Context, offset: Int) {
        val prefs = context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().putInt("sticker_font_size_offset", offset).apply()
        _stickerFontSizeOffset.value = offset
    }

    fun setStickerUnderline(context: android.content.Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().putBoolean("sticker_underline", enabled).apply()
        _stickerUnderline.value = enabled
    }

    fun setStickerBold(context: android.content.Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().putBoolean("sticker_bold", enabled).apply()
        _stickerBold.value = enabled
    }

    fun setThemeColor(context: android.content.Context, color: String) {
        val prefs = context.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().putString("theme_color", color).apply()
        _themeColor.value = color
    }

    // ── Trie 重建防抖 Job ──
    private var trieRebuildJob: Job? = null

    /**
     * uiState Flow：收集词库变化 → 异步重建 Trie（防抖 500ms）→ 更新 UI 状态。
     *
     * 优化：loadMappings 移至 Dispatchers.Default 后台线程，
     * 不阻塞 StateFlow 的收集和 UI 渲染。
     */
    val uiState: StateFlow<MainScreenUiState> =
        repository.words
            .map<List<WordEntity>, MainScreenUiState> { words ->
                // 触发 Trie 异步重建（带防抖，不阻塞此处）
                scheduleDemoTrieRebuild(words)
                MainScreenUiState.Success(words)
            }
            .catch { emit(MainScreenUiState.Error(it)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainScreenUiState.Loading)

    /**
     * 在后台线程重建 Demo 用 Trie，带 300ms 防抖。
     * 避免批量导入时频繁触发 Trie 重建阻塞 UI Flow。
     */
    private fun scheduleDemoTrieRebuild(words: List<WordEntity>) {
        trieRebuildJob?.cancel()
        trieRebuildJob = viewModelScope.launch {
            delay(300) // Demo ViewModel 的 Trie 重建防抖（比 Service 短，因为 Demo 优先刷新）
            withContext(Dispatchers.Default) {
                val mappings = buildMappingsFromWords(words)
                val version = mappings.hashCode().toLong()
                matchingEngine.loadMappings(
                    mappings = mappings,
                    ebbinghausEnabled = false, // Demo 沙盒始终忽略记忆曲线
                    version = version
                )
            }
            // Trie 重建完成后更新 demo 预览
            runReplacement()
        }
    }

    /**
     * 将 WordEntity 列表转换为 Mapping 列表（与 Service 逻辑保持一致）。
     * 提取为独立函数避免两处重复逻辑。
     */
    private fun buildMappingsFromWords(words: List<WordEntity>): List<MatchingEngine.Mapping> {
        return words.flatMap { word ->
            val fullExplanation = word.meanings.joinToString(" / ") { m ->
                if (m.partOfSpeech.isNotBlank()) "[${m.partOfSpeech}] ${m.definition}" else m.definition
            }
            word.meanings.flatMap { meaning ->
                val subDefs = meaning.definition
                    .split(DEFINITION_SPLIT_REGEX)
                    .map { it.trim() }
                    .filter { it.length >= 2 }
                val keys = if (subDefs.size > 1) subDefs else listOf(meaning.definition.trim())
                keys.map { key ->
                    MatchingEngine.Mapping(
                        key = key,
                        replacement = word.word,
                        explanation = "${word.word} -> $fullExplanation",
                        status = word.status,
                        reviewCount = word.reviewCount,
                        lastReviewTime = word.lastReviewTime
                    )
                }
            }
        }
    }

    fun updateDemoInput(text: String) {
        _demoInput.value = text
        runReplacement()
    }

    private fun runReplacement() {
        _demoMatches.value = matchingEngine.findMatches(_demoInput.value, ignoreMemoryCurve = true)
    }

    fun addWord(word: String, meanings: List<WordMeaning>) {
        viewModelScope.launch {
            val trimmedWord = word.trim()
            if (trimmedWord.isNotBlank() && meanings.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    val existingWord = (uiState.value as? MainScreenUiState.Success)?.data?.find {
                        it.word.equals(trimmedWord, ignoreCase = true)
                    }
                    if (existingWord != null) {
                        val mergedMeanings = (existingWord.meanings + meanings)
                            .distinctBy { it.partOfSpeech.trim().lowercase() + ":" + it.definition.trim().lowercase() }
                        repository.updateWord(existingWord.copy(meanings = mergedMeanings))
                    } else {
                        repository.insertWord(WordEntity(word = trimmedWord, meanings = meanings))
                    }
                }
            }
        }
    }

    fun updateWordStatus(word: WordEntity, status: Int) {
        viewModelScope.launch {
            val updated = word.copy(
                status = status,
                reviewCount = if (status == 0) 0 else word.reviewCount,
                lastReviewTime = if (status == 0) 0L else word.lastReviewTime
            )
            repository.updateWord(updated)
        }
    }

    fun resetReviewWord(word: WordEntity) {
        viewModelScope.launch {
            val updated = word.copy(
                reviewCount = 0,
                lastReviewTime = 0L
            )
            repository.updateWord(updated)
        }
    }

    fun deleteWord(word: WordEntity) {
        viewModelScope.launch {
            repository.deleteWord(word)
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            repository.clearAll()
        }
    }

    /**
     * 批量导入外部词库（支持进度回调与合并去重）。
     * 解析在 Default 线程，DB 写入在 IO 线程做合并去重，防止覆盖已有学习进度。
     */
    fun importWords(text: String, onComplete: (Int) -> Unit) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.Default) {
                parseImportText(text)
            }
            if (parsed.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    val currentLocalWords = (uiState.value as? MainScreenUiState.Success)?.data ?: emptyList()
                    val localMap = currentLocalWords.associateBy { it.word.lowercase() }.toMutableMap()

                    val toUpsert = mutableListOf<WordEntity>()
                    for (item in parsed) {
                        val key = item.word.lowercase()
                        val existing = localMap[key]
                        if (existing != null) {
                            val mergedMeanings = (existing.meanings + item.meanings)
                                .distinctBy { it.partOfSpeech.trim().lowercase() + ":" + it.definition.trim().lowercase() }
                            val updated = existing.copy(meanings = mergedMeanings)
                            localMap[key] = updated
                            toUpsert.add(updated)
                        } else {
                            localMap[key] = item
                            toUpsert.add(item)
                        }
                    }

                    if (toUpsert.isNotEmpty()) {
                        repository.insertAll(toUpsert.distinctBy { it.word.lowercase() })
                    }
                }
            }
            onComplete(parsed.size)
        }
    }

    /**
     * 解析导入文本。
     * 所有 Regex 提升为 companion object 级常量，避免每次调用重新编译正则表达式。
     */
    private fun parseImportText(text: String): List<WordEntity> {
        val result = mutableListOf<WordEntity>()
        val lines = text.split("\n")

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            
            val parts = when {
                trimmed.contains(",") -> trimmed.split(COMMA_REGEX, 2)
                trimmed.contains("，") -> trimmed.split(FULL_COMMA_REGEX, 2)
                trimmed.contains("\t") -> trimmed.split(TAB_REGEX, 2)
                trimmed.contains("  ") -> trimmed.split(DOUBLE_SPACE_REGEX, 2)
                else -> {
                    val match = SPACE_SPLIT_REGEX.find(trimmed)
                    if (match != null) {
                        val w = match.groupValues[1].trim()
                        val rest = match.groupValues[2].trim()
                        if (w.all { it.isLetter() || it == ' ' || it == '\'' || it == '-' }) {
                            listOf(w, rest)
                        } else {
                            listOf(trimmed)
                        }
                    } else {
                        listOf(trimmed)
                    }
                }
            }
            
            val word = parts[0].trim()
            if (word.isEmpty()) continue
            
            val meaningsList = mutableListOf<WordMeaning>()
            if (parts.size > 1) {
                val rawMeanings = parts[1].trim()
                val splitMeanings = rawMeanings.split(SEMICOLON_REGEX)
                for (m in splitMeanings) {
                    val mTrimmed = m.trim()
                    if (mTrimmed.isEmpty()) continue
                    
                    val matchResult = POS_DOT_REGEX.find(mTrimmed)
                    if (matchResult != null) {
                        meaningsList.add(WordMeaning(matchResult.groupValues[1].trim(), matchResult.groupValues[2].trim()))
                    } else {
                        val matchBracket = BRACKET_REGEX.find(mTrimmed)
                        if (matchBracket != null) {
                            meaningsList.add(WordMeaning(matchBracket.groupValues[1].trim() + ".", matchBracket.groupValues[2].trim()))
                        } else {
                            val matchSpace = SPACE_POS_REGEX.find(mTrimmed)
                            if (matchSpace != null) {
                                meaningsList.add(WordMeaning(matchSpace.groupValues[1].trim() + ".", matchSpace.groupValues[2].trim()))
                            } else {
                                meaningsList.add(WordMeaning("", mTrimmed))
                            }
                        }
                    }
                }
            }
            
            if (meaningsList.isEmpty()) {
                meaningsList.add(WordMeaning("", ""))
            }
            
            result.add(WordEntity(word = word, meanings = meaningsList))
        }
        return result
    }

    fun loadDemoWords() {
        viewModelScope.launch {
            val demoList = listOf(
                WordEntity(word = "apple", meanings = listOf(WordMeaning("n.", "苹果"))),
                WordEntity(word = "banana", meanings = listOf(WordMeaning("n.", "香蕉"))),
                WordEntity(word = "orange", meanings = listOf(WordMeaning("n.", "橘子"), WordMeaning("adj.", "橙色的"))),
                WordEntity(word = "vocabulary", meanings = listOf(WordMeaning("n.", "词汇"))),
                WordEntity(word = "learning", meanings = listOf(WordMeaning("n.", "学习"))),
                WordEntity(word = "replace", meanings = listOf(WordMeaning("v.", "替换"), WordMeaning("vt.", "取代"))),
                WordEntity(word = "screen", meanings = listOf(WordMeaning("n.", "屏幕")))
            )
            repository.insertAll(demoList)
        }
    }

    companion object {
        // ── 所有正则表达式提升为编译时常量（仅编译一次，全生命周期复用）──
        private val DEFINITION_SPLIT_REGEX = Regex("[;；、,，]")
        private val COMMA_REGEX = Regex(",")
        private val FULL_COMMA_REGEX = Regex("，")
        private val TAB_REGEX = Regex("\t")
        private val DOUBLE_SPACE_REGEX = Regex("  ")
        private val SPACE_SPLIT_REGEX = Regex("""^([a-zA-Z\-'\s]+?)\s+(.*)$""")
        private val SEMICOLON_REGEX = Regex("[;；]")
        private val POS_DOT_REGEX = Regex("""^([a-zA-Z]+\.)\s*(.*)$""")
        private val BRACKET_REGEX = Regex("""^[\[\(\]\（]([a-zA-Z\u4e00-\u9fa5]+)[\]\)）]\s*(.*)$""")
        private val SPACE_POS_REGEX = Regex("""^(n|v|adj|adv|prep|pron|art|num|conj|interj|vt|vi)\s+(.*)$""", RegexOption.IGNORE_CASE)
    }
}

sealed interface MainScreenUiState {
    object Loading : MainScreenUiState
    data class Error(val throwable: Throwable) : MainScreenUiState
    data class Success(val data: List<WordEntity>) : MainScreenUiState
}
