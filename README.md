# My Scripts — a Project X script starter

A working starter project for writing your own Project X scripts. Clone it,
rename it, and start writing.

## Setup

1. Download or clone this repository.
2. Open the folder in IntelliJ IDEA (File → Open) and let the Gradle sync finish.

**Use IntelliJ IDEA 2026.1 or newer.** The API is built with Kotlin 2.4, and older
IDEs cannot read its classes: every `com.projectx` import shows as
`Cannot resolve symbol` even though `./gradlew build` succeeds. Update through
the JetBrains Toolbox or Help → Check for Updates.

The build downloads the script API itself, so there are no jars to
fetch by hand, and a JDK 25 is downloaded for the build if you do not have one.
The API version lives in `gradle.properties`; bump it when the engine updates and
reload the Gradle project.

Build and install:

```bash
./gradlew installScripts
```

That copies the jar to `~/.projectx/scripts/`, where the engine loads it.

If the editor still shows `Cannot resolve symbol` on `com.projectx` imports on a
current IDE, the Gradle sync has not finished or failed: open the Gradle tool
window and press Reload.

## What's here

Two complete, working scripts that do the same job in different languages:

- `src/main/kotlin/com/example/script/ExampleWoodcutter.kt`
- `src/main/java/com/example/script/ExampleJavaWoodcutter.java`

Both show the annotation the engine discovers scripts by, outcome-gated waiting,
randomised delays, a setting the user can change and a small overlay window. They
are line-for-line equivalents, so you can see how each part is written in the
other language.

`src/main/kotlin/com/example/script/ExampleComposeFisher.kt` draws its panel with
Compose, the way the overlay itself is drawn. It shows the one rule that matters for
panels: the panel only displays state, and anything read from the game comes from
`loop()` or `live { }`. If you draw no Compose panels, you can remove the
`plugin.compose` line, `google()` and the Compose dependency from the build.

Delete whichever language you do not want, rename the package and class, and you
have your own script. Both can also coexist in one jar.

## Next

Read [WRITING-SCRIPTS.md](https://github.com/iEasyScript/script-api/blob/main/WRITING-SCRIPTS.md)
in the script-api repository for the full guide.
