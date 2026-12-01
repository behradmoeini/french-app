package app.captef.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import app.captef.SystemFileSystem
import okio.FileSystem
import okio.Path

val AppJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
    coerceInputValues = true
}

/**
 * Keeps the learner's progress in memory and mirrors it to one JSON file (atomic writes, with a
 * .bak copy of the previous version). With a [scope], writes are debounced and run one at a time
 * on a single-threaded dispatcher; without one (tests) they happen immediately.
 */
class ProgressStore(
    private val file: Path,
    private val scope: CoroutineScope?,
    private val fs: FileSystem = SystemFileSystem,
) {
    private val writer = Dispatchers.Default.limitedParallelism(1)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Progress> = _state.asStateFlow()
    private var saveJob: Job? = null

    val value: Progress get() = _state.value

    private val backup: Path get() = file.parent!! / (file.name + ".bak")
    private val temp: Path get() = file.parent!! / (file.name + ".tmp")

    private fun load(): Progress {
        for (f in listOf(file, backup)) {
            try {
                if (!fs.exists(f)) continue
                return AppJson.decodeFromString(Progress.serializer(), fs.read(f) { readUtf8() })
            } catch (_: Exception) {
                // corrupted file: fall through to the backup, then to a fresh state
            }
        }
        return Progress()
    }

    fun update(transform: (Progress) -> Progress) {
        _state.update(transform)
        scheduleSave(400)
    }

    /** Writes now (used when the app leaves the screen). */
    fun saveNow() = scheduleSave(0)

    private fun scheduleSave(delayMs: Long) {
        if (scope == null) { write(); return }
        saveJob?.cancel()
        saveJob = scope.launch(writer) {
            if (delayMs > 0) delay(delayMs)
            write()
        }
    }

    private fun write() {
        try {
            file.parent?.let { fs.createDirectories(it) }
            fs.write(temp) { writeUtf8(AppJson.encodeToString(Progress.serializer(), _state.value)) }
            if (fs.exists(file)) fs.copy(file, backup)
            fs.atomicMove(temp, file)
        } catch (_: Exception) {
            // disk full or similar: progress stays in memory and the next save retries
        }
    }

    fun exportJson(): String = AppJson.encodeToString(Progress.serializer(), _state.value)

    /** Replaces the whole progress with an exported file. Returns false if it does not parse. */
    fun importJson(text: String): Boolean = try {
        val p = AppJson.decodeFromString(Progress.serializer(), text)
        _state.value = p
        saveNow()
        true
    } catch (_: Exception) {
        false
    }
}
