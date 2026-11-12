package xyz.bangul.creatorcore.data

import java.io.IOException
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONParserConfiguration
import org.json.JSONTokener

class JsonFile(path: Path) {
    val path: Path = path.toAbsolutePath().normalize()
    private val directory = requireNotNull(this.path.parent) { "JSON file must have a parent directory" }

    @Throws(IOException::class)
    fun load(): JSONObject? {
        val reader = try {
            Files.newBufferedReader(path, UTF_8)
        } catch (_: NoSuchFileException) {
            return null
        }

        return reader.use {
            try {
                JSONObject(JSONTokener(it, STRICT_JSON))
            } catch (failure: JSONException) {
                throw IOException("Could not read JSON from $path", failure)
            }
        }
    }

    @Throws(IOException::class)
    fun save(data: JSONObject) {
        val temporary = try {
            Files.createTempFile(directory, ".creatorcore-", ".tmp")
        } catch (_: NoSuchFileException) {
            Files.createDirectories(directory)
            Files.createTempFile(directory, ".creatorcore-", ".tmp")
        }
        try {
            Files.newBufferedWriter(temporary, UTF_8).use {
                try {
                    data.write(it)
                } catch (failure: JSONException) {
                    throw IOException("Could not write JSON to $path", failure)
                }
            }
            Files.move(temporary, path, ATOMIC_MOVE, REPLACE_EXISTING)
        } catch (failure: Throwable) {
            try {
                Files.deleteIfExists(temporary)
            } catch (cleanup: IOException) {
                failure.addSuppressed(cleanup)
            }
            throw failure
        }
    }

    private companion object {
        val STRICT_JSON: JSONParserConfiguration? = JSONParserConfiguration().withStrictMode()
    }
}
