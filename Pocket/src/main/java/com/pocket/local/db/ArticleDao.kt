package com.pocket.local.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ArticleDao {
    @Query("SELECT * FROM articles WHERE isArchived = :archived ORDER BY savedAt DESC")
    fun getArticles(archived: Boolean = false): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE isFavorite = 1 ORDER BY savedAt DESC")
    fun getFavorites(): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE folderPath LIKE :folderPrefix || '%' ORDER BY savedAt DESC")
    fun getArticlesByFolder(folderPrefix: String): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): ArticleEntity?

    @Query("SELECT * FROM articles WHERE url = :url LIMIT 1")
    fun getByUrlSync(url: String): ArticleEntity?

    @Query("SELECT * FROM articles ORDER BY savedAt DESC")
    fun getAllSync(): List<ArticleEntity>

    @Query("""
        SELECT articles.* FROM articles
        JOIN articles_fts ON articles.id = articles_fts.rowid
        WHERE articles_fts MATCH :query
        ORDER BY articles.savedAt DESC
    """)
    fun searchArticles(query: String): Flow<List<ArticleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(article: ArticleEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(articles: List<ArticleEntity>)

    @Query("UPDATE articles SET customTitle = :newTitle WHERE id = :id")
    suspend fun updateTitle(id: Long, newTitle: String)

    @Query("UPDATE articles SET folderPath = :folderPath WHERE id = :id")
    suspend fun moveToFolder(id: Long, folderPath: String)

    @Query("UPDATE articles SET tags = :tags WHERE id = :id")
    suspend fun updateTags(id: Long, tags: String)

    @Query("UPDATE articles SET scrollPercentage = :progress WHERE id = :id")
    suspend fun updateScrollProgress(id: Long, progress: Float)

    @Query("UPDATE articles SET scrollPercentage = :progress WHERE url = :url")
    suspend fun updateScrollProgressByUrl(url: String, progress: Float)

    @Query("UPDATE articles SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("UPDATE articles SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Delete
    suspend fun delete(article: ArticleEntity)

    @Query("DELETE FROM articles WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("UPDATE articles SET isArchived = :archived WHERE url = :url OR id = :id")
    suspend fun setArchivedByUrlOrId(url: String, id: Long, archived: Boolean)

    @Query("UPDATE articles SET isFavorite = :favorite WHERE url = :url OR id = :id")
    suspend fun setFavoriteByUrlOrId(url: String, id: Long, favorite: Boolean)

    @Query("DELETE FROM articles WHERE url = :url OR id = :id")
    suspend fun deleteByUrlOrId(url: String, id: Long)
}