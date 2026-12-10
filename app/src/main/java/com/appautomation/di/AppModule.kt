package com.appautomation.di

import android.content.Context
import com.appautomation.BuildConfig
import com.appautomation.data.repository.DailyTaskRepository
import com.appautomation.data.repository.DeviceIdStore
import com.appautomation.service.AppLauncher
import com.appautomation.service.AppMonitor
import com.appautomation.service.agent.DeepSeekClient
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    
    @Provides
    @Singleton
    fun provideAppLauncher(@ApplicationContext context: Context): AppLauncher {
        return AppLauncher(context)
    }
    
    @Provides
    @Singleton
    fun provideAppMonitor(@ApplicationContext context: Context): AppMonitor {
        return AppMonitor(context)
    }
    
    @Provides
    @Singleton
    fun provideFirebaseFirestore(): FirebaseFirestore {
        return FirebaseFirestore.getInstance()
    }

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()
    
    /** No proxy url/token (no local.properties entry) = screen agent disabled; the heuristic pipeline still runs. */
    @Provides
    @Singleton
    fun provideDeepSeekClient(deviceIds: DeviceIdStore): DeepSeekClient =
        DeepSeekClient(BuildConfig.AI_PROXY_URL, BuildConfig.AI_PROXY_TOKEN, deviceIds::get)

    @Provides
    @Singleton
    fun provideDailyTaskRepository(firestore: FirebaseFirestore): DailyTaskRepository {
        return DailyTaskRepository(firestore)
    }
}
