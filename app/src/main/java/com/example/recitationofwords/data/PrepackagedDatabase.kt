package com.example.recitationofwords.data

import android.content.Context
import androidx.room.*

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String
)

@Entity(
    tableName = "book_words",
    indices = [
        Index(value = ["book_id"], name = "idx_book_words_book_id"),
        Index(value = ["word"], name = "idx_book_words_word")  // 加速 importBook 时的 word 查找
    ]
)
data class BookWordEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "book_id") val bookId: String,
    val word: String,
    val meaning: String // JSON list of WordMeaning
)

@Dao
interface BookDao {
    @Query("SELECT * FROM books")
    suspend fun getAllBooks(): List<BookEntity>

    @Query("SELECT * FROM books WHERE category = :category")
    suspend fun getBooksByCategory(category: String): List<BookEntity>

    @Query("SELECT DISTINCT category FROM books")
    suspend fun getAllCategories(): List<String>

    @Query("SELECT * FROM book_words WHERE book_id = :bookId")
    suspend fun getWordsForBook(bookId: String): List<BookWordEntity>
    
    @Query("SELECT COUNT(*) FROM book_words WHERE book_id = :bookId")
    suspend fun getWordCountForBook(bookId: String): Int

    /**
     * 搜索限制 100 条，LIKE 查询已有 word 索引加速前缀匹配。
     */
    @Query("SELECT * FROM book_words WHERE word LIKE :query OR meaning LIKE :query LIMIT 100")
    suspend fun searchWords(query: String): List<BookWordEntity>

    @Query("SELECT * FROM books WHERE name LIKE :query")
    suspend fun searchBooks(query: String): List<BookEntity>
}

@Database(entities = [BookEntity::class, BookWordEntity::class], version = 1, exportSchema = false)
abstract class PrepackagedDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao

    companion object {
        @Volatile
        private var INSTANCE: PrepackagedDatabase? = null

        fun getDatabase(context: Context): PrepackagedDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    PrepackagedDatabase::class.java,
                    "prepackaged_books.db"
                )
                .createFromAsset("databases/prepackaged_books.db")
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
