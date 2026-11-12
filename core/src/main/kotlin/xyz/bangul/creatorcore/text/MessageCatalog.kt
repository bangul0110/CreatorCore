package xyz.bangul.creatorcore.text

import java.util.Collections
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver

class StaticMessageKey internal constructor(
    val path: String,
    internal val defaultTemplate: String,
)

class MessageKey<A> internal constructor(
    val path: String,
    internal val defaultTemplate: String,
    internal val bind: (A) -> TagResolver,
)

class MessageLinesKey internal constructor(
    val path: String,
    internal val defaultTemplates: List<String>,
)

abstract class MessageCatalog {
    private val paths = mutableSetOf<String>()
    private val static = mutableListOf<StaticMessageKey>()
    private val dynamic = mutableListOf<MessageKey<*>>()
    private val lines = mutableListOf<MessageLinesKey>()

    internal val staticKeys: List<StaticMessageKey> get() = static
    internal val dynamicKeys: List<MessageKey<*>> get() = dynamic
    internal val lineKeys: List<MessageLinesKey> get() = lines

    fun defaultTemplates(): Map<String, String> = buildMap {
        for (key in staticKeys) put(key.path, key.defaultTemplate)
        for (key in dynamicKeys) put(key.path, key.defaultTemplate)
    }

    fun defaultLineTemplates(): Map<String, List<String>> =
        lineKeys.associate { it.path to it.defaultTemplates }

    protected fun message(path: String, defaultTemplate: String): StaticMessageKey {
        registerPath(path)
        return StaticMessageKey(path, defaultTemplate).also(static::add)
    }

    protected fun <A> message(path: String, defaultTemplate: String, bind: (A) -> TagResolver): MessageKey<A> {
        registerPath(path)
        return MessageKey(path, defaultTemplate, bind).also(dynamic::add)
    }

    protected fun message(path: String, defaultTemplates: List<String>): MessageLinesKey {
        registerPath(path)
        return MessageLinesKey(path, Collections.unmodifiableList(defaultTemplates.toList())).also(lines::add)
    }

    private fun registerPath(path: String) {
        require(path.isNotBlank()) { "Message path must not be blank" }
        require(paths.add(path)) { "Duplicate message path: $path" }
    }
}
