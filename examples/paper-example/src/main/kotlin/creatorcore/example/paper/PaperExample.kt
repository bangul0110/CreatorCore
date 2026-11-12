package creatorcore.example.paper

import java.io.IOException
import java.util.logging.Level
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.plugin.java.JavaPlugin
import xyz.bangul.creatorcore.paper.text.loadMessages
import xyz.bangul.creatorcore.paper.text.reloadMessages
import xyz.bangul.creatorcore.text.Messages

class PaperExample : JavaPlugin() {
    @Volatile
    private lateinit var messages: Messages

    override fun onEnable() {
        messages = loadMessages(Feedback)
    }

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<String>): Boolean {
        val current = messages
        if (!sender.hasPermission("creatorcore.example.use")) {
            sender.sendMessage(current[Feedback.DENIED])
            return true
        }

        if (args.size > 1) return false
        when (args.firstOrNull()?.lowercase()) {
            null -> sender.sendMessage(current[Feedback.WELCOME, sender.name])
            "help" -> current[Feedback.HELP].forEach { sender.sendMessage(it) }
            "reload" -> reloadFeedback(sender)
            else -> return false
        }
        return true
    }

    private fun reloadFeedback(sender: CommandSender) {
        if (!sender.hasPermission("creatorcore.example.reload")) {
            sender.sendMessage(messages[Feedback.DENIED])
            return
        }

        val updated = try {
            reloadMessages(Feedback)
        } catch (failure: IOException) {
            logger.log(Level.WARNING, "Could not reload message configuration", failure)
            sender.sendMessage(messages[Feedback.RELOAD_FAILED])
            return
        }
        messages = updated
        sender.sendMessage(updated[Feedback.RELOADED])
    }
}
