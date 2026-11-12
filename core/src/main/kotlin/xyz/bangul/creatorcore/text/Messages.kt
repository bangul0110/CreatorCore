package xyz.bangul.creatorcore.text

import java.util.Collections
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver

interface MessageId {
    val path: String
    val defaultTemplate: String?
        get() = null
}

class Messages private constructor(
    templates: Map<String, String>,
    catalog: MessageCatalog?,
    lineOverrides: Map<String, List<String>>,
) {
    constructor(templates: Map<String, String> = emptyMap()) : this(templates, null, emptyMap())

    constructor(catalog: MessageCatalog, overrides: Map<String, String> = emptyMap()) :
        this(overrides, catalog, emptyMap())

    constructor(catalog: MessageCatalog, overrides: Map<String, String>, lineOverrides: Map<String, List<String>>) :
        this(overrides, catalog, lineOverrides)

    private val templates = templates.toMap()
    private val staticMessages = catalog?.staticKeys?.associateWith {
        template(it.path, it.defaultTemplate).miniMessage()
    }.orEmpty()
    private val dynamicTemplates = catalog?.dynamicKeys?.associateWith {
        template(it.path, it.defaultTemplate)
    }.orEmpty()
    private val lineMessages = catalog?.lineKeys?.associateWith {
        Collections.unmodifiableList((lineOverrides[it.path] ?: it.defaultTemplates).miniMessage())
    }.orEmpty()

    operator fun get(key: StaticMessageKey): Component =
        staticMessages[key] ?: throw NoSuchElementException("Unregistered message key: ${key.path}")

    operator fun get(key: MessageLinesKey): List<Component> =
        lineMessages[key] ?: throw NoSuchElementException("Unregistered message key: ${key.path}")

    operator fun <A> get(key: MessageKey<A>, argument: A): Component {
        val template = dynamicTemplates[key] ?: throw NoSuchElementException("Unregistered message key: ${key.path}")
        return MiniMessage.miniMessage().deserialize(template, key.bind(argument))
    }

    operator fun get(id: MessageId, vararg placeholders: TagResolver): Component =
        template(id.path, id.defaultTemplate).miniMessageWith(placeholders)

    fun render(id: MessageId, vararg placeholders: TagResolver): Component =
        template(id.path, id.defaultTemplate).miniMessageWith(placeholders)

    fun render(key: String, vararg placeholders: TagResolver): Component =
        template(key).miniMessageWith(placeholders)

    private fun template(path: String, defaultTemplate: String? = null): String =
        templates[path] ?: defaultTemplate ?: throw NoSuchElementException("Unknown message key: $path")
}
