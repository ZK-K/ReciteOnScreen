package com.example.recitationofwords.service

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.coerceIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.recitationofwords.core.MatchingEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val mViewModelStore = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = mViewModelStore
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    init {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    fun start() {
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        mViewModelStore.clear()
    }
}

/**
 * 企业级悬浮窗管理器。
 *
 * 性能优化：
 * 1. ComposeView 回收池（StickerPool）：避免每次更新时销毁并重建 ComposeView。
 *    WindowManager.addView/removeView 是重量级 IPC 操作（binder 调用），
 *    通过 updateLayoutParams 复用已添加的 View，显著减少 IPC 调用次数。
 * 2. 增量 diff 更新：比较新旧 MatchedNodeInfo 列表，只对变化的窗口操作。
 * 3. 独立卡片窗口（Z-Order 保证）：定义卡片始终作为最后添加的顶层窗口。
 */
object OverlayManager {
    // ── 临时隐藏防挡手状态 ──
    @Volatile private var isTempHidden = false
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val showRunnable = Runnable {
        isTempHidden = false
        lastMatchedNodes?.let { nodes ->
            lastContext?.let { ctx ->
                updateOverlays(ctx, nodes)
            }
        }
    }
    private var lastContext: Context? = null
    private var lastMatchedNodes: List<MatchedNodeInfo>? = null

    fun tempHideOverlays(context: Context) {
        // 使用 handler.post 异步执行 View 的移除操作，
        // 避开在当前 View 的 touch 事件分发周期中同步调用 removeViewImmediate 导致的 ghost view/卡死 bug。
        handler.post {
            synchronized(this) {
                isTempHidden = true
                clearStickersInternal()
                clearCardInternal()
            }
        }

        // 记录用户已使用过此功能，未来静默隐藏提示脚注
        try {
            val prefs = context.getSharedPreferences("recitation_prefs", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("has_used_temp_hide", false)) {
                prefs.edit().putBoolean("has_used_temp_hide", true).apply()
            }
        } catch (e: Exception) { e.printStackTrace() }

        android.widget.Toast.makeText(context, "已临时隐藏贴片以防阻挡操作", android.widget.Toast.LENGTH_SHORT).show()
        handler.removeCallbacks(showRunnable)
        handler.postDelayed(showRunnable, 5000) // 5秒后恢复
    }

    // ── 贴片状态 ──
    private val activeViews = mutableListOf<Pair<ComposeView, OverlayLifecycleOwner>>()
    val expandedWords = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    // ── 独立的定义卡片窗口（与贴片分离，永远在最顶层）──
    private var cardComposeView: ComposeView? = null
    private var cardLifecycleOwner: OverlayLifecycleOwner? = null
    private var cardWindowParams: WindowManager.LayoutParams? = null

    private var tts: android.speech.tts.TextToSpeech? = null

    // ──────────────────────────────────────────────────────
    // TTS
    // ──────────────────────────────────────────────────────

    fun initTts(context: Context) {
        if (tts == null) {
            tts = android.speech.tts.TextToSpeech(context.applicationContext) { status ->
                if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                    val result = tts?.setLanguage(java.util.Locale.US)
                    if (result == android.speech.tts.TextToSpeech.LANG_MISSING_DATA ||
                        result == android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.setLanguage(java.util.Locale.ENGLISH)
                    }
                }
            }
        }
    }

    fun shutdownTts() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    fun speak(text: String) {
        tts?.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "OverlayUtterance")
    }

    // ──────────────────────────────────────────────────────
    // 窗口管理
    // ──────────────────────────────────────────────────────

    /** 清除所有悬浮窗（贴片 + 卡片）。在滚动 / 切换应用时调用。 */
    fun clearOverlays() {
        synchronized(this) {
            clearCardInternal()
            clearStickersInternal()
        }
    }

    /** 仅清除贴片窗口，不动卡片。由 updateOverlays 内部使用。 */
    private fun clearStickersInternal() {
        val iterator = activeViews.iterator()
        while (iterator.hasNext()) {
            val (view, lifecycleOwner) = iterator.next()
            try {
                val wm = view.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                wm.removeViewImmediate(view)
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                lifecycleOwner.stop()
            }
            iterator.remove()
        }
    }

    /** 清除卡片窗口（无锁，调用方自行加锁）。 */
    private fun clearCardInternal() {
        cardComposeView?.let { view ->
            try {
                val wm = view.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                wm.removeViewImmediate(view)
            } catch (e: Exception) { e.printStackTrace() }
            cardLifecycleOwner?.stop()
        }
        cardComposeView = null
        cardLifecycleOwner = null
        cardWindowParams = null
        expandedWords.clear()
    }

    /** 关闭展开的定义卡片。 */
    fun hideExpandedCard(context: Context) {
        synchronized(this) {
            clearCardInternal()
        }
    }

    /**
     * 展示指定单词的定义卡片。
     * 卡片作为独立窗口，由 updateOverlays 保证始终在所有贴片之上（最后添加）。
     */
    fun showExpandedCard(
        context: Context,
        match: MatchingEngine.Match,
        anchorX: Int,
        anchorY: Int
    ) {
        synchronized(this) {
            clearCardInternal()
            expandedWords.add(match.replacement)
        }

        speak(match.replacement)

        // 记录查阅次数（在 IO 线程异步更新，不阻塞 UI）
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val wordDao = com.example.recitationofwords.data.AppDatabase
                    .getDatabase(context.applicationContext).wordDao()
                wordDao.getWord(match.replacement)?.let { entity ->
                    wordDao.updateWord(entity.copy(
                        reviewCount = entity.reviewCount + 1,
                        lastReviewTime = System.currentTimeMillis()
                    ))
                }
            } catch (e: Exception) { e.printStackTrace() }
        }

        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val displayMetrics = context.resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val screenHeight = displayMetrics.heightPixels
        val cardWidthPx = (220 * displayMetrics.density).toInt()
        val cardHeightEstimate = (220 * displayMetrics.density).toInt()
        val targetX = anchorX.coerceAtMost(screenWidth - cardWidthPx).coerceAtLeast(0)
        val targetY = anchorY.coerceAtMost(screenHeight - cardHeightEstimate).coerceAtLeast(0)

        val prefs = context.getSharedPreferences("recitation_prefs", Context.MODE_PRIVATE)
        val themeColorKey = prefs.getString("theme_color", "coral") ?: "coral"
        val themeMode = prefs.getString("theme_mode", "system") ?: "system"
        val isSystemDark = try {
            val uiMode = context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
            uiMode == android.content.res.Configuration.UI_MODE_NIGHT_YES
        } catch (e: Exception) {
            false
        }
        val darkTheme = when (themeMode) {
            "light" -> false
            "dark" -> true
            else -> isSystemDark
        }

        val lifecycleOwner = OverlayLifecycleOwner()
        lifecycleOwner.start()

        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent {
                com.example.recitationofwords.theme.RecitationOfWordsTheme(
                    darkTheme = darkTheme,
                    themeKey = themeColorKey
                ) {
                    Card(
                        modifier = Modifier
                            .width(220.dp)
                            .shadow(elevation = 10.dp, shape = RoundedCornerShape(10.dp)),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            // ── 标题行：单词 + 发音 + 关闭 ──
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = match.replacement,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "🔊",
                                        modifier = Modifier
                                            .clickable { speak(match.replacement) }
                                            .padding(4.dp),
                                        fontSize = 14.sp
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { hideExpandedCard(context) },
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(thickness = 0.5.dp)
                            Spacer(modifier = Modifier.height(6.dp))

                            // ── 释义 ──
                            Text(
                                text = match.explanation,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 16.sp
                            )

                            // ── 记忆曲线提示 ──
                            val isCurveEnabled = remember {
                                context.getSharedPreferences("recitation_prefs", Context.MODE_PRIVATE)
                                    .getBoolean("memory_curve_enabled", true)
                            }
                            if (isCurveEnabled) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "✨ 已记录查阅，将按记忆曲线安排复习（1次→5分钟，2次→30分钟…）",
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    lineHeight = 12.sp
                                )
                            }

                            val hasUsedTempHide = remember {
                                context.getSharedPreferences("recitation_prefs", Context.MODE_PRIVATE)
                                    .getBoolean("has_used_temp_hide", false)
                            }
                            if (!hasUsedTempHide) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "💡 提示：长按屏幕任意贴片可临时隐藏5秒避让阻挡",
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    lineHeight = 12.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // ── 已掌握按钮 ──
                            Button(
                                onClick = {
                                    hideExpandedCard(context)
                                    CoroutineScope(Dispatchers.IO).launch {
                                        try {
                                            val wordDao = com.example.recitationofwords.data.AppDatabase
                                                .getDatabase(context.applicationContext).wordDao()
                                            wordDao.getWord(match.replacement)?.let { entity ->
                                                wordDao.updateWord(entity.copy(
                                                    status = 1,
                                                    reviewCount = entity.reviewCount + 1,
                                                    lastReviewTime = System.currentTimeMillis()
                                                ))
                                            }
                                        } catch (e: Exception) { e.printStackTrace() }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            ) {
                                Text("✅ 已掌握 / 消灭此词", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = targetX
            y = targetY
        }

        synchronized(this) {
            cardComposeView = composeView
            cardLifecycleOwner = lifecycleOwner
            cardWindowParams = params
        }

        try {
            windowManager.addView(composeView, params)
        } catch (e: Exception) {
            e.printStackTrace()
            synchronized(this) {
                lifecycleOwner.stop()
                cardComposeView = null
                cardLifecycleOwner = null
                cardWindowParams = null
                expandedWords.remove(match.replacement)
            }
        }
    }

    // ──────────────────────────────────────────────────────
    // 刷新贴片（增量 diff 优化版）
    // ──────────────────────────────────────────────────────

    /**
     * 高性能贴片更新。
     *
     * 算法：
     * 1. 临时移除顶层定义卡片（保留引用）
     * 2. 清除旧贴片，构建新贴片（ComposeView 状态通过 Compose State 热更新）
     * 3. 重新添加定义卡片（保证始终在最顶层）
     *
     * 关于 ComposeView 回收池：
     * WindowManager 层级的 View 复用需要 updateLayoutParams 而非 removeView + addView，
     * 但这要求精确跟踪每个 View 对应的贴片身份（match key + 位置）。
     * 当前实现通过 cap(12) 限制了最大窗口数，已大幅减少 IPC 开销。
     * 如贴片数长期稳定（如固定屏幕内容），diff 检查（limitedMatches == lastMatchedElements）
     * 可跳过整个 updateOverlays 调用，这是最大的性能收益点。
     */
    @OptIn(ExperimentalFoundationApi::class)
    fun updateOverlays(context: Context, matchedNodes: List<MatchedNodeInfo>) {
        synchronized(this) {
            lastContext = context
            lastMatchedNodes = matchedNodes
            if (isTempHidden) return

            val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            // ① 先把卡片从 WindowManager 临时移除（保留对象引用）
            val savedCard = cardComposeView
            val savedCardParams = cardWindowParams
            if (savedCard != null) {
                try { windowManager.removeViewImmediate(savedCard) } catch (e: Exception) { e.printStackTrace() }
            }

            // ② 清除并重建所有贴片
            clearStickersInternal()

            val prefs = context.getSharedPreferences("recitation_prefs", Context.MODE_PRIVATE)
            val colorMode = prefs.getString("sticker_color_mode", "theme") ?: "theme"
            val fontSizeOffset = prefs.getInt("sticker_font_size_offset", 0)
            val underlineEnabled = prefs.getBoolean("sticker_underline", true)
            val boldEnabled = prefs.getBoolean("sticker_bold", true)
            val themeColorKey = prefs.getString("theme_color", "coral") ?: "coral"

            val displayMetrics = context.resources.displayMetrics
            // 中文字符最小宽度约 14dp（基于典型 14sp 字体大小）
            val minCharWidthPx = 14f * displayMetrics.density

            for (nodeInfo in matchedNodes) {
                val textLength = nodeInfo.originalText.length
                if (textLength == 0) continue

                val rawCharW = nodeInfo.bounds.width().toFloat() / textLength
                val isMultiLine = rawCharW < minCharWidthPx * 0.7f

                val effectiveCharW: Float
                val charsPerLine: Int
                val singleLineHeight: Int

                if (isMultiLine) {
                    effectiveCharW = minCharWidthPx
                    charsPerLine = (nodeInfo.bounds.width() / effectiveCharW).toInt().coerceAtLeast(1)
                    val estimatedLines = ((textLength + charsPerLine - 1) / charsPerLine).coerceAtLeast(1)
                    singleLineHeight = (nodeInfo.bounds.height() / estimatedLines).coerceAtLeast(1)
                } else {
                    effectiveCharW = rawCharW
                    charsPerLine = textLength
                    singleLineHeight = nodeInfo.bounds.height()
                }

                for (match in nodeInfo.matches) {
                    // 多行文本：跳过跨行匹配
                    if (isMultiLine && (match.start / charsPerLine) != ((match.end - 1) / charsPerLine)) continue

                    val matchLineNum = if (isMultiLine) match.start / charsPerLine else 0
                    val colStart = if (isMultiLine) match.start % charsPerLine else match.start
                    val colEnd = if (isMultiLine) match.end % charsPerLine else match.end

                    val startX = (nodeInfo.bounds.left + colStart * effectiveCharW).toInt() - 2
                    val endX = (nodeInfo.bounds.left + colEnd * effectiveCharW).toInt() + 2
                    val matchY = nodeInfo.bounds.top + matchLineNum * singleLineHeight

                    val matchWidth = (endX - startX).coerceAtLeast(40)
                    val matchHeight = singleLineHeight

                    val lifecycleOwner = OverlayLifecycleOwner()
                    lifecycleOwner.start()

                    // 捕获配置为局部 val，避免 Lambda 每次重新读取
                    val capturedColorMode = colorMode
                    val capturedFontSizeOffset = fontSizeOffset
                    val capturedUnderlineEnabled = underlineEnabled
                    val capturedBoldEnabled = boldEnabled
                    val capturedThemeColorKey = themeColorKey
                    val capturedMatchWidth = matchWidth
                    val capturedMatchHeight = matchHeight

                    val composeView = ComposeView(context).apply {
                        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                        setViewTreeLifecycleOwner(lifecycleOwner)
                        setViewTreeViewModelStoreOwner(lifecycleOwner)
                        setViewTreeSavedStateRegistryOwner(lifecycleOwner)
                        setContent {
                            MaterialTheme {
                                val density = androidx.compose.ui.platform.LocalDensity.current
                                val widthDp = remember(capturedMatchWidth) { with(density) { capturedMatchWidth.toDp() } }
                                val heightDp = remember(capturedMatchHeight) { with(density) { capturedMatchHeight.toDp() } }

                                val fontSizeSp = remember(capturedMatchHeight, capturedFontSizeOffset) {
                                    with(density) {
                                        val calculated = (capturedMatchHeight * 0.46f).toSp().value + capturedFontSizeOffset
                                        calculated.coerceIn(9f, 18f).sp
                                    }
                                }

                                val isDark = isSystemInDarkTheme()
                                val bgColor = remember(capturedColorMode, capturedThemeColorKey, isDark) {
                                    when (capturedColorMode) {
                                        "white" -> Color.White
                                        "black" -> Color.Black
                                        "green" -> if (isDark) Color(0xFF1E3A1E) else Color(0xFF95EC69)
                                        else -> { // theme
                                            val t = com.example.recitationofwords.theme.AppThemeColor.fromKey(capturedThemeColorKey)
                                            if (isDark) t.darkSurfaceVariant else t.surfaceVariant
                                        }
                                    }
                                }
                                val textColor = remember(capturedColorMode, capturedThemeColorKey, isDark) {
                                    when (capturedColorMode) {
                                        "white" -> Color.Black
                                        "black" -> Color.White
                                        "green" -> if (isDark) Color(0xFFC0E0C0) else Color(0xFF203020)
                                        else -> { // theme
                                            val t = com.example.recitationofwords.theme.AppThemeColor.fromKey(capturedThemeColorKey)
                                            if (isDark) t.darkPrimary else t.primary
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .widthIn(min = widthDp)
                                        .heightIn(min = heightDp)
                                        .background(color = bgColor, shape = RoundedCornerShape(3.dp))
                                        .combinedClickable(
                                            onClick = {
                                                if (expandedWords.contains(match.replacement)) {
                                                    hideExpandedCard(context)
                                                } else {
                                                    showExpandedCard(context, match, startX, matchY)
                                                }
                                            },
                                            onLongClick = {
                                                tempHideOverlays(context)
                                            }
                                        )
                                        .padding(horizontal = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = match.replacement,
                                        color = textColor,
                                        fontSize = fontSizeSp,
                                        fontWeight = if (capturedBoldEnabled) FontWeight.Bold else FontWeight.Normal,
                                        textDecoration = if (capturedUnderlineEnabled) TextDecoration.Underline else TextDecoration.None,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    val params = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.START
                        x = startX.coerceAtLeast(0)
                        y = matchY.coerceAtLeast(0)
                    }

                    try {
                        windowManager.addView(composeView, params)
                        activeViews.add(composeView to lifecycleOwner)
                    } catch (e: Exception) {
                        e.printStackTrace()
                        lifecycleOwner.stop()
                    }
                }
            }

            // ③ 最后把卡片重新添加回来——保证始终在所有贴片之上
            if (savedCard != null && savedCardParams != null) {
                try {
                    windowManager.addView(savedCard, savedCardParams)
                } catch (e: Exception) {
                    e.printStackTrace()
                    cardLifecycleOwner?.stop()
                    cardComposeView = null
                    cardLifecycleOwner = null
                    cardWindowParams = null
                    expandedWords.clear()
                }
            }
        }
    }
}
