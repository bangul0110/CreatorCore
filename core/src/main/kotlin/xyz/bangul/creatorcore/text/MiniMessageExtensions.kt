package xyz.bangul.creatorcore.text

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver

fun String.miniMessage(): Component = MiniMessage.miniMessage().deserialize(this)

fun String.miniMessage(vararg placeholders: TagResolver): Component =
    miniMessageWith(placeholders)

fun List<String>.miniMessage(): List<Component> = this.map { it.miniMessage() }

fun Collection<String>.miniMessage(): List<Component> = this.map { it.miniMessage() }

fun Collection<String>.miniMessage(vararg placeholders: TagResolver): List<Component> {
    if (placeholders.isEmpty()) return miniMessage()
    val parser = MiniMessage.miniMessage()
    val resolver = placeholders.combinedResolver()
    return map { parser.deserialize(it, resolver) }
}

internal fun String.miniMessageWith(placeholders: Array<out TagResolver>): Component =
    if (placeholders.isEmpty()) miniMessage()
    else MiniMessage.miniMessage().deserialize(this, placeholders.combinedResolver())

private fun Array<out TagResolver>.combinedResolver(): TagResolver =
    if (size == 1) this[0] else TagResolver.resolver(asList())

fun placeholder(name: String, value: String): TagResolver = Placeholder.unparsed(name, value)
