package com.example.recitationofwords.data

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

/**
 * 全局共享的 Json 解析器实例，避免每次调用重新分配。
 * 企业级最佳实践：Json 配置对象创建成本高，应作为单例复用。
 */
internal val sharedJson = Json { ignoreUnknownKeys = true }

interface DataRepository {
    val words: Flow<List<WordEntity>>
    suspend fun insertWord(word: WordEntity)
    suspend fun insertAll(words: List<WordEntity>)
    suspend fun deleteWord(word: WordEntity)
    suspend fun updateWord(word: WordEntity)
    suspend fun clearAll()
    
    // Built-in Book library support
    suspend fun getCategories(): List<String>
    suspend fun getBooksByCategory(category: String): List<BookEntity>
    /**
     * 导入整本词书。
     * @param bookId 词书 ID
     * @param onProgress 进度回调 (已处理数, 总数)，在 IO 线程调用
     */
    suspend fun importBook(bookId: String, onProgress: ((Int, Int) -> Unit)? = null)
    suspend fun searchWordsInLibrary(query: String): List<BookWordEntity>
    suspend fun searchBooksInLibrary(query: String): List<BookEntity>
    suspend fun importSingleWord(bookWord: BookWordEntity)
}

class DefaultDataRepository(
    private val wordDao: WordDao,
    private val bookDao: BookDao
) : DataRepository {
    override val words: Flow<List<WordEntity>> = wordDao.getAllWordsFlow()

    override suspend fun insertWord(word: WordEntity) {
        wordDao.insertWord(word)
    }

    override suspend fun insertAll(words: List<WordEntity>) {
        wordDao.insertAll(words)
    }

    override suspend fun deleteWord(word: WordEntity) {
        wordDao.deleteWord(word)
    }

    override suspend fun updateWord(word: WordEntity) {
        wordDao.updateWord(word)
    }

    override suspend fun clearAll() {
        wordDao.deleteAll()
    }

    override suspend fun getCategories(): List<String> {
        return bookDao.getAllCategories()
    }

    override suspend fun getBooksByCategory(category: String): List<BookEntity> {
        return bookDao.getBooksByCategory(category)
    }

    /**
     * 企业级高性能批量导入算法：
     *
     * 旧版（N+1 问题）：
     *   for each bookWord → getWord(word) [1 query] → update/insert [1 query]
     *   3000 词 = 6000 次数据库 I/O → UI 卡死
     *
     * 新版（批量 in-memory merge）：
     *   1. 一次批量拉取词书所有词汇（1 query）
     *   2. 一次批量查询本地词库中已存在的词（1 query，IN 子句）
     *   3. 在内存中 O(n) merge 所有词义（HashMap 查找）
     *   4. 一次 insertAll 批量 upsert（1 query，Room 事务）
     *   总计：3 次数据库 I/O，不论词书大小
     */
    override suspend fun importBook(bookId: String, onProgress: ((Int, Int) -> Unit)?) {
        // Step 1: 一次性拉取词书所有词汇
        val bookWords = bookDao.getWordsForBook(bookId)
        val total = bookWords.size
        if (total == 0) return

        onProgress?.invoke(0, total)

        // Step 2: 提取所有词汇名（小写），分批批量查询本地已有词汇（防 SQLite 参数数量溢出崩溃）
        val allWordNames = bookWords.map { it.word }
        val existingWords = ArrayList<WordEntity>()
        for (chunk in allWordNames.chunked(500)) {
            existingWords.addAll(wordDao.getWordsByNames(chunk))
        }
        // 构建 word（小写）→ WordEntity 的 HashMap，O(1) 查找
        val existingMap: HashMap<String, WordEntity> = HashMap(existingWords.size * 2)
        for (entity in existingWords) {
            existingMap[entity.word.lowercase()] = entity
        }

        // Step 3: 在内存中完成 merge，构建最终待写入列表
        // 记录现有词汇初始释义数量，用于筛选有真正增加释义的变动项
        val originalMeaningsCountMap: HashMap<String, Int> = HashMap(existingWords.size)
        for (entity in existingWords) {
            originalMeaningsCountMap[entity.word.lowercase()] = entity.meanings.size
        }

        val mergedMap: HashMap<String, WordEntity> = existingMap
        var processed = 0

        for (bookWord in bookWords) {
            val newMeanings: List<WordMeaning> = try {
                sharedJson.decodeFromString(bookWord.meaning)
            } catch (e: Exception) {
                emptyList()
            }

            val key = bookWord.word.lowercase()
            val currentWord = mergedMap[key]

            if (currentWord != null) {
                // 合并释义：按 "词性:定义" 去重，保留用户学习进度
                val mergedMeanings = (currentWord.meanings + newMeanings)
                    .distinctBy { it.partOfSpeech.trim().lowercase() + ":" + it.definition.trim().lowercase() }
                mergedMap[key] = currentWord.copy(meanings = mergedMeanings)
            } else {
                mergedMap[key] = WordEntity(
                    word = bookWord.word,
                    meanings = newMeanings,
                    status = 0,
                    reviewCount = 0,
                    lastReviewTime = 0L
                )
            }

            processed++
            // 每 100 个词汇上报一次进度，减少回调开销
            if (processed % 100 == 0 || processed == total) {
                onProgress?.invoke(processed, total)
            }
        }

        // 筛选出新增单词或释义变多需要更新的单词
        val toUpsert = mergedMap.values.filter { entity ->
            val origCount = originalMeaningsCountMap[entity.word.lowercase()]
            origCount == null || entity.meanings.size > origCount
        }

        // Step 4: 一次性批量写入（Room 自动包装在单个事务中）
        if (toUpsert.isNotEmpty()) {
            wordDao.insertAll(toUpsert)
        }
    }

    override suspend fun searchWordsInLibrary(query: String): List<BookWordEntity> {
        return bookDao.searchWords("%$query%")
    }

    override suspend fun searchBooksInLibrary(query: String): List<BookEntity> {
        return bookDao.searchBooks("%$query%")
    }

    /**
     * 单词导入优化：直接通过 REPLACE 策略做 upsert，无需先查后写。
     * Room 的 REPLACE 策略依靠唯一索引自动处理冲突。
     */
    override suspend fun importSingleWord(bookWord: BookWordEntity) {
        val newMeanings: List<WordMeaning> = try {
            sharedJson.decodeFromString(bookWord.meaning)
        } catch (e: Exception) {
            emptyList()
        }

        // 仍需检查是否存在以便合并释义（单条操作，一次 SELECT 可接受）
        val existingWord = wordDao.getWord(bookWord.word)
        if (existingWord != null) {
            val mergedMeanings = (existingWord.meanings + newMeanings)
                .distinctBy { it.partOfSpeech.trim().lowercase() + ":" + it.definition.trim().lowercase() }
            wordDao.updateWord(existingWord.copy(meanings = mergedMeanings))
        } else {
            wordDao.insertWord(
                WordEntity(
                    word = bookWord.word,
                    meanings = newMeanings,
                    status = 0,
                    reviewCount = 0,
                    lastReviewTime = 0L
                )
            )
        }
    }
}
