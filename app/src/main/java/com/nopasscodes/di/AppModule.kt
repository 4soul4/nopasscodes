package com.nopasscodes.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.nopasscodes.config.ConfigManager
import com.nopasscodes.core.canary.CanaryManager
import com.nopasscodes.core.nuke.NukeProtocol
import com.nopasscodes.core.panic.PanicManager
import com.nopasscodes.core.security.SecurityCore
import com.nopasscodes.core.security.VoldManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "secure_vault_config")

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
        return context.dataStore
    }

    @Provides
    @Singleton
    fun provideConfigManager(dataStore: DataStore<Preferences>): ConfigManager {
        return ConfigManager(dataStore)
    }

    @Provides
    @Singleton
    fun provideVoldManager(@ApplicationContext context: Context): VoldManager {
        return VoldManager(context)
    }

    @Provides
    @Singleton
    fun provideSecurityCore(
        @ApplicationContext context: Context,
        voldManager: VoldManager
    ): SecurityCore {
        return SecurityCore(context, voldManager)
    }

    @Provides
    @Singleton
    fun providePanicManager(
        @ApplicationContext context: Context,
        securityCore: SecurityCore,
        configManager: ConfigManager
    ): PanicManager {
        return PanicManager(context, securityCore, configManager)
    }

    @Provides
    @Singleton
    fun provideNukeProtocol(
        @ApplicationContext context: Context,
        securityCore: SecurityCore,
        configManager: ConfigManager
    ): NukeProtocol {
        return NukeProtocol(context, securityCore, configManager)
    }

    @Provides
    @Singleton
    fun provideCanaryManager(
        @ApplicationContext context: Context,
        configManager: ConfigManager,
        panicManager: PanicManager,
        nukeProtocol: NukeProtocol
    ): CanaryManager {
        return CanaryManager(context, configManager, panicManager, nukeProtocol)
    }
}
