package com.hfad.atomgit.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.hfad.atomgit.data.alert.NotificationPermission
import com.hfad.atomgit.data.alert.SystemNotifier
import com.hfad.atomgit.data.repository.CodeViewerPreferencesRepository
import com.hfad.atomgit.data.repository.DefaultCodeViewerPreferencesRepository
import com.hfad.atomgit.data.repository.DefaultNotificationPreferencesRepository
import com.hfad.atomgit.data.repository.DefaultThemePreferencesRepository
import com.hfad.atomgit.data.repository.NotificationPreferencesRepository
import com.hfad.atomgit.data.repository.ThemePreferencesRepository
import com.hfad.atomgit.notification.AndroidNotificationPermission
import com.hfad.atomgit.notification.AndroidSystemNotifier
import com.hfad.atomgit.notification.NotificationScheduler
import com.hfad.atomgit.notification.WorkNotificationScheduler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ThemePreferences

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class CodeViewerPreferencesStore

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class NotificationPreferencesStore

@Module
@InstallIn(SingletonComponent::class)
abstract class SettingsModule {

    @Binds
    @Singleton
    abstract fun bindThemePreferencesRepository(
        impl: DefaultThemePreferencesRepository,
    ): ThemePreferencesRepository

    @Binds
    @Singleton
    abstract fun bindCodeViewerPreferencesRepository(
        impl: DefaultCodeViewerPreferencesRepository,
    ): CodeViewerPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindNotificationPreferencesRepository(
        impl: DefaultNotificationPreferencesRepository,
    ): NotificationPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindSystemNotifier(impl: AndroidSystemNotifier): SystemNotifier

    @Binds
    @Singleton
    abstract fun bindNotificationPermission(
        impl: AndroidNotificationPermission,
    ): NotificationPermission

    @Binds
    @Singleton
    abstract fun bindNotificationScheduler(
        impl: WorkNotificationScheduler,
    ): NotificationScheduler

    companion object {
        @Provides
        @Singleton
        @ThemePreferences
        fun provideThemePreferencesDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile("theme_preferences") },
        )

        @Provides
        @Singleton
        @CodeViewerPreferencesStore
        fun provideCodeViewerPreferencesDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile("code_viewer_preferences") },
        )

        @Provides
        @Singleton
        @NotificationPreferencesStore
        fun provideNotificationPreferencesDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile("notification_preferences") },
        )
    }
}
