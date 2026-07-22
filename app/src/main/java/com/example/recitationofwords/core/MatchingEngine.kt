package com.example.recitationofwords.core

import kotlin.math.absoluteValue

/**
 * 企业级 Trie（字典树）匹配引擎。
 *
 * 核心性能优化：
 * 1. TrieNode.isActive 预计算：loadMappings 时预判断每个词汇是否应高亮，
 *    避免 findMatches 热路径中重复执行时间计算和 HashSet 查找。
 * 2. 版本号防重载：只有 mappings 内容真正变化时才重建 Trie，
 *    避免 reviewCount 变动触发无意义的全量重建。
 * 3. findMatches 快速跳过已掌握词汇（isActive=false 的终止节点）。
 */
class MatchingEngine {
    @Volatile private var root = TrieNode()
    // 当前 Trie 对应的版本号（由外部传入，用于防重载检测）
    @Volatile private var currentVersion: Long = -1L

    // 动态提供已展开单词集合的 Lambda，用于解耦 UI 管理器与匹配核心
    var expandedWordsProvider: (() -> Set<String>)? = null

    class TrieNode {
        val children = HashMap<Char, TrieNode>(4) // 初始容量 4，减少小节点内存浪费
        var replacement: String? = null
        var explanation: String? = null
        var status: Int = 0
        var reviewCount: Int = 0
        var lastReviewTime: Long = 0L
        /**
         * 预计算的"是否应高亮"标志。
         * 在 loadMappings 时根据 SRS 规则计算一次，findMatches 中直接使用，
         * 完全消除热路径中的时间运算和 HashSet 查找。
         *
         * 注意：expandedWords 中的词汇状态是动态的（用户点击展开），
         * 这种状态不在 Trie 中预计算，由 findMatches 实时判断。
         */
        var isActiveOnLoad: Boolean = true
    }

    data class Mapping(
        val key: String,
        val replacement: String,
        val explanation: String,
        val status: Int = 0,
        val reviewCount: Int = 0,
        val lastReviewTime: Long = 0L
    )

    data class Match(
        val key: String,
        val replacement: String,
        val explanation: String,
        val start: Int,
        val end: Int
    )

    /**
     * 重载 Trie。
     *
     * @param mappings 词汇映射列表
     * @param ebbinghausEnabled 是否开启艾宾浩斯记忆曲线过滤（预计算 isActiveOnLoad 时使用）
     * @param version 调用方传入的版本号（建议使用词汇列表的 hashCode 或时间戳）。
     *               若与当前版本相同，则跳过重建（幂等防重载）。传 -1L 表示强制重建。
     * @return true 表示实际重建了 Trie，false 表示因版本未变化而跳过
     */
    fun loadMappings(
        mappings: List<Mapping>,
        ebbinghausEnabled: Boolean = true,
        version: Long = -1L
    ): Boolean {
        // 结合 ebbinghausEnabled 生成全版本号，确保切换记忆曲线设置时强行重建 Trie
        val combinedVersion = if (version == -1L) -1L else version * 31 + (if (ebbinghausEnabled) 1 else 0)
        if (combinedVersion != -1L && combinedVersion == currentVersion) return false

        val newRoot = TrieNode()
        val now = System.currentTimeMillis()

        for (m in mappings) {
            val shouldBeActive = computeShouldHighlight(
                status = m.status,
                reviewCount = m.reviewCount,
                lastReviewTime = m.lastReviewTime,
                word = m.replacement,
                ebbinghausEnabled = ebbinghausEnabled,
                now = now
            )
            insert(
                node = newRoot,
                key = m.key.lowercase(),
                replacement = m.replacement,
                explanation = m.explanation,
                status = m.status,
                reviewCount = m.reviewCount,
                lastReviewTime = m.lastReviewTime,
                isActiveOnLoad = shouldBeActive
            )
        }

        // 无锁原子替换根节点，保证在后台更新 Trie 时前台并发的 findMatches 绝对线程安全
        root = newRoot
        currentVersion = combinedVersion
        return true
    }

    private fun insert(
        node: TrieNode,
        key: String,
        replacement: String,
        explanation: String,
        status: Int,
        reviewCount: Int,
        lastReviewTime: Long,
        isActiveOnLoad: Boolean
    ) {
        var current = node
        for (char in key) {
            current = current.children.getOrPut(char) { TrieNode() }
        }
        current.replacement = replacement
        current.explanation = explanation
        current.status = status
        current.reviewCount = reviewCount
        current.lastReviewTime = lastReviewTime
        current.isActiveOnLoad = isActiveOnLoad
    }

    /**
     * 计算词汇是否应该高亮（SRS 艾宾浩斯曲线判断）。
     * 从 TrieNode 热路径中提取出来，在 loadMappings 时批量预计算。
     */
    private fun computeShouldHighlight(
        status: Int,
        reviewCount: Int,
        lastReviewTime: Long,
        word: String,
        ebbinghausEnabled: Boolean,
        now: Long
    ): Boolean {
        if (status == 1) return false // 已掌握，直接跳过

        if (!ebbinghausEnabled) return true // 关闭记忆曲线，始终显示
        if (lastReviewTime == 0L || reviewCount == 0) return true // 新词，始终显示

        // 艾宾浩斯间隔（毫秒）: 5m, 30m, 12h, 1d, 2d, 4d, 7d, 15d
        val intervalMs = when (reviewCount) {
            1 -> 5 * 60 * 1000L
            2 -> 30 * 60 * 1000L
            3 -> 12 * 3600 * 1000L
            4 -> 24 * 3600 * 1000L
            5 -> 2 * 24 * 3600 * 1000L
            6 -> 4 * 24 * 3600 * 1000L
            7 -> 7 * 24 * 3600 * 1000L
            else -> 15 * 24 * 3600 * 1000L
        }

        val elapsed = now - lastReviewTime
        val ratio = elapsed.toDouble() / intervalMs.toDouble()
        // 稳定哈希阈值：防止滑动刷新时词汇闪烁
        val threshold = (word.hashCode().absoluteValue % 100) / 100.0
        return ratio >= threshold
    }

    /**
     * 保留向后兼容的 shouldHighlight（用于 expandedWords 动态状态查询）。
     */
    fun shouldHighlight(status: Int, reviewCount: Int, lastReviewTime: Long, word: String): Boolean {
        if (expandedWordsProvider?.invoke()?.contains(word) == true) {
            return true
        }
        return computeShouldHighlight(
            status = status,
            reviewCount = reviewCount,
            lastReviewTime = lastReviewTime,
            word = word,
            ebbinghausEnabled = true,
            now = System.currentTimeMillis()
        )
    }

    /**
     * 高性能 Trie 匹配。
     *
     * 性能特性：
     * - 优先使用预计算的 isActiveOnLoad 跳过已掌握词汇（无需运行时时间计算）
     * - 仅对"可能活跃"的词汇做 expandedWords 实时查询（热路径最小化）
     * - 最长匹配优先（Longest Match First）策略
     */
    fun findMatches(text: String, ignoreMemoryCurve: Boolean = false): List<Match> {
        val matches = ArrayList<Match>()
        val len = text.length
        var i = 0

        while (i < len) {
            var current = root
            var longestMatch: Match? = null
            var j = i

            while (j < len) {
                val char = text[j].lowercaseChar()
                val nextNode = current.children[char] ?: break
                current = nextNode

                if (current.replacement != null && current.explanation != null) {
                    val wordName = current.replacement!!
                    // 快速路径：使用预计算的 isActiveOnLoad
                    // 动态路径：仅当词汇在 expandedWords 中时才强制显示
                    val isActive = when {
                        ignoreMemoryCurve -> true
                        current.isActiveOnLoad -> true
                        // expandedWords 检查放在最后（需要锁/volatile 访问）
                        expandedWordsProvider?.invoke()?.contains(wordName) == true -> true
                        else -> false
                    }

                    if (isActive) {
                        longestMatch = Match(
                            key = text.substring(i, j + 1),
                            replacement = wordName,
                            explanation = current.explanation!!,
                            start = i,
                            end = j + 1
                        )
                    }
                }
                j++
            }

            if (longestMatch != null) {
                matches.add(longestMatch)
                i = longestMatch.end
            } else {
                i++
            }
        }
        return matches
    }

    fun replaceText(text: String): String {
        val matches = findMatches(text)
        if (matches.isEmpty()) return text

        val sb = StringBuilder(text.length + 32)
        var lastIdx = 0
        for (match in matches) {
            sb.append(text, lastIdx, match.start)
            sb.append(match.replacement)
            lastIdx = match.end
        }
        if (lastIdx < text.length) {
            sb.append(text, lastIdx, text.length)
        }
        return sb.toString()
    }
}
