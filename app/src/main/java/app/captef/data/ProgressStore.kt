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
import java.io.File

val AppJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
    coerceInputValues = true
}

/** Keeps the learner's progress in memory and mirrors it to one JSON file (atomic writes). */
class ProgressStore(private val file: File, private val scope: CoroutineScope?) {
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Progress> = _state.asStateFlow()
    private var saveJob: Job? = null

    val value: Progress get() = _state.value

    private fun load(): Progress {
        for (f in listOf(file, backupFile())) {
            if (!f.exists()) continue
            try {
                return AppJson.decodeFromString(Progress.serializer(), f.readText())
            } catch (_: Exception) {
                // corrupted file: fall through to the backup, then to a fresh state
            }
        }
        return Progress()
    }

    private fun backupFile() = File(file.parentFile, file.name + ".bak")

    fun update(transform: (Progress) -> Progress) {
        _state.update(transform)
        scheduleSave()
    }

    private fun scheduleSave() {
        if (scope == null) { saveNow(); return }
        saveJob?.cancel()
        saveJob = scope.launch(Dispatchers.IO) {
            delay(400)
            saveNow()
        }
    }

    @Synchronized
    fun saveNow() {
        try {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(AppJson.encodeToString(Progress.serializer(), _state.value))
            if (file.exists()) file.copyTo(backupFile(), overwrite = true)
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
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
