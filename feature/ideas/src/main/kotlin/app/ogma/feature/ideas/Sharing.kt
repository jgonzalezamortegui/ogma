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

/** [name] is what the other app gets to see as its file name. */
internal fun Context.shareFile(file: File, type: String = "audio/wav", name: String = file.name) {
    val uri = FileProvider.getUriForFile(this, "$packageName.shared", file, name)
    share(
        Intent(Intent.ACTION_SEND).setType(type)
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
