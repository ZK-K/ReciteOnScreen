package com.example.recitationofwords.xposed

import android.content.Context
import android.database.ContentObserver
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.text.SpannableStringBuilder
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.widget.TextView
import com.example.recitationofwords.core.MatchingEngine
import com.example.recitationofwords.core.MatchingEngine.Mapping
import com.example.recitationofwords.data.WordMeaning
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam
import kotlinx.serialization.json.Json

class XposedInit : IXposedHookLoadPackage {

    private val bgThread = HandlerThread("recitation-xposed-bg").apply { start() }
    private val bgHandler = Handler(bgThread.looper)

    @Volatile private var isOverlayEnabled = false
    @Volatile private var isMemoryCurveEnabled = true
    @Volatile private var blockedPackages: Set<String> = emptySet()
    @Volatile private var stickerColorMode = "theme"
    @Volatile private var stickerUnderline = true
    @Volatile private var stickerBold = true
    @Volatile private var themeColor = "coral"

    private val matchingEngine = MatchingEngine()
    private var isInitialized = false
    private val isCurrentlyProcessing = ThreadLocal.withInitial { false }

    override fun handleLoadPackage(lpparam: LoadPackageParam) {
        // 如果是自身进程，Hook 激活状态检测方法，并直接返回
        if (lpparam.packageName == "com.example.recitationofwords") {
            try {
                XposedHelpers.findAndHookMethod(
                    "com.example.recitationofwords.xposed.XposedCheck",
                    lpparam.classLoader,
                    "isModuleActive",
                    object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            param.result = true
                        }
                    }
                )
            } catch (e: Exception) {
                // Ignore
            }
            return
        }

        // Hook TextView.setText(CharSequence, BufferType)
        try {
            XposedHelpers.findAndHookMethod(
                TextView::class.java,
                "setText",
                CharSequence::class.java,
                TextView.BufferType::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val textView = param.thisObject as TextView
                        val text = param.args[0] as? CharSequence ?: return

                        val ctx = textView.context ?: return
                        ensureInitialized(ctx)

                        // 状态门限判断
                        if (!isOverlayEnabled) return
                        if (blockedPackages.contains(ctx.packageName)) return

                        // 防递归调用重入
                        if (isCurrentlyProcessing.get() == true) return

                        val originalText = text.toString()
                        if (originalText.isBlank()) return

                        // 字典树查找替换
                        val matches = matchingEngine.findMatches(originalText, ignoreMemoryCurve = !isMemoryCurveEnabled)
                        if (matches.isEmpty()) return

                        isCurrentlyProcessing.set(true)
                        try {
                            val ssb = SpannableStringBuilder(originalText)
                            var offset = 0
                            for (match in matches) {
                                val replacement = match.replacement
                                val start = match.start
                                val end = match.end

                                // 原地字符替换
                                ssb.replace(start + offset, end + offset, replacement)

                                val spanStart = start + offset
                                val spanEnd = start + offset + replacement.length

                                 // 动态确定前背景色（支持自适应宿主App深浅色模式，且为100%不透明底色防止重叠）
                                 val textCol = textView.currentTextColor
                                 val isTextViewDark = try {
                                     val r = (textCol shr 16) and 0xFF
                                     val g = (textCol shr 8) and 0xFF
                                     val b = textCol and 0xFF
                                     val luma = 0.299f * r + 0.587f * g + 0.114f * b
                                     luma > 130f // 亮字说明是暗色背景
                                 } catch (e: Exception) {
                                     false
                                 }

                                 val resolvedColors = if (isTextViewDark) {
                                     when (stickerColorMode) {
                                         "green" -> Pair(0xFF1E3A1E.toInt(), 0xFFC0E0C0.toInt())
                                         "white" -> Pair(0xFF333333.toInt(), 0xFFFFFFFF.toInt())
                                         "black" -> Pair(0xFF000000.toInt(), 0xFFFFFFFF.toInt())
                                         else -> { // 跟随主题
                                             when (themeColor) {
                                                 "blue" -> Pair(0xFF253346.toInt(), 0xFF90CAF9.toInt())
                                                 "green" -> Pair(0xFF162E2B.toInt(), 0xFF80CBC4.toInt())
                                                 "pink" -> Pair(0xFF452431.toInt(), 0xFFF48FB1.toInt())
                                                 "purple" -> Pair(0xFF392445.toInt(), 0xFFCE93D8.toInt())
                                                 else -> Pair(0xFF3A2B27.toInt(), 0xFFF2A68D.toInt()) // 默认珊瑚橙
                                             }
                                         }
                                     }
                                 } else {
                                     when (stickerColorMode) {
                                         "green" -> Pair(0xFFE8F5E9.toInt(), 0xFF2E7D32.toInt())
                                         "white" -> Pair(0xFFFFFFFF.toInt(), 0xFF1A1A1A.toInt())
                                         "black" -> Pair(0xFF1A1A1A.toInt(), 0xFFFFFFFF.toInt())
                                         else -> { // 跟随主题
                                             when (themeColor) {
                                                 "blue" -> Pair(0xFFE3EFFC.toInt(), 0xFF1976D2.toInt())
                                                 "green" -> Pair(0xFFE0F2F1.toInt(), 0xFF00796B.toInt())
                                                 "pink" -> Pair(0xFFFCE4EC.toInt(), 0xFFD81B60.toInt())
                                                 "purple" -> Pair(0xFFF3E5F5.toInt(), 0xFF8E24AA.toInt())
                                                 else -> Pair(0xFFFCECE7.toInt(), 0xFFD85F3B.toInt()) // 默认珊瑚橙
                                             }
                                         }
                                     }
                                 }

                                 // 样式渲染：下划线 + 粗体 + 高亮底色，完美呼应沙盒效果
                                 if (stickerUnderline) {
                                     ssb.setSpan(UnderlineSpan(), spanStart, spanEnd, SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE)
                                 }
                                 if (stickerBold) {
                                     ssb.setSpan(StyleSpan(Typeface.BOLD), spanStart, spanEnd, SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE)
                                 }
                                 ssb.setSpan(BackgroundColorSpan(resolvedColors.first), spanStart, spanEnd, SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE)
                                 ssb.setSpan(ForegroundColorSpan(resolvedColors.second), spanStart, spanEnd, SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE)

                                offset += replacement.length - (end - start)
                            }
                            // 改写参数，交由系统控件进行排版和显示
                            param.args[0] = ssb
                        } finally {
                            isCurrentlyProcessing.set(false)
                        }
                    }
                }
            )
        } catch (e: Exception) {
            XposedBridge.log("[RecitationXposed] Hook TextView.setText failed: ${e.message}")
        }
    }

    private fun ensureInitialized(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return

            val appCtx = context.applicationContext ?: context
            loadSettings(appCtx)
            loadWords(appCtx)

            // 监听数据源改变，自动静默更新目标进程字典树，零阻塞主线程
            try {
                appCtx.contentResolver.registerContentObserver(
                    Uri.parse("content://com.example.recitationofwords.provider/settings"),
                    true,
                    object : ContentObserver(bgHandler) {
                        override fun onChange(selfChange: Boolean) {
                            loadSettings(appCtx)
                        }
                    }
                )

                appCtx.contentResolver.registerContentObserver(
                    Uri.parse("content://com.example.recitationofwords.provider/words"),
                    true,
                    object : ContentObserver(bgHandler) {
                        override fun onChange(selfChange: Boolean) {
                            loadWords(appCtx)
                        }
                    }
                )
            } catch (e: Exception) {
                XposedBridge.log("[RecitationXposed] Failed to register observers: ${e.message}")
            }

            isInitialized = true
        }
    }

    private fun loadSettings(context: Context) {
        try {
            val oldMemoryCurveEnabled = isMemoryCurveEnabled
            val cursor = context.contentResolver.query(
                Uri.parse("content://com.example.recitationofwords.provider/settings"),
                null, null, null, null
            )
            cursor?.use { c ->
                if (c.moveToFirst()) {
                    isOverlayEnabled = c.getInt(c.getColumnIndexOrThrow("overlay_enabled")) == 1
                    isMemoryCurveEnabled = c.getInt(c.getColumnIndexOrThrow("memory_curve_enabled")) == 1
                    val blockedString = c.getString(c.getColumnIndexOrThrow("blocked_packages")) ?: ""
                    blockedPackages = if (blockedString.isEmpty()) emptySet() else blockedString.split(",").toSet()
                    stickerColorMode = c.getString(c.getColumnIndexOrThrow("sticker_color_mode")) ?: "theme"
                    stickerUnderline = c.getInt(c.getColumnIndexOrThrow("sticker_underline")) == 1
                    stickerBold = c.getInt(c.getColumnIndexOrThrow("sticker_bold")) == 1
                    themeColor = c.getString(c.getColumnIndexOrThrow("theme_color")) ?: "coral"
                }
            }
            if (oldMemoryCurveEnabled != isMemoryCurveEnabled) {
                loadWords(context)
            }
        } catch (e: Exception) {
            XposedBridge.log("[RecitationXposed] Error loading settings: ${e.message}")
        }
    }

    private fun loadWords(context: Context) {
        try {
            val cursor = context.contentResolver.query(
                Uri.parse("content://com.example.recitationofwords.provider/words"),
                null, null, null, null
            )
            val mappingList = mutableListOf<Mapping>()
            cursor?.use { c ->
                val idxWord = c.getColumnIndexOrThrow("word")
                val idxMeanings = c.getColumnIndexOrThrow("meanings")
                val idxStatus = c.getColumnIndexOrThrow("status")
                val idxReviewCount = c.getColumnIndexOrThrow("reviewCount")
                val idxLastReviewTime = c.getColumnIndexOrThrow("lastReviewTime")

                while (c.moveToNext()) {
                    val wordName = c.getString(idxWord)
                    val meaningsJson = c.getString(idxMeanings)
                    val status = c.getInt(idxStatus)
                    val reviewCount = c.getInt(idxReviewCount)
                    val lastReviewTime = c.getLong(idxLastReviewTime)

                    val meaningsList = try {
                        Json.decodeFromString<List<WordMeaning>>(meaningsJson)
                    } catch (e: Exception) {
                        emptyList()
                    }

                    val fullExplanation = meaningsList.joinToString(" / ") { m ->
                        if (m.partOfSpeech.isNotBlank()) "[${m.partOfSpeech}] ${m.definition}" else m.definition
                    }

                    for (meaning in meaningsList) {
                        val subDefs = meaning.definition
                            .split(Regex("[;；、,，]"))
                            .map { it.trim() }
                            .filter { it.length >= 2 }
                        val keys = if (subDefs.size > 1) subDefs else listOf(meaning.definition.trim())

                        for (key in keys) {
                            if (key.isNotEmpty()) {
                                mappingList.add(
                                    Mapping(
                                        key = key,
                                        replacement = wordName,
                                        explanation = "$wordName -> $fullExplanation",
                                        status = status,
                                        reviewCount = reviewCount,
                                        lastReviewTime = lastReviewTime
                                    )
                                )
                            }
                        }
                    }
                }
            }

            val version = mappingList.hashCode().toLong()
            matchingEngine.loadMappings(
                mappings = mappingList,
                ebbinghausEnabled = isMemoryCurveEnabled,
                version = version
            )
        } catch (e: Exception) {
            XposedBridge.log("[RecitationXposed] Error loading words: ${e.message}")
        }
    }
}
