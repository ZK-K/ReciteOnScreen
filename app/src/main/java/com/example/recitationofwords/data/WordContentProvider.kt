package com.example.recitationofwords.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class WordContentProvider : ContentProvider() {

    companion object {
        private const val AUTHORITY = "com.example.recitationofwords.provider"
        private const val CODE_SETTINGS = 1
        private const val CODE_WORDS = 2

        private val uriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(AUTHORITY, "settings", CODE_SETTINGS)
            addURI(AUTHORITY, "words", CODE_WORDS)
        }

        val SETTINGS_URI: Uri = Uri.parse("content://$AUTHORITY/settings")
        val WORDS_URI: Uri = Uri.parse("content://$AUTHORITY/words")
    }

    private lateinit var database: AppDatabase
    private lateinit var wordDao: WordDao

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        database = AppDatabase.getDatabase(ctx)
        wordDao = database.wordDao()
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val ctx = context ?: return null
        return when (uriMatcher.match(uri)) {
            CODE_SETTINGS -> {
                val prefs = ctx.getSharedPreferences("recitation_prefs", android.content.Context.MODE_PRIVATE)
                val overlayEnabled = prefs.getBoolean("overlay_enabled", false)
                val memoryCurveEnabled = prefs.getBoolean("memory_curve_enabled", true)
                val blockedSet = prefs.getStringSet("blocked_packages", emptySet()) ?: emptySet()
                val blockedString = blockedSet.joinToString(",")
                val stickerColorMode = prefs.getString("sticker_color_mode", "theme") ?: "theme"
                val stickerUnderline = prefs.getBoolean("sticker_underline", true)
                val stickerBold = prefs.getBoolean("sticker_bold", true)
                val themeColor = prefs.getString("theme_color", "coral") ?: "coral"

                val cursor = MatrixCursor(arrayOf<String>(
                    "overlay_enabled", "memory_curve_enabled", "blocked_packages",
                    "sticker_color_mode", "sticker_underline", "sticker_bold", "theme_color"
                ))
                cursor.addRow(arrayOf<Any>(
                    if (overlayEnabled) 1 else 0,
                    if (memoryCurveEnabled) 1 else 0,
                    blockedString,
                    stickerColorMode,
                    if (stickerUnderline) 1 else 0,
                    if (stickerBold) 1 else 0,
                    themeColor
                ))
                cursor
            }
            CODE_WORDS -> {
                val words = runBlocking { wordDao.getAllWords() }
                val cursor = MatrixCursor(arrayOf<String>("id", "word", "meanings", "status", "reviewCount", "lastReviewTime"))
                for (w in words) {
                    val meaningsJson = sharedJson.encodeToString(w.meanings)
                    cursor.addRow(arrayOf<Any>(
                        w.id,
                        w.word,
                        meaningsJson,
                        w.status,
                        w.reviewCount,
                        w.lastReviewTime
                    ))
                }
                cursor
            }
            else -> null
        }
    }

    override fun getType(uri: Uri): String? {
        return when (uriMatcher.match(uri)) {
            CODE_SETTINGS -> "vnd.android.cursor.dir/vnd.recitationofwords.settings"
            CODE_WORDS -> "vnd.android.cursor.dir/vnd.recitationofwords.words"
            else -> null
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null // 只读，拒绝写入
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0 // 只读，拒绝写入
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0 // 只读，拒绝写入
}
