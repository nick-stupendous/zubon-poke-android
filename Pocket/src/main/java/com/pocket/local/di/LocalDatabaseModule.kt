package com.pocket.local.di

import android.content.Context
import androidx.room.Room
import com.pocket.local.db.AppDatabase
import com.pocket.local.db.ArticleDao
import com.pocket.local.parser.LocalArticleParser
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LocalDatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "pocket_local.db"
        ).build()
    }

    @Provides
    fun provideArticleDao(db: AppDatabase): ArticleDao = db.articleDao()

    @Provides
    @Singleton
    fun provideArticleParser(): LocalArticleParser = LocalArticleParser()
}
