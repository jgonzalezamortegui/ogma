package app.ogma.core.transcription

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.IOException
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal interface TranscriptionModule {
    @Binds fun transcriber(impl: WhisperTranscriber): Transcriber

    companion object {
        @Provides
        @Singleton
        fun model(@ApplicationContext context: Context) = SpeechModel(File(context.filesDir, "models"), WhisperSmall) { name ->
            try { context.assets.openFd(name) } catch (_: IOException) { null }
        }
    }
}
