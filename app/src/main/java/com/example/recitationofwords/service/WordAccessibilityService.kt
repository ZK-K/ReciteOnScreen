package com.example.recitationofwords.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.recitationofwords.core.MatchingEngine
import com.example.recitationofwords.data.AppDatabase
import com.example.recitationofwords.data.WordDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

data class MatchedNodeInfo(
    val bounds: Rect,
    val originalText: String,
    val matches: List<MatchingEngine.Match>
)

/**
 * 企业级无障碍服务。
 *
 * 性能优化列表：
 * 1. SharedPreferences 内存缓存：onAccessibilityEvent 是高频调用方法，
 *    每次读 SP（磁盘 I/O）有 ANR 风险。改为内存变量 + Listener 驱动更新。
 * 2. Trie 重建双重 debounce：Flow 收集后先 debounce 500ms 再重建，
 *    避免快速连续导入（如 3000 词批量写入）触发 3000 次 Trie 重建。
 * 3. mappings 版本号：使用 hashCode 检测词库是否真正变化，相同版本跳过重建。
 * 4. 屏幕事件 350ms debounce 保留（让屏幕稳定后再匹配）。
 */
class WordAccessibilityService : AccessibilityService() {
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var processingJob: Job? = null
    private var trieRebuildJob: Job? = null   // 独立的 Trie 重建 debounce Job

    private lateinit var wordDao: WordDao
    private val matchingEngine = MatchingEngine()

    // ──────────────────────────────────────────────────────
    // SharedPreferences 内存缓存（替代 onAccessibilityEvent 中的频繁 I/O）
    // ──────────────────────────────────────────────────────
    @Volatile private var cachedOverlayEnabled: Boolean = false
    @Volatile private var cachedMemoryCurveEnabled: Boolean = true
    @Volatile private var cachedBlockedPackages: Set<String> = emptySet()

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        when (key) {
            "overlay_enabled" -> cachedOverlayEnabled = prefs.getBoolean(key, false)
            "memory_curve_enabled" -> {
                cachedMemoryCurveEnabled = prefs.getBoolean(key, true)
                // 记忆曲线开关变化 → 强制重建 Trie（预计算 isActiveOnLoad 需要重算）
                triggerTrieRebuild(force = true)
            }
            "blocked_packages" -> {
                // 注意：必须用 getStringSet 返回的副本重新构建 Set，
                // 不能复用 SharedPreferences 内部持有的 Set 对象引用，
                // 否则部分 Android 版本因引用未变化而跳过通知。
                cachedBlockedPackages = HashSet(prefs.getStringSet(key, emptySet()) ?: emptySet())
            }
        }
        try {
            applicationContext.contentResolver.notifyChange(
                android.net.Uri.parse("content://com.example.recitationofwords.provider/settings"),
                null
            )
        } catch (e: Exception) {
            // content provider might not be initialized yet
        }
    }

    companion object {
        @Volatile
        private var isRunning = false
        fun isServiceRunning(): Boolean = isRunning
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        matchingEngine.expandedWordsProvider = { OverlayManager.expandedWords }
        OverlayManager.initTts(applicationContext)
        wordDao = AppDatabase.getDatabase(applicationContext).wordDao()

        // 初始化内存缓存
        val prefs = getSharedPreferences("recitation_prefs", Context.MODE_PRIVATE)
        cachedOverlayEnabled = prefs.getBoolean("overlay_enabled", false)
        cachedMemoryCurveEnabled = prefs.getBoolean("memory_curve_enabled", true)
        cachedBlockedPackages = prefs.getStringSet("blocked_packages", emptySet()) ?: emptySet()
        // 注册 Listener，后续变化自动同步到内存
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)

        // 监听数据库变化，带 debounce 的 Trie 重建
        serviceScope.launch {
            wordDao.getAllWordsFlow().collect { words ->
                try {
                    applicationContext.contentResolver.notifyChange(
                        android.net.Uri.parse("content://com.example.recitationofwords.provider/words"),
                        null
                    )
                } catch (e: Exception) {
                    // Ignore errors during boot/init
                }
                // 使用 debounce 合并快速连续的词库变化（如批量导入）
                // 不直接调用 loadMappings，而是触发防抖重建
                triggerTrieRebuild(words = words)
            }
        }
    }

    /**
     * 触发 Trie 重建，带 500ms debounce 防止批量导入时频繁重建。
     * @param words 最新词汇列表（null 表示从内存缓存获取）
     * @param force 是否跳过版本检查，强制重建（用于设置变化时）
     */
    private var pendingWords: List<com.example.recitationofwords.data.WordEntity>? = null

    private fun triggerTrieRebuild(
        words: List<com.example.recitationofwords.data.WordEntity>? = null,
        force: Boolean = false
    ) {
        if (words != null) pendingWords = words
        trieRebuildJob?.cancel()
        trieRebuildJob = serviceScope.launch {
            delay(500) // 500ms debounce：合并快速连续更新
            val latestWords = pendingWords ?: return@launch
            withContext(Dispatchers.Default) {
                val ebbEnabled = cachedMemoryCurveEnabled
                val mappings = buildMappings(latestWords)
                // 版本号：使用词汇内容的 hashCode，相同内容不重建
                val version = if (force) -1L else mappings.hashCode().toLong()
                matchingEngine.loadMappings(mappings, ebbinghausEnabled = ebbEnabled, version = version)
            }
        }
    }

    /**
     * 将 WordEntity 列表转换为 MatchingEngine.Mapping 列表。
     * 复用逻辑，Service 和 ViewModel 共用相同的映射规则。
     */
    private fun buildMappings(words: List<com.example.recitationofwords.data.WordEntity>): List<MatchingEngine.Mapping> {
        return words.flatMap { word ->
            val fullExplanation = word.meanings.joinToString(" / ") { m ->
                if (m.partOfSpeech.isNotBlank()) "[${m.partOfSpeech}] ${m.definition}" else m.definition
            }
            word.meanings.flatMap { meaning ->
                val subDefs = meaning.definition
                    .split(Regex("[;；、,，]"))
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

    private var lastMatchedElements: List<MatchedNodeInfo> = emptyList()

    data class RawNodeData(
        val text: String,
        val bounds: Rect
    )

    // Launcher 包名集合，上划回主屏时快速清除贴片
    private val launcherPackages: Set<String> by lazy {
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
                addCategory(android.content.Intent.CATEGORY_HOME)
            }
            val resolveInfos = packageManager.queryIntentActivities(intent, 0)
            resolveInfos.map { it.activityInfo.packageName }.toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // ── 热路径优化：全部读内存变量，零磁盘 I/O ──
        val activePackage = event.packageName?.toString()
        if (activePackage != null) {
            if (activePackage == packageName) return

            // 用户回到主屏（Launcher）时，立即清除所有悬浮贴片
            if (launcherPackages.contains(activePackage) &&
                event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                processingJob?.cancel()
                OverlayManager.clearOverlays()
                lastMatchedElements = emptyList()
                return
            }

            // 应用黑名单过滤（读内存缓存，不走 SharedPreferences）
            if (cachedBlockedPackages.contains(activePackage)) {
                processingJob?.cancel()
                OverlayManager.clearOverlays()
                OverlayManager.expandedWords.clear()
                lastMatchedElements = emptyList()
                return
            }
        }

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                lastMatchedElements = emptyList()
                OverlayManager.clearOverlays()
                OverlayManager.expandedWords.clear()
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                // 窗口状态突变（打开/关闭评论区、弹窗、底部面板等）
                // 立即清除旧贴片，防止旧内容的悬浮贴片残留在已关闭面板的位置
                processingJob?.cancel()
                lastMatchedElements = emptyList()
                OverlayManager.clearOverlays()
                OverlayManager.expandedWords.clear()
                // 清除完成后再做防抖扫描，给新窗口贴上新贴片
                processingJob = serviceScope.launch {
                    delay(350)
                    if (!cachedOverlayEnabled) return@launch
                    val root = rootInActiveWindow ?: return@launch
                    val rootPackage = root.packageName?.toString()
                    if (rootPackage != null && cachedBlockedPackages.contains(rootPackage)) {
                        root.recycle()
                        return@launch
                    }
                    val rawNodes = mutableListOf<RawNodeData>()
                    extractTextNodes(root, rawNodes)
                    root.recycle()
                    val ignoreMemoryCurve = !cachedMemoryCurveEnabled
                    val matchedElements = withContext(Dispatchers.Default) {
                        val matchesList = mutableListOf<MatchedNodeInfo>()
                        for (rawNode in rawNodes) {
                            if (!isActive) break
                            val matches = matchingEngine.findMatches(rawNode.text, ignoreMemoryCurve = ignoreMemoryCurve)
                            if (matches.isNotEmpty()) {
                                matchesList.add(MatchedNodeInfo(rawNode.bounds, rawNode.text, matches))
                            }
                        }
                        matchesList
                    }
                    val limitedMatches = if (matchedElements.size > 12) matchedElements.take(12) else matchedElements
                    lastMatchedElements = limitedMatches
                    if (limitedMatches.isNotEmpty()) {
                        OverlayManager.updateOverlays(this@WordAccessibilityService, limitedMatches)
                    }
                }
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                // 同一窗口内的内容更新（文字加载、列表刷新等）
                // 纯防抖：不立即清除，减少滚动时的贴片闪烁感
                processingJob?.cancel()
                processingJob = serviceScope.launch {
                    delay(350) // 屏幕稳定防抖

                    if (!cachedOverlayEnabled) {
                        lastMatchedElements = emptyList()
                        OverlayManager.clearOverlays()
                        return@launch
                    }

                    val root = rootInActiveWindow ?: return@launch

                    // 再次检查根窗口包名（防止系统事件导致误扫黑名单 App）
                    val rootPackage = root.packageName?.toString()
                    if (rootPackage != null && cachedBlockedPackages.contains(rootPackage)) {
                        root.recycle()
                        lastMatchedElements = emptyList()
                        OverlayManager.clearOverlays()
                        OverlayManager.expandedWords.clear()
                        return@launch
                    }

                    val rawNodes = mutableListOf<RawNodeData>()
                    extractTextNodes(root, rawNodes)
                    root.recycle()

                    val ignoreMemoryCurve = !cachedMemoryCurveEnabled
                    val matchedElements = withContext(Dispatchers.Default) {
                        val matchesList = mutableListOf<MatchedNodeInfo>()
                        for (rawNode in rawNodes) {
                            if (!isActive) break
                            val matches = matchingEngine.findMatches(rawNode.text, ignoreMemoryCurve = ignoreMemoryCurve)
                            if (matches.isNotEmpty()) {
                                matchesList.add(MatchedNodeInfo(rawNode.bounds, rawNode.text, matches))
                            }
                        }
                        matchesList
                    }

                    val limitedMatches = if (matchedElements.size > 12) matchedElements.take(12) else matchedElements

                    if (limitedMatches == lastMatchedElements) return@launch

                    lastMatchedElements = limitedMatches
                    OverlayManager.updateOverlays(this@WordAccessibilityService, limitedMatches)
                }
            }
        }
    }

    private fun extractTextNodes(node: AccessibilityNodeInfo?, result: MutableList<RawNodeData>) {
        if (node == null || !node.isVisibleToUser) return

        if (node.text != null && node.text.isNotBlank()) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (bounds.width() > 0 && bounds.height() > 0) {
                result.add(RawNodeData(node.text.toString(), bounds))
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            extractTextNodes(child, result)
            child?.recycle()
        }
    }

    override fun onInterrupt() {
        OverlayManager.clearOverlays()
        OverlayManager.expandedWords.clear()
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        // 注销 SharedPreferences Listener，防止内存泄漏
        try {
            getSharedPreferences("recitation_prefs", Context.MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(prefsListener)
        } catch (e: Exception) { /* ignore */ }
        serviceScope.cancel()
        OverlayManager.clearOverlays()
        OverlayManager.expandedWords.clear()
        OverlayManager.shutdownTts()
    }
}
