package app.ogma.core.audio

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

@Module
@InstallIn(SingletonComponent::class)
internal interface AudioModule {
    @Binds fun microphone(impl: Microphone.Factory): PcmSource.Factory

    companion object {
        @Provides
        @Singleton
        fun store(@ApplicationContext context: Context) = AudioStore(File(context.filesDir, "recordings"))

        @Provides
        @Singleton
        fun studio(@ApplicationContext context: Context, store: AudioStore) =
            MelodyStudio(store, File(context.cacheDir, "melodies"), Dispatchers.Default)

        @Provides fun io(): CoroutineDispatcher = Dispatchers.IO
    }
}
