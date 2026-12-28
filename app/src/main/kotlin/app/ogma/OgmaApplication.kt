package app.ogma

import android.app.Application
import app.ogma.core.transcription.Transcriptions
import app.ogma.feature.record.RecordingSession
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class OgmaApplication : Application() {
    @Inject lateinit var session: RecordingSession
    @Inject lateinit var transcriptions: Transcriptions

    override fun onCreate() {
        super.onCreate()
        session.wake()
        transcriptions.wake()
    }
}
