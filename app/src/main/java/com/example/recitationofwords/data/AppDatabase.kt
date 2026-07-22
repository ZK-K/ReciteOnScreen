package com.example.recitationofwords.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class WordMeaningTypeConverter {
    private val converterJson = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromMeaningsList(value: List<WordMeaning>): String {
        return converterJson.encodeToString(value)
    }

    @TypeConverter
    fun toMeaningsList(value: String): List<WordMeaning> {
        return try {
            converterJson.decodeFromString(value)
        } catch (e: Exception) {
            emptyList()
        }
    }
}

@Database(entities = [WordEntity::class], version = 3, exportSchema = false)
@TypeConverters(WordMeaningTypeConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun wordDao(): WordDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Create new table with 'meanings' TEXT column instead of 'translation'
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS words_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        word TEXT NOT NULL,
                        meanings TEXT NOT NULL,
                        status INTEGER NOT NULL,
                        reviewCount INTEGER NOT NULL,
                        lastReviewTime INTEGER NOT NULL
                    )
                """)
                
                // Copy data, mapping old 'translation' into a JSON array of WordMeaning [{"partOfSpeech":"","definition":"..."}]
                db.execSQL("""
                    INSERT INTO words_new (id, word, meanings, status, reviewCount, lastReviewTime)
                    SELECT id, word, '[{"partOfSpeech":"","definition":"' || REPLACE(translation, '"', '\"') || '"}]', status, reviewCount, lastReviewTime 
                    FROM words
                """)
                
                // Drop old table
                db.execSQL("DROP TABLE words")
                
                // Rename new table
                db.execSQL("ALTER TABLE words_new RENAME TO words")
            }
        }

        /**
         * Migration v2 → v3：
         * 为 words.word 列添加唯一索引，支持高性能批量 upsert 语义，
         * 并加速 getWordsByNames IN 查询（从全表扫描 O(n) → 索引查找 O(log n)）。
         *
         * 注意：如果现有数据存在重复的 word 条目，需先做去重处理。
         * 历史代码使用 insertWord(REPLACE) 策略，理论上不会产生重复。
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 删除可能存在的重复词汇（保留 id 最大的那条，即最新插入的）
                db.execSQL("""
                    DELETE FROM words 
                    WHERE id NOT IN (
                        SELECT MAX(id) FROM words GROUP BY word
                    )
                """)
                // 建立唯一索引，大幅提速查询和批量 upsert
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_words_word ON words(word)")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "recitation_database"
                )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
