package creatorcore.example.paper

import xyz.bangul.creatorcore.text.MessageCatalog
import xyz.bangul.creatorcore.text.placeholder

object Feedback : MessageCatalog() {
    val DENIED = message("feedback.denied", "<red>이 명령어를 사용할 권한이 없습니다.</red>")
    val WELCOME = message<String>("feedback.welcome", "<gold><name>님, CreatorCore 예제에 오신 걸 환영합니다!</gold>") {
        placeholder("name", it)
    }
    val HELP = message(
        "feedback.help",
        listOf(
            "<gold>/creatorcore-example</gold> <gray>인사말을 표시합니다.</gray>",
            "<gold>/creatorcore-example reload</gold> <gray>메시지 설정을 다시 읽습니다.</gray>",
        ),
    )
    val RELOADED = message("feedback.reloaded", "<green>메시지 설정을 다시 읽었습니다.</green>")
    val RELOAD_FAILED = message("feedback.reload-failed", "<red>설정을 읽지 못했습니다. 이전 메시지를 유지합니다.</red>")
}
