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
It builds against the newest script API release by default
(`projectxApiVersion=latest` in `gradle.properties`), so reloading the Gradle project
after an engine update is all it takes. Put a version number there instead to pin one.

Build and install:

```bash
./gradlew installScripts
```

That copies the jar to `~/.projectx/scripts/dev/`, where the engine loads it. Your own scripts show in the overlay under **Scripts > Local**, kept apart from everything the store installs. Press refresh there after installing a new build.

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
`loop()` or `live { }`. Keep the `plugin.compose` line, `google()` and the Compose
dependency even if you draw no Compose panels: the API's `Script` class refers to
Compose types, so Java scripts need them to compile too.

Delete whichever language you do not want, rename the package and class, and you
have your own script. Both can also coexist in one jar.

## The combat template

`src/main/kotlin/com/example/script/combat/` is a starting point for a boss or
combat script. As shipped it fights the NPCs named in its Targets setting at the
tile you start it on, with a Necromancy rotation, food and potions, prayers,
looting, death recovery and optional War's Retreat restocks. Each part lives in
its own file, so you change one thing in one place:

| File | What to change there |
|---|---|
| `ExampleBossFighter.kt` | The stages the loop picks from (Death's Office, looting, War's Retreat, fighting, travelling) and the order of a fight pass. Add a stage as one more `Stage(...)` entry. |
| `Rotations.kt` | Your rotations. A `Rotation` has an opener (steps run in order) and a sustain list (the first ready `Pick` is cast each global cooldown). `RotationRule`s choose one for each target, first match wins. For another combat style, write a `Spell` object and a rules function like `Necromancy` and `necromancyRules`. |
| `Upkeep.kt` | Eating, brews, restores, overloads, adrenaline potions, Excalibur and the elven shard (through the API's `CombatSupplies`), emergency defensives, fleeing, and the offensive and protection prayers. |
| `Mechanics.kt` | Your boss's mechanics, as `Mechanic(name, cooldown, trigger, response)` entries, most urgent first, and the protection prayer threats for `PrayerFlicker`. The two examples use placeholder animation ids from the settings; replace them with your boss's. |
| `Targeting.kt` | Which NPC to fight. The target is kept until it dies, and attacked again only after you have stopped fighting it for a few ticks. |
| `Casting.kt` | `ActionBarGate`, which every action-bar press goes through: one press per tick, a cast counts only once its cooldown starts or adrenaline, stacks or its effect change, and an ability pressed twice with nothing happening is left alone for a few ticks. |
| `Loot.kt` | Picking up the drop after a kill. |
| `BossFighterSettings.kt` | The settings, grouped into Fight, Rotation, Health and prayer, Supplies, War's Retreat and Limits. |

Put the abilities, prayers and Eat Food you use on your action bars; the script
logs any prayer it needs that is missing.

## Next

Read [WRITING-SCRIPTS.md](https://github.com/iEasyScript/script-api/blob/main/WRITING-SCRIPTS.md)
in the script-api repository for the full guide.
