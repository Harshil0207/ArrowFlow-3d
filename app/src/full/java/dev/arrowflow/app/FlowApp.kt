package dev.arrowflow.app

import android.app.Application
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import dev.arrowflow.data.*
import dev.arrowflow.domain.*
import javax.inject.Inject
import javax.inject.Singleton

@HiltAndroidApp
class FlowApp : Application() {
    @Inject lateinit var preferences: Preferences
    @Inject lateinit var repository: ProgressRepository
    val progress get() = repository.progress
}

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {
    @Provides @Singleton fun settings(app: Application): Preferences = SettingsStore(app)
    @Provides @Singleton fun progress(app: Application): ProgressRepository =
        LocalProgress(Room.databaseBuilder(app, FlowDatabase::class.java, "flow.db").build().saves())
}