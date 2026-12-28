package app.ogma.core.audio

import java.io.File

/**
 * Recordings on disk, by file name. Deleting is two steps so it can be undone:
 * [trash] hides a file, then [restore] brings it back or [purge] removes it for good.
 */
class AudioStore(private val dir: File) {
    init { dir.mkdirs() }

    fun create(): File = generateSequence(System.currentTimeMillis()) { it + 1 }
        .map { File(dir, "note-$it.wav") }.first { !it.exists() }

    fun file(name: String) = File(dir, name)
    /** Moves [source] in under [name], or a free name if that one is taken. Returns the name it got. */
    fun adopt(source: File, name: String): String {
        val target = file(name).takeIf { !it.exists() && !trashed(name).exists() } ?: create()
        if (!source.renameTo(target)) source.copyTo(target)
        return target.name
    }

    fun trash(name: String) { file(name).renameTo(trashed(name)) }
    fun restore(name: String) { trashed(name).renameTo(file(name)) }
    fun purge(name: String) { trashed(name).delete() }

    fun recordings(): List<File> = dir.listFiles { f -> f.extension == "wav" }.orEmpty().sortedBy { it.name }
    fun emptyTrash() { dir.listFiles { f -> f.extension == "trash" }?.forEach { it.delete() } }

    private fun trashed(name: String) = File(dir, "$name.trash")
}
