package app.captef.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.captef.SystemFileSystem
import app.captef.i18n.tr
import okio.FileSystem
import okio.Path

/**
 * "The app was updated, here is what changed": shown once on the first open after an update, however it was
 * installed. The lines are release-notes.md, compiled into the app ([RELEASE_NOTES], see shared/build.gradle.kts).
 *
 * @param running identifies the installed build (version name and code).
 * @param usedBefore the learner had already finished the first-run questions when the app started.
 * @param updatedInstall whether the system says this install was updated since it was first installed; null if unknown.
 */
class WhatsNew(
    private val seenFile: Path,
    private val running: String,
    usedBefore: Boolean,
    updatedInstall: Boolean?,
    private val fs: FileSystem = SystemFileSystem,
) {
    /** True until the learner closes the list. */
    var pending by mutableStateOf(false)
        private set

    init {
        when (decide(readSeen(), running, usedBefore, updatedInstall)) {
            Start.SHOW -> pending = true
            Start.RECORD -> record()
            Start.NOTHING -> {}
        }
    }

    fun close() {
        pending = false
        record()
    }

    private fun readSeen(): String? =
        try { if (fs.exists(seenFile)) fs.read(seenFile) { readUtf8() }.trim().ifEmpty { null } else null } catch (_: Exception) { null }

    private fun record() {
        try {
            seenFile.parent?.let { fs.createDirectories(it) }
            fs.write(seenFile) { writeUtf8(running) }
        } catch (_: Exception) {
            // disk full or similar: the list may appear once more
        }
    }

    enum class Start { NOTHING, RECORD, SHOW }

    companion object {
        const val MAX_LINES = 5

        fun decide(seen: String?, running: String, usedBefore: Boolean, updatedInstall: Boolean?): Start = when {
            seen == running -> Start.NOTHING
            seen != null -> Start.SHOW
            // No record yet: a new install, or the first build with this feature over an older one.
            // Restored data on a new phone counts as used before, but the system knows it is a new install.
            usedBefore && updatedInstall != false -> Start.SHOW
            else -> Start.RECORD
        }

        /** The lines of release-notes.md, or of a GitHub release's text; never empty. */
        fun lines(notes: String): List<String> =
            notes.lines().map { it.trim().removePrefix("- ").removePrefix("* ").trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
                .take(MAX_LINES)
                .ifEmpty { listOf(tr("رفع چند اشکال کوچک.", "Small bug fixes.", "修复了一些小问题。")) }
    }
}
