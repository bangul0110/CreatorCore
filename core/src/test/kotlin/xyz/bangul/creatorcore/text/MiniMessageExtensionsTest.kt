package xyz.bangul.creatorcore.text

import net.kyori.adventure.text.minimessage.MiniMessage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MiniMessageExtensionsTest {
    @Test
    fun `collections and messages preserve Adventure resolver precedence`() {
        val lines = listOf("<gold><name></gold>", "<name> has <points> points")
        val tags = arrayOf(
            placeholder("name", "First"),
            placeholder("name", "<red>Bangul</red>"),
            placeholder("points", "42"),
        )
        val expected = lines.map { MiniMessage.miniMessage().deserialize(it, *tags) }
        val id = object : MessageId {
            override val path = "test"
        }
        val messages = Messages(mapOf(id.path to lines.first()))

        assertEquals(expected, lines.miniMessage(*tags))
        assertEquals(expected.first(), messages[id, tags[0], tags[1], tags[2]])
        assertEquals(expected.first(), messages.render(id.path, *tags))
        assertEquals(lines.miniMessage(), lines.miniMessage(*emptyArray()))
    }
}
