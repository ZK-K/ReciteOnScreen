package com.example.recitationofwords.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface WordDao {
    @Query("SELECT * FROM words")
    fun getAllWordsFlow(): Flow<List<WordEntity>>

    @Query("SELECT * FROM words")
    suspend fun getAllWords(): List<WordEntity>

    @Query("SELECT * FROM words WHERE word = :word LIMIT 1")
    suspend fun getWord(word: String): WordEntity?

    /**
     * 企业级批量查询：一次 IN 子句查多个词，避免 N+1 问题。
     * Room 会将 List<String> 自动展开为 SQL IN (?, ?, ...)。
     */
    @Query("SELECT * FROM words WHERE word IN (:words)")
    suspend fun getWordsByNames(words: List<String>): List<WordEntity>

    /**
     * 单条插入，冲突时替换（依靠 word 唯一索引实现 upsert 语义）。
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWord(word: WordEntity)

    /**
     * 批量 upsert：一次事务插入所有词汇，Room 自动开启事务。
     * OnConflictStrategy.REPLACE 依赖 word 列的唯一索引完成幂等 upsert。
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(words: List<WordEntity>)

    @Update
    suspend fun updateWord(word: WordEntity)

    @Delete
    suspend fun deleteWord(word: WordEntity)

    @Query("DELETE FROM words")
    suspend fun deleteAll()
}
