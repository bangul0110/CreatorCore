package xyz.bangul.creatorcore.data

import java.io.IOException
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import org.json.JSONObject

class JsonStore<T : Any> private constructor(
    private val file: JsonFile,
    private val decode: (JSONObject) -> T,
    private val encode: (T) -> JSONObject,
    initial: State<T>,
) {
    private class State<T>(val value: T, val dirty: Boolean)

    private val stateLock = Any()
    private val fileLock = Any()

    @Volatile
    private var state = initial

    val value: T get() = state.value
    val isDirty: Boolean get() = state.dirty

    fun update(transform: (T) -> T): T = synchronized(stateLock) {
        val previous = state
        val updated = transform(previous.value)
        if (updated == previous.value) return@synchronized previous.value
        state = State(updated, dirty = true)
        updated
    }

    @Throws(IOException::class)
    fun save(): Boolean = synchronized(fileLock) {
        val snapshot = state
        if (!snapshot.dirty) return@synchronized false

        file.save(encode(snapshot.value))
        synchronized(stateLock) {
            if (state === snapshot) state = State(snapshot.value, dirty = false)
        }
        true
    }

    @JvmOverloads
    @Throws(IOException::class)
    fun reload(discardUnsavedChanges: Boolean = false): T = synchronized(fileLock) {
        val previous = state
        check(discardUnsavedChanges || !previous.dirty) { "Save changes before reloading ${file.path}" }

        val data = file.load() ?: throw NoSuchFileException(file.path.toString())
        val loaded = decode(data)
        synchronized(stateLock) {
            check(state === previous) { "Data changed while reloading ${file.path}" }
            state = State(loaded, dirty = false)
        }
        loaded
    }

    companion object {
        @JvmStatic
        @Throws(IOException::class)
        fun <T : Any> open(
            path: Path,
            defaultValue: () -> T,
            decode: (JSONObject) -> T,
            encode: (T) -> JSONObject,
        ): JsonStore<T> {
            val file = JsonFile(path)
            val data = file.load()
            val initial = if (data == null) State(defaultValue(), dirty = true) else State(decode(data), dirty = false)
            return JsonStore(file, decode, encode, initial)
        }
    }
}
