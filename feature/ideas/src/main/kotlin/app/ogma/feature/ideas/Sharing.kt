package app.ogma.feature.ideas

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

internal fun Context.shareText(title: String, text: String) = share(
    Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TITLE, title)
        .putExtra(Intent.EXTRA_SUBJECT, title)
        .putExtra(Intent.EXTRA_TEXT, text),
)

internal fun Context.shareRecording(file: File) {
    val uri = FileProvider.getUriForFile(this, "$packageName.shared", file)
    share(
        Intent(Intent.ACTION_SEND).setType("audio/wav")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = ClipData.newRawUri(null, uri) },
    )
}

private fun Context.share(intent: Intent) {
    try {
        startActivity(Intent.createChooser(intent, null))
    } catch (_: ActivityNotFoundException) {
        // Android itself shows the chooser, even when it is empty.
    }
}
