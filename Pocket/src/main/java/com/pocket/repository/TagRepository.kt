package com.pocket.repository

import com.pocket.local.db.AppDatabase
import com.pocket.sdk.Pocket
import com.pocket.sdk.api.generated.thing.Tag
import com.pocket.sdk.api.generated.thing.Tags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TagRepository @Inject constructor(
    private val pocket: Pocket,
    private val db: AppDatabase,
) {
    companion object {
        private val globalRefresh = MutableStateFlow(0)

        @JvmStatic
        fun notifyChanged() {
            globalRefresh.value += 1
        }
    }

    private fun buildTagsFromDb(): Tags {
        val articles = db.articleDao().getAllSync()
        val distinctTags = articles
            .flatMap { it.tags.split(",") }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
        val recent = distinctTags.take(3).map { Tag.Builder().tag(it).build() }
        return Tags.Builder()
            .tags(distinctTags)
            .recentlyUsed(recent)
            .build()
    }

    suspend fun getTags(): Tags = withContext(Dispatchers.IO) {
        buildTagsFromDb()
    }

    fun getTagsAsFlow(): Flow<Tags> = globalRefresh.map {
        withContext(Dispatchers.IO) { buildTagsFromDb() }
    }

    fun editTags(tagsMap: Map<String, String>) {
        if (tagsMap.isEmpty()) return
        Thread {
            val articles = db.articleDao().getAllSync()
            for (article in articles) {
                val current = article.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                if (current.isEmpty()) continue
                val updated = current.map { t -> tagsMap[t]?.trim()?.takeIf { it.isNotEmpty() } ?: t }.distinct()
                if (updated != current) {
                    kotlinx.coroutines.runBlocking {
                        db.articleDao().updateTags(article.id, updated.joinToString(","))
                    }
                }
            }
            notifyChanged()
        }.start()
    }

    fun deleteTag(tag: String) {
        Thread {
            val articles = db.articleDao().getAllSync()
            for (article in articles) {
                val current = article.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                if (current.contains(tag)) {
                    val updated = current.filterNot { it == tag }
                    kotlinx.coroutines.runBlocking {
                        db.articleDao().updateTags(article.id, updated.joinToString(","))
                    }
                }
            }
            notifyChanged()
        }.start()
    }
}
