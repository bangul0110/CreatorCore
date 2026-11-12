package xyz.bangul.creatorcore.paper.text

import java.io.IOException
import java.lang.reflect.Proxy
import java.nio.file.Path
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.configuration.InvalidConfigurationException
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import xyz.bangul.creatorcore.text.MessageCatalog
import xyz.bangul.creatorcore.text.MessageId
import xyz.bangul.creatorcore.text.placeholder

class ConfigMessagesTest {
    private object Feedback : MessageCatalog() {
        val DENIED = message("feedback.denied", "<red>Denied</red>")
        val HELP = message("feedback.help", listOf("<gold>Help</gold>", "Second line"))
        val SAVED = message<String>("feedback.saved", "<green><name></green>") {
            placeholder("name", it)
        }
    }

    private enum class FeedbackMessage(
        override val path: String,
        override val defaultTemplate: String,
    ) : MessageId {
        SAVED("feedback.saved", "Saved"),
        HIDDEN("feedback.hidden", "Visible by default"),
        INVALID("feedback.invalid", "Fallback"),
        DENIED("feedback.denied", "Denied"),
    }

    @Test
    fun `nested config strings override defaults and support placeholders`() {
        val config = YamlConfiguration()
        config.loadFromString(
            """
            messages:
              feedback:
                saved: "<green><name></green>"
                hidden: ""
                invalid: true
            """.trimIndent(),
        )

        val messages = config.configMessages()

        assertEquals(
            Component.text("<red>Bangul</red>", NamedTextColor.GREEN),
            messages[FeedbackMessage.SAVED, placeholder("name", "<red>Bangul</red>")],
        )
        assertEquals(Component.empty(), messages[FeedbackMessage.HIDDEN])
        assertEquals(Component.text("Fallback"), messages[FeedbackMessage.INVALID])
        assertEquals(Component.text("Denied"), messages[FeedbackMessage.DENIED])
        assertEquals(Component.empty(), messages.render("feedback.hidden"))
        assertThrows(NoSuchElementException::class.java) { messages.render("feedback.unknown") }

        val legacy = config.configMessages(mapOf("feedback.denied" to "Custom fallback"))
        assertEquals(Component.text("Custom fallback"), legacy.render(FeedbackMessage.DENIED))
    }

    @Test
    fun `catalog caches static components and binds dynamic arguments to the configured template`() {
        val config = YamlConfiguration()
        config.loadFromString(
            """
            messages:
              feedback:
                saved: "<gold><name></gold>"
            """.trimIndent(),
        )
        val messages = config.configMessages(Feedback)

        assertEquals(Component.text("Denied", NamedTextColor.RED), messages[Feedback.DENIED])
        assertSame(messages[Feedback.DENIED], messages[Feedback.DENIED])
        assertEquals(Component.text("<red>A</red>", NamedTextColor.GOLD), messages[Feedback.SAVED, "<red>A</red>"])
        assertEquals(Component.text("B", NamedTextColor.GOLD), messages[Feedback.SAVED, "B"])

        config.set("messages.feedback.denied", "<blue>Reloaded</blue>")
        assertEquals(Component.text("Denied", NamedTextColor.RED), messages[Feedback.DENIED])
        assertEquals(
            Component.text("Reloaded", NamedTextColor.BLUE),
            config.configMessages(Feedback)[Feedback.DENIED],
        )
    }

    @Test
    fun `message lists support overrides empty lists and fallback`() {
        val config = YamlConfiguration()
        config.set("messages.feedback.help", listOf("<green>First</green>", "", "Third"))
        val messages = config.configMessages(Feedback)
        assertEquals(
            listOf(Component.text("First", NamedTextColor.GREEN), Component.empty(), Component.text("Third")),
            messages[Feedback.HELP],
        )
        assertSame(messages[Feedback.HELP], messages[Feedback.HELP])

        config.set("messages.feedback.help", emptyList<String>())
        assertEquals(emptyList<Component>(), config.configMessages(Feedback)[Feedback.HELP])

        config.set("messages.feedback.help", listOf("First", 2))
        assertEquals(
            listOf(Component.text("Help", NamedTextColor.GOLD), Component.text("Second line")),
            config.configMessages(Feedback)[Feedback.HELP],
        )
    }

    @Test
    fun `plugin seeds missing messages once and preserves existing settings`(@TempDir directory: Path) {
        val config = YamlConfiguration()
        val file = directory.resolve("config.yml").toFile()
        var saves = 0
        val plugin = Proxy.newProxyInstance(Plugin::class.java.classLoader, arrayOf(Plugin::class.java)) { _, method, _ ->
            when (method.name) {
                "getConfig" -> config
                "getDataFolder" -> directory.toFile()
                "saveConfig" -> {
                    config.save(file)
                    saves++
                    null
                }
                else -> error(method.name)
            }
        } as Plugin

        plugin.loadMessages(Feedback)
        val saved = YamlConfiguration.loadConfiguration(file)
        assertEquals("<red>Denied</red>", saved.getString("messages.feedback.denied"))
        assertEquals("<green><name></green>", saved.getString("messages.feedback.saved"))
        assertEquals(listOf("<gold>Help</gold>", "Second line"), saved.getStringList("messages.feedback.help"))
        assertEquals(1, saves)

        config.set("messages.feedback.denied", "")
        config.set("messages.feedback.saved", null)
        config.set("other-setting", 42)
        config.save(file)
        val messages = plugin.loadMessages(Feedback)
        assertEquals(Component.empty(), messages[Feedback.DENIED])
        assertEquals(42, YamlConfiguration.loadConfiguration(file).getInt("other-setting"))
        assertEquals(2, saves)

        plugin.loadMessages(Feedback)
        assertEquals(2, saves)

        config.set("messages.feedback", "Keep this value")
        config.save(file)
        val fallback = plugin.loadMessages(Feedback)
        assertEquals("Keep this value", YamlConfiguration.loadConfiguration(file).getString("messages.feedback"))
        assertEquals(Component.text("Denied", NamedTextColor.RED), fallback[Feedback.DENIED])
        assertEquals(2, saves)

        config.set("messages", null)
        val invalidYaml = "messages: ["
        file.writeText(invalidYaml)
        assertThrows(InvalidConfigurationException::class.java) { plugin.loadMessages(Feedback) }
        assertEquals(invalidYaml, file.readText())
        assertEquals(2, saves)
    }

    @Test
    fun `reload reads the current file and leaves the previous snapshot usable on failure`(@TempDir directory: Path) {
        val file = directory.resolve("config.yml").toFile()
        val plugin = Proxy.newProxyInstance(Plugin::class.java.classLoader, arrayOf(Plugin::class.java)) { _, method, _ ->
            when (method.name) {
                "getDataFolder" -> directory.toFile()
                else -> error(method.name)
            }
        } as Plugin

        file.writeText("messages:\n  feedback:\n    help: [First]\n")
        val previous = plugin.reloadMessages(Feedback)
        file.writeText("messages:\n  feedback:\n    help: [Second, Third]\n")
        val current = plugin.reloadMessages(Feedback)
        assertEquals(listOf(Component.text("First")), previous[Feedback.HELP])
        assertEquals(listOf(Component.text("Second"), Component.text("Third")), current[Feedback.HELP])

        file.writeText("messages: [")
        assertThrows(IOException::class.java) { plugin.reloadMessages(Feedback) }
        assertEquals(listOf(Component.text("Second"), Component.text("Third")), current[Feedback.HELP])
    }
}
