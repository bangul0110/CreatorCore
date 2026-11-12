package xyz.bangul.creatorcore.data

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class JsonStoreTest {
    @Test
    fun `save writes only new or changed data and reload preserves unsaved changes`(@TempDir directory: Path) {
        val path = directory.resolve("players.json")
        val store = openStore(path)
        assertEquals(0, store.value)
        assertTrue(store.save())
        assertFalse(store.save())
        store.update { it }
        assertFalse(store.isDirty)

        store.update { it + 1 }
        assertThrows(IllegalStateException::class.java) { store.reload() }
        assertEquals(1, store.value)
        assertEquals(0, store.reload(discardUnsavedChanges = true))

        JsonFile(path).save(JSONObject().put("points", 4))
        assertEquals(4, store.reload())
        Files.writeString(path, "{")
        assertThrows(IOException::class.java) { store.reload() }
        assertEquals(4, store.value)
        assertFalse(store.isDirty)
    }

    @Test
    fun `an update during a save stays dirty without waiting for encoding`(@TempDir directory: Path) {
        val path = directory.resolve("players.json")
        val saving = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val store = openStore(path) { points ->
            if (points == 1) {
                saving.countDown()
                check(resume.await(5, SECONDS))
            }
            JSONObject().put("points", points)
        }
        store.update { 1 }

        Executors.newSingleThreadExecutor().use { executor ->
            val firstSave = executor.submit<Boolean> { store.save() }
            try {
                assertTrue(saving.await(5, SECONDS))
                assertEquals(2, store.update { 2 })
            } finally {
                resume.countDown()
            }
            assertTrue(firstSave.get(5, SECONDS))
        }

        assertTrue(store.isDirty)
        assertEquals(1, JsonFile(path).load()?.getInt("points"))
        assertTrue(store.save())
        assertEquals(2, JsonFile(path).load()?.getInt("points"))
        assertFalse(store.isDirty)
    }

    @Test
    fun `reload does not replace changes made while decoding`(@TempDir directory: Path) {
        val path = directory.resolve("players.json")
        val decoding = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val store = JsonStore.open(
            path,
            defaultValue = { 0 },
            decode = {
                decoding.countDown()
                check(resume.await(5, SECONDS))
                it.getInt("points")
            },
            encode = { JSONObject().put("points", it) },
        )
        assertTrue(store.save())
        JsonFile(path).save(JSONObject().put("points", 10))

        Executors.newSingleThreadExecutor().use { executor ->
            val reloading = executor.submit<Int> { store.reload() }
            try {
                assertTrue(decoding.await(5, SECONDS))
                store.update { 1 }
            } finally {
                resume.countDown()
            }
            val failure = assertThrows(ExecutionException::class.java) { reloading.get(5, SECONDS) }
            assertInstanceOf(IllegalStateException::class.java, failure.cause)
        }

        assertEquals(1, store.value)
        assertTrue(store.isDirty)
    }

    private fun openStore(path: Path, encode: (Int) -> JSONObject = { JSONObject().put("points", it) }): JsonStore<Int> =
        JsonStore.open(path, defaultValue = { 0 }, decode = { it.getInt("points") }, encode = encode)
}
