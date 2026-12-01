# Third-party components and assets

| Component | Use | License |
|---|---|---|
| [Kotlin Toolchain](https://github.com/JetBrains/kotlin-toolchain) wrapper scripts (JetBrains) | build bootstrap (`kotlin`, `kotlin.bat`, release 0.14.1) | Apache-2.0 |
| Gradle Wrapper | build bootstrap during the Toolchain migration (`gradle/wrapper`) | Apache-2.0 |
| [Kotlin agent skills](https://github.com/Kotlin/kotlin-agent-skills) (JetBrains) | coding-agent instructions (`.claude/skills`, `.agents/skills`, locked by `skills-lock.json`) | Apache-2.0 |
| [ktlint](https://github.com/pinterest/ktlint) rule engine and standard rules | build-time lint in `plugins/ktlint` (not shipped in apps) | MIT |
| [Chewy font (Sideshow / Font Diner)](https://github.com/google/fonts/tree/main/apache/chewy) | in-game HUD text (`render/composeResources/font/chewy.ttf`) | Apache-2.0 — [Apache-2.0-Chewy.txt](licenses/Apache-2.0-Chewy.txt) |
| SpawnKit pixel kit — original 16×16 art drawn for SpawnKit (`core/gameplay/.../kit/`) | 34 sprite sheets and 37 ready-to-play pieces; contact sheet in [kit-contact-sheet.png](media/kit-contact-sheet.png) | Apache-2.0 |
| [Koog](https://github.com/JetBrains/koog) 1.3.0 (JetBrains) | live-model adapter in `ai` (`prompt-executor-anthropic-client`, `prompt-executor-model`, `http-client-ktor`), with Ktor client engines (OkHttp, Darwin, JS) | Apache-2.0 |
| [JNA](https://github.com/java-native-access/jna) 5.19.1 (`jna-platform`) | Windows DPAPI encryption of assistant keys in the desktop builder (`app/shared`, JVM only) | Apache-2.0 or LGPL-2.1 (dual license; used under Apache-2.0) |
| [Exposed](https://github.com/JetBrains/Exposed) 1.6.1 (JetBrains) | server database access (`exposed-core`, `exposed-jdbc`) | Apache-2.0 |
| [SQLite JDBC](https://github.com/xerial/sqlite-jdbc) 3.54.1.0 (Xerial), bundling SQLite | the server's SQLite database driver | Apache-2.0 (SQLite itself is public domain) |
| [Ktor server](https://ktor.io/) core and CIO engine 3.6.1 (JetBrains) | the server's HTTP | Apache-2.0 |
| [SLF4J](https://www.slf4j.org/) 2.0.19 (`slf4j-simple`) | the server's log | MIT |
| [Ktor client](https://ktor.io/) core 3.6.1 (JetBrains) | `HostedModel` in `ai` calls SpawnKit's server (already used by Koog) | Apache-2.0 |
| Kotlin Multiplatform wizard output (JetBrains, kmp.jetbrains.com) | initial project skeleton and iOS Xcode project | generated code, used under the wizard's terms |

**Only Apache-2.0 or MIT** (owner, 2026-11-29, for the contest): shipped code, fonts and media must be under one of
these, or dual-licensed with one of them (JNA). Check a library's licence, and those it brings, before adding it.
Passwords (PBKDF2) and mail (SMTP) use the JDK instead of Bouncy Castle and Angus Mail; the server runs on Ktor's CIO
engine instead of Netty; the log is SLF4J's instead of Logback. Build and test tools that are not shipped (Gradle,
JUnit) are outside this rule.

Library dependencies are declared in `gradle/libs.versions.toml`. Fonts, images and sounds added to the repository
are listed here with their source and license when they are added.
