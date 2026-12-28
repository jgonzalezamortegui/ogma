package app.ogma.core.data

import android.content.Context
import androidx.room.Room
import app.ogma.core.database.IdeaDao
import app.ogma.core.database.OgmaDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
internal interface DataModule {
    @Binds fun repository(impl: OfflineIdeaRepository): IdeaRepository

    companion object {
        @Provides
        @Singleton
        fun database(@ApplicationContext context: Context): OgmaDatabase =
            Room.databaseBuilder(context, OgmaDatabase::class.java, "ogma.db").build()

        /** For work that must finish even if the screen that asked for it is gone. */
        @Provides
        @Singleton
        @ApplicationScope
        fun scope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        @Provides fun ideaDao(db: OgmaDatabase): IdeaDao = db.ideaDao()
    }
}
