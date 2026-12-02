package com.pocket.local.db

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.PrimaryKey

@Entity(tableName = "articles")
data class ArticleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val originalTitle: String,
    val customTitle: String? = null,
    val cleanHtml: String,
    val plainText: String,
    val excerpt: String? = null,
    val folderPath: String = "Uncategorized",
    val tags: String = "",
    val scrollPercentage: Float = 0f,
    val isArchived: Boolean = false,
    val isFavorite: Boolean = false,
    val savedAt: Long = System.currentTimeMillis()
) {
    val displayTitle: String
        get() = customTitle?.takeIf { it.isNotBlank() } ?: originalTitle
}

@Fts4(contentEntity = ArticleEntity::class)
@Entity(tableName = "articles_fts")
data class ArticleFts(
    val originalTitle: String,
    val customTitle: String?,
    val plainText: String,
    val tags: String
)
