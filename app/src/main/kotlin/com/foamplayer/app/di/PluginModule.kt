package com.foamplayer.app.di

import android.content.Context
import com.foamplayer.plugins.PluginManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Provides the process-wide look-plugin manager. */
@Module
@InstallIn(SingletonComponent::class)
object PluginModule {
    @Provides
    @Singleton
    fun providePluginManager(@ApplicationContext context: Context): PluginManager =
        PluginManager(context)
}
