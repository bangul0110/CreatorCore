package xyz.bangul.creatorcore.data

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class JsonFileTest {
    @Test
    fun `creates parent directories and round trips UTF-8 data`(@TempDir directory: Path) {
        val store = JsonFile(directory.resolve("players/state.json"))
        assertNull(store.load())

        val data = JSONObject()
            .put("name", "방울")
            .put("stats", JSONObject().put("points", 42))
            .put("tags", JSONArray(listOf("서버", "Paper")))
        store.save(data)

        val loaded = requireNotNull(store.load())
        assertEquals("방울", loaded.getString("name"))
        assertEquals(42, loaded.getJSONObject("stats").getInt("points"))
        assertEquals("서버", loaded.getJSONArray("tags").getString(0))

        store.save(JSONObject().put("name", "새 이름"))
        assertEquals("새 이름", store.load()?.getString("name"))
        assertEquals(1, store.load()?.length())
    }

    @Test
    fun `rejects incomplete or trailing JSON`(@TempDir directory: Path) {
        val store = JsonFile(directory.resolve("state.json"))
        for (invalid in listOf("{", """{"points": 42}extra""", """{"points": 42,}""")) {
            Files.writeString(store.path, invalid)
            assertThrows(IOException::class.java) { store.load() }
        }
    }

    @Test
    fun `failed serialization keeps the previous file and removes the temporary file`(@TempDir directory: Path) {
        val store = JsonFile(directory.resolve("state.json"))
        store.save(JSONObject().put("points", 42))
        val invalid = JSONObject().put("points", JSONString { error("Cannot serialize") })

        assertThrows(IOException::class.java) { store.save(invalid) }
        assertEquals(42, store.load()?.getInt("points"))
        Files.list(directory).use { assertEquals(listOf(store.path), it.toList()) }
    }
}
