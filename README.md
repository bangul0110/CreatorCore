# CreatorCore

CreatorCore는 Fabric, Paper, Folia 서버와 Velocity 프록시 개발에 공통으로 사용할 Kotlin/JVM 오픈소스 라이브러리입니다.

## 공통 기능

`String.miniMessage()`는 MiniMessage 형식의 문자열을 Adventure `Component`로 변환합니다. `placeholder()`로 태그에 일반 텍스트를 넣을 수 있습니다.

```kotlin
import xyz.bangul.creatorcore.text.miniMessage
import xyz.bangul.creatorcore.text.placeholder

val message = "<green>안녕하세요, <name>!</green>".miniMessage(
    placeholder("name", "방울"),
)
```

### Paper·Folia 메시지

플러그인의 메시지 카탈로그에 YAML 경로, 기본 문구, 자리표시자 규칙을 모아 둡니다.

```kotlin
import xyz.bangul.creatorcore.text.MessageCatalog
import xyz.bangul.creatorcore.text.placeholder

object Feedback : MessageCatalog() {
    val DENIED = message("feedback.denied", "<red>권한이 없습니다.</red>")
    val SAVED = message<String>("feedback.saved", "<green><name>님, 저장했습니다.</green>") {
        placeholder("name", it)
    }
}
```

`onEnable()`에서 `loadMessages()`로 `Messages`를 만들고, 메시지를 사용하는 클래스에 전달합니다. 이 함수는 카탈로그에서 빠진 메시지 키만 플러그인의 `config.yml`에 추가합니다.

```kotlin
import xyz.bangul.creatorcore.paper.text.loadMessages

val messages = loadMessages(Feedback)

val feedback = messages[Feedback.SAVED, "방울"]
val denied = messages[Feedback.DENIED]
```

`config.yml`에 문자열이 있으면 빈 문자열을 포함해 해당 값을 그대로 사용합니다. 여러 줄 문구는 카탈로그에서 `message("feedback.help", listOf("첫째 줄", "둘째 줄"))`로 등록하고, `messages[Feedback.HELP]`로 `List<Component>`를 가져옵니다. YAML의 빈 목록은 출력할 줄이 없다는 뜻입니다. 값의 타입이 카탈로그와 다르면 파일의 값을 그대로 두고 기본 문구를 사용합니다. 고정 메시지는 로딩할 때 파싱한 `Component`를 재사용합니다.

이 흐름은 `paper-example`에서 확인할 수 있습니다. `bash ./gradlew :examples:paper-example:build`로 만든 JAR를 Paper 서버의 `plugins/`에 넣고 `/creatorcore-example`을 실행합니다. `/creatorcore-example help`는 여러 줄 도움말을 출력합니다. OP는 `plugins/CreatorCorePaperExample/config.yml`을 수정한 뒤 `/creatorcore-example reload`로 메시지만 다시 읽을 수 있습니다. 파일을 읽지 못하면 직전 메시지를 계속 사용합니다.

```yaml
messages:
  feedback:
    help:
      - "<gold>/creatorcore-example</gold>"
      - "<gray>/creatorcore-example reload</gray>"
```

### 치지직·씨미 후원 이벤트

`core`의 후원 API는 두 플랫폼의 실시간 후원 이벤트를 `Donation`으로 전달합니다. 치지직은 `KRW`, 씨미는 `BEAM` 단위를 그대로 사용합니다. 프로젝트 안에서 사용할 때는 필요한 모듈에 `:core` 의존성을 추가합니다.

```kotlin
implementation(project(":core"))
```

```kotlin
import xyz.bangul.creatorcore.donation.DonationClient
import xyz.bangul.creatorcore.donation.DonationPlatform

val donations = DonationClient(DonationPlatform.CHZZK) {
    requireNotNull(System.getenv("CHZZK_ACCESS_TOKEN"))
}.connect(
    onDonation = { event -> println("${event.amount} ${event.unit}") },
    onError = { error -> println(error.message) },
)
```

씨미는 `DonationPlatform.CIME`과 씨미 액세스 토큰을 사용합니다. 사용하려는 플랫폼에 애플리케이션을 등록하고 방송 계정에서 후원 조회 권한에 동의해야 합니다. OAuth 콜백에서 `DonationOAuth.exchange()`가 반환한 토큰을 `oauth.accessTokenProvider(tokens)`에 넘기면, `DonationClient`가 새 연결을 열 때 필요에 따라 토큰을 갱신합니다. [치지직 인증](https://chzzk.gitbook.io/chzzk/chzzk-api/authorization) · [씨미 인증](https://developers.ci.me/docs/authentication)

연결이 끊어지면 간격을 늘리며 재연결합니다. 플러그인을 종료할 때 `donations.close()`를 호출합니다. 후원 콜백은 네트워크 스레드에서 실행되므로 서버나 플레이어 상태를 변경할 때는 해당 플랫폼의 스케줄러로 넘깁니다. [치지직 세션](https://chzzk.gitbook.io/chzzk/chzzk-api/session) · [씨미 세션](https://developers.ci.me/docs/events-sessions) · [씨미 후원 이벤트](https://developers.ci.me/docs/events-donation)

`connect(callbackExecutor = ..., onDonation = ..., onError = ...)`로 후원 콜백을 실행할 스케줄러를 지정할 수 있습니다. Paper에서는 서버 스케줄러로, Folia에서 특정 플레이어를 변경할 때는 해당 플레이어의 엔티티 스케줄러로 넘깁니다. `onConnected`는 후원 구독이 준비될 때 호출됩니다.

Minecraft 서버 없이 치지직 후원을 확인하려면 개발자 콘솔에서 후원 조회 권한을 설정하고 로그인 리다이렉트 주소를 `http://localhost:8080/oauth/callback`으로 등록합니다. 같은 컴퓨터의 터미널에서 아래 명령을 실행하면 Client ID, 화면에 표시되지 않는 Client Secret, 리다이렉트 주소를 순서대로 입력할 수 있습니다. [치지직 인증](https://chzzk.gitbook.io/chzzk/chzzk-api/authorization)

```powershell
.\gradlew.bat :examples:donation-example:installDist
.\examples\donation-example\build\install\donation-example\bin\donation-example.bat
```

브라우저에서 로그인과 후원 조회 동의를 마치고 터미널에 `Subscribed. Waiting for donations.`가 표시되면 수신 준비가 끝난 것입니다. 브라우저가 자동으로 열리지 않으면 콘솔에 표시된 인증 URL을 같은 컴퓨터에서 여세요. 인증으로 받은 토큰은 실행 중 메모리에 보관하며, 만료가 가까워진 뒤 재연결할 때 갱신합니다.

자동 실행 환경에서는 `CHZZK_CLIENT_ID`, `CHZZK_CLIENT_SECRET`과 필요시 `CHZZK_REDIRECT_URI`를 환경 변수로 설정할 수 있습니다. 이미 발급한 토큰은 `CHZZK_ACCESS_TOKEN` 또는 `CIME_ACCESS_TOKEN`으로 넘깁니다. `CHZZK_ACCESS_TOKEN`이 있으면 치지직 브라우저 인증을 건너뜁니다. 두 플랫폼의 인증이 준비돼 있으면 한 예제에서 동시에 구독합니다. 종료하려면 Ctrl+C를 누릅니다.

### JSON 데이터 파일

`JsonFile`은 플레이어 상태처럼 플러그인이 관리하는 JSON 객체를 UTF-8로 저장합니다.

```kotlin
import org.json.JSONObject
import xyz.bangul.creatorcore.data.JsonFile

val file = JsonFile(dataFolder.toPath().resolve("players.json"))
val data = file.load() ?: JSONObject()
data.put("points", 42)
file.save(data)
```

파일이 없으면 `load()`는 `null`을 반환합니다. 읽기 오류나 잘못된 JSON은 `IOException`으로 알립니다. 저장은 같은 디렉터리에 쓴 임시 파일을 원자적으로 교체할 수 있는 파일시스템에서 동작합니다. 자주 바뀌는 데이터는 메모리에 보관하고, 디스크 저장은 서버 틱과 분리해 필요한 시점에 묶어서 실행합니다. 같은 파일에 저장 요청이 겹치면 마지막으로 교체한 데이터가 남습니다.

런타임 상태는 `JsonStore`로 관리할 수 있습니다. 한 파일당 인스턴스 하나를 열고, 불변 데이터와 짧은 `update` 변환을 사용합니다.

```kotlin
import org.json.JSONObject
import xyz.bangul.creatorcore.data.JsonStore

data class PlayerStats(val points: Int)

val stats = JsonStore.open(
    path = dataFolder.toPath().resolve("players.json"),
    defaultValue = { PlayerStats(0) },
    decode = { PlayerStats(it.getInt("points")) },
    encode = { JSONObject().put("points", it.points) },
)

stats.update { it.copy(points = it.points + 1) }
val points = stats.value.points
stats.save()
```

`value`는 메모리 값을 읽고, `save()`는 변경이 있을 때만 파일을 씁니다. 저장 도중의 변경은 다음 저장 대상으로 남습니다. `reload()`는 파일을 읽고 디코딩에 성공하면 메모리 값을 교체합니다. 저장하지 않은 변경이 있으면 리로드가 거절되며, 의도적으로 버리려면 `reload(discardUnsavedChanges = true)`를 사용합니다. 파일 I/O가 발생하는 `open`, `save`, `reload`는 실행 빈도가 높은 서버 틱 코드에서 분리합니다.

## 모듈

| 영역 | 모듈 |
| --- | --- |
| `core` | MiniMessage, 메시지 템플릿, JSON 데이터 파일, 치지직·씨미 후원 API |
| `platforms` | `fabric`, `paper` (Paper와 Folia 공용), `velocity` |
| `examples` | `fabric-example`, `paper-example`, `folia-example`, `velocity-example`, `donation-example` |
| `build-logic` | JVM 컴파일, JUnit, Maven 발행 설정을 공유하는 Gradle 포함 빌드 |

## 개발과 빌드

JDK 25를 설치하고 `JAVA_HOME`을 지정합니다. IntelliJ IDEA에서 저장소 루트를 Gradle 프로젝트로 열고, Gradle 배포판은 Wrapper, Gradle JVM은 JDK 25로 설정합니다. Minecraft 지원 기준은 26.3이고 프록시 기준은 Velocity 4.3.1입니다. 공통 라이브러리는 Java 21을 타깃으로, 플랫폼과 예제는 Java 25를 타깃으로 컴파일합니다. Folia 26.3 API는 공식 알파 빌드에 고정되어 있습니다. 구체적인 의존성 버전은 [버전 카탈로그](gradle/libs.versions.toml)에 있습니다.

```sh
bash ./gradlew projects
bash ./gradlew build
bash ./gradlew :examples:build
```

Windows PowerShell에서는 `bash ./gradlew` 대신 `.\gradlew.bat`를 사용합니다. 각 모듈의 JAR는 해당 모듈의 `build/libs/`에 생성됩니다. `bash ./gradlew :core:publishToMavenLocal`로 Maven 발행 설정을 로컬에서 확인할 수 있습니다.

## 개발 계획

공통 인터페이스와 설정·직렬화·저장소 등의 기능은 `core` 안에 패키지 단위로 추가할 예정입니다. 서버 호환성 검증을 거쳐 Maven Central 발행을 준비합니다.

[MIT License](LICENSE)
