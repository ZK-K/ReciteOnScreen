package com.example.recitationofwords.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
data class WordMeaning(
    val partOfSpeech: String, // e.g. "n.", "v.", "adj."
    val definition: String
)

@Serializable
@Entity(
    tableName = "words",
    indices = [Index(value = ["word"], unique = true)]
)
data class WordEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val word: String,
    val meanings: List<WordMeaning>,
    val status: Int = 0, // 0 = learning, 1 = mastered
    val reviewCount: Int = 0,
    val lastReviewTime: Long = 0L
)
