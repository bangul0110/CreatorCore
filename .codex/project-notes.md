# CreatorCore 작업 메모

- Minecraft 26.3용 Kotlin/JVM 초기 프로젝트다. 공통 API와 config, database, cache 등은 플랫폼 의존성 없이 `core`의 패키지로 추가한다. 실제 필요가 생기면 Gradle 모듈 분리를 검토한다.
- 각 플랫폼 어댑터는 `:core`를 공개 의존성으로 사용한다. Paper와 Folia는 안정 Paper API로 컴파일하는 `:platforms:paper`를 공유한다. Folia 26.3 알파 API는 Folia 예제의 컴파일 의존성이다.
- 예제 네 개는 최소 진입점과 패키징 검증용이다. Folia에서 region, entity, global scheduler 규칙과 런타임 호환성을 검증한 후 `folia-supported: true`를 선언한다.
- Fabric은 서버 전용 Loom 구성이다. 예제 실행에는 Fabric API와 CreatorCore Fabric 모듈이 필요하다. Velocity 예제는 애너테이션 프로세서로 `velocity-plugin.json`을 생성한다.
- Kotlin으로 플랫폼 구현을 추가하면 런타임 제공 방식을 정한다. Maven Central 공개 발행 전에 네임스페이스, SCM 및 개발자 정보, 서명과 인증을 설정한다.

## 로컬 검증

JDK 25로 빌드한다. 공통 모듈은 Java 21, 플랫폼과 예제는 Java 25를 타깃으로 한다. 의존성 버전은 `gradle/libs.versions.toml`에서 관리한다. 이 작업 환경에서는 `.local-build/jdk-25.0.5.0.3`과 `.local-build/gradle-home`을 로컬 검증에 사용했다.

```powershell
.\gradlew.bat --offline --configure-on-demand :projects :core:build :platforms:paper:build :platforms:velocity:build :examples:paper-example:build :examples:folia-example:build :examples:velocity-example:build
```

위 명령으로 모듈 목록, 공통 JUnit 테스트 및 Paper/Folia/Velocity 예제 빌드를 확인했다. 전체 빌드는 이 환경에서 Fabric 공식 Maven의 TLS 오류로 막혔다. PaperMC Maven 프록시로 Loom을 로드한 검증에서도 Mojang 버전 매니페스트 요청에 TLS 오류가 발생했다. 서버 실행은 검증 범위에 포함되지 않았다.

## 코드 작성 선호

- 코드와 코드 예제에는 주석과 KDoc을 추가하지 않는다.
