package xyz.bangul.creatorcore.paper.text

import java.io.IOException
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.InvalidConfigurationException
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.plugin.Plugin
import xyz.bangul.creatorcore.text.MessageCatalog
import xyz.bangul.creatorcore.text.Messages

fun Plugin.loadMessages(catalog: MessageCatalog): Messages {
    val configuration = config
    var changed = false

    val defaults: Map<String, Any> = catalog.defaultTemplates() + catalog.defaultLineTemplates()
    for ((key, template) in defaults) {
        val path = "messages.$key"
        if (!configuration.canAddMessage(path)) continue
        if (!changed) {
            val file = dataFolder.resolve("config.yml")
            if (file.isFile) YamlConfiguration().load(file)
        }
        val value = configuration.get(path)
        val configured = if (template is String) value as? String else stringLines(value)
        configuration.set(path, configured ?: template)
        changed = true
    }

    if (changed) saveConfig()
    return configuration.configMessages(catalog)
}

@Throws(IOException::class)
fun Plugin.reloadMessages(catalog: MessageCatalog): Messages {
    val file = dataFolder.resolve("config.yml")
    val configuration = YamlConfiguration()
    try {
        configuration.load(file)
    } catch (failure: InvalidConfigurationException) {
        throw IOException("Invalid YAML in ${file.name}", failure)
    }
    return configuration.configMessages(catalog)
}

fun ConfigurationSection.configMessages(): Messages = configMessages(emptyMap())

fun ConfigurationSection.configMessages(catalog: MessageCatalog): Messages {
    val templates = mutableMapOf<String, String>()
    val lines = mutableMapOf<String, List<String>>()
    for ((key, value) in messageValues()) {
        when (value) {
            is String -> templates[key] = value
            is List<*> -> stringLines(value)?.let { lines[key] = it }
        }
    }
    return Messages(catalog, templates, lines)
}

fun ConfigurationSection.configMessages(defaults: Map<String, String>): Messages =
    Messages(defaults + messageValues().stringMessages())

private fun ConfigurationSection.messageValues(): Map<String, Any> =
    getConfigurationSection("messages")?.getValues(true).orEmpty()

private fun Map<String, Any>.stringMessages(): Map<String, String> = buildMap {
    for ((key, value) in this@stringMessages) {
        if (value is String) put(key, value)
    }
}

private fun stringLines(value: Any?): List<String>? {
    val lines = value as? List<*> ?: return null
    return lines.map { it as? String ?: return null }
}

private fun ConfigurationSection.canAddMessage(path: String): Boolean {
    if (get(path, null) != null) return false

    var parent = path.substringBeforeLast('.', "")
    while (parent.isNotEmpty()) {
        val value = get(parent, null)
        if (value != null && value !is ConfigurationSection) return false
        parent = parent.substringBeforeLast('.', "")
    }
    return true
}
