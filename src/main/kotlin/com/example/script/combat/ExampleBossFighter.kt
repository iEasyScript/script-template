package com.example.script.combat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import com.projectx.script.ComposePanel
import com.projectx.script.ConfigurableScript
import com.projectx.script.Script
import com.projectx.script.ScriptCategory
import com.projectx.script.ScriptDescription
import com.projectx.script.api.WarsRetreat
import com.projectx.script.api.WarsRetreatTrip
import com.projectx.script.api.awaitServerTick
import com.projectx.script.api.inDeathsOffice
import com.projectx.script.api.isLoggedIn
import com.projectx.script.api.localPlayer
import com.projectx.script.api.log
import com.projectx.script.api.reclaimFromDeath
import com.projectx.script.api.runWarsRetreatTrip
import com.projectx.script.api.webWalk
import com.projectx.ui.compose.components.Readout
import com.projectx.util.gaussian
import world.gregs.voidps.type.Tile

@ScriptDescription(
    name = "Example Boss Fighter",
    version = "1.0.0",
    author = "Example",
    description = "A combat template: fights the NPC you name at the spot you start on, with an ability rotation, " +
        "food, potions, prayers, mechanics, looting, death recovery and optional War's Retreat restocks.",
    category = ScriptCategory.COMBAT,
)
class ExampleBossFighter : Script(), ConfigurableScript, ComposePanel {

    private val settings = BossFighterSettings()

    private val gate: ActionBarGate = ActionBarGate({ targeting.engaged }) { log(it) }
    private val targeting: Targeting = Targeting(settings, gate) { log(it) }
    private val rotation = RotationRunner(gate) { settings.debug.value }
    private val upkeep = Upkeep(settings, gate, targeting) { log(it) }
    private val mechanics = Mechanics(exampleMechanics(settings, targeting, gate))
    private val rules = necromancyRules(settings, gate)
    private val loot = Loot()
    private val trip = WarsRetreatTrip(portalName = null)
    private lateinit var prayers: Prayers
    private var fightTile = Tile(0, 0, 0)

    private var currentStage = ""
    private var status = "Starting"
    private var rule = "-"
    private var kills = 0
    private var deaths = 0
    private var prepared = false
    private var restockPending = false
    private var deathCounted = false
    private var reclaimed = false
    private val startedAt = System.currentTimeMillis()

    private class Stage(val name: String, val active: () -> Boolean, val pass: suspend () -> Unit)

    private val stages = listOf(
        Stage("Death's Office", { inDeathsOffice }) { recoverFromDeath() },
        Stage("Limit reached", { limitReached() && targeting.locked == null && !loot.pending }) { finish("Limit reached") },
        Stage("Looting", { loot.pending }) { loot.collect(this) },
        Stage("Restocking", { restockPending && !WarsRetreat.isHere }) { teleportToWarsRetreat() },
        Stage("Out of supplies", { WarsRetreat.isHere && !settings.useWarsRetreat.value }) { finish("Arrived at War's Retreat with restocking off") },
        Stage("War's Retreat", { WarsRetreat.isHere && !prepared }) { prepare() },
        Stage("Fighting", { targeting.locked != null || atFight() }) { fight() },
        Stage("Travelling", { true }) { travel() },
    )

    private val readout by live(emptyList<Pair<String, String>>()) { readoutRows() }

    override fun onStart() {
        fightTile = parseTile(settings.fightTile.value) ?: localPlayer.tile
        prayers = Prayers(settings, gate, exampleThreats(settings, targeting))
        if (settings.targets.value.isBlank()) log("Set Targets to the NPC names or ids to fight")
        log("Fighting ${settings.targets.value} at ${fightTile.x}, ${fightTile.y}, ${fightTile.level}")
        prayers.missingPrayers.takeIf { it.isNotEmpty() }?.let { log("Not on an action bar: ${it.joinToString()}") }
    }

    override suspend fun loop() {
        if (!isLoggedIn()) return delay(2400, 700)
        if (!WarsRetreat.isHere) prepared = false
        if (!inDeathsOffice) {
            deathCounted = false
            reclaimed = false
        }
        val stage = stages.first { it.active() }
        if (stage.name != currentStage) {
            log("Now: ${stage.name}")
            currentStage = stage.name
            status = stage.name
        }
        stage.pass()
    }

    private suspend fun fight() {
        gate.update()
        val kill = targeting.refresh()
        if (kill != null) return onKill(kill)
        targeting.acquire()?.let { target ->
            rule = rotation.choose(target, rules).name
            log("Target: ${target.name} (${target.maxHealth} life, pack of ${target.packSize}) - $rule")
        }
        if (upkeep.urgent()) return
        prayers.update(fighting = targeting.ticksSinceFight <= PRAYER_GRACE_TICKS)
        upkeep.update()
        if (mechanics.update(this)) return
        targeting.engage()
        rotation.execute()
        status = targeting.locked?.let { "Fighting ${it.name}" } ?: "Waiting for a target"
        if (targeting.locked == null) awaitServerTick()
    }

    private fun onKill(kill: Kill) {
        kills++
        log("Kill $kills: ${kill.target.name} in ${formatDuration(kill.ticks * TICK_MILLIS)}")
        if (settings.loot.value) loot.start(kill.tile)
        if (settings.restockEveryKill.value && settings.useWarsRetreat.value) restockPending = true
    }

    private suspend fun prepare() {
        endFight()
        restockPending = false
        trip.loadPreset = settings.loadPreset.value
        trip.prayAtAltar = settings.prayAtAltar.value
        trip.useAdrenalineCrystal = settings.adrenalineCrystal.value
        trip.summonConjures = settings.summonConjures.value
        trip.waitForFullHealth = settings.waitForFullHealth.value
        trip.bankPin = settings.bankPin.value.trim().takeIf(BANK_PIN::matches)
        if (runWarsRetreatTrip(trip)) prepared = true
        else delay(900, 400)
        status = trip.lastAction.ifEmpty { "War's Retreat" }
    }

    private suspend fun travel() {
        status = "Walking to the fight"
        val result = webWalk(fightTile)
        if (!result.isSuccess) {
            log("No route to the fight tile: ${result.status}")
            delay(1800, 600)
        }
    }

    private suspend fun teleportToWarsRetreat() {
        endFight()
        if (WarsRetreat.teleport()) delayUntil(gaussian(8500L, 1500L)) { WarsRetreat.isHere }
        else delay(1800, 600)
    }

    private suspend fun recoverFromDeath() {
        if (!deathCounted) {
            deathCounted = true
            deaths++
            log("Died ($deaths so far)")
            endFight()
        }
        if (!reclaimed) {
            status = "Reclaiming items"
            reclaimed = reclaimFromDeath()
            if (!reclaimed) delay(900, 300)
            return
        }
        status = "Leaving Death's Office"
        if (settings.useWarsRetreat.value && WarsRetreat.teleport()) delayUntil(gaussian(8500L, 1500L)) { !inDeathsOffice }
        else travel()
    }

    private fun finish(reason: String) {
        log("$reason after $kills kills and $deaths deaths - stopping")
        endFight()
        stop()
    }

    private fun endFight() {
        targeting.release()
        rotation.clear()
        mechanics.reset()
        gate.reset()
        loot.cancel()
        prayers.release()
    }

    private fun atFight(): Boolean =
        localPlayer.plane == fightTile.level && localPlayer.tile.distanceTo(fightTile) <= settings.fightRadius.value

    private fun limitReached(): Boolean {
        val killLimit = settings.stopAfterKills.value
        val deathLimit = settings.stopAfterDeaths.value
        return (killLimit > 0 && kills >= killLimit) || (deathLimit > 0 && deaths >= deathLimit)
    }

    private fun readoutRows() = listOf(
        "Status" to status,
        "Target" to (targeting.locked?.name ?: "-"),
        "Rotation" to (rotation.current?.name?.let { "$it ($rule)" } ?: "-"),
        "Last cast" to gate.lastLanded,
        "Mechanic" to mechanics.last,
        "Kills" to kills.toString(),
        "Deaths" to deaths.toString(),
        "Runtime" to formatDuration(System.currentTimeMillis() - startedAt),
    )

    @Composable
    override fun Panel() = Readout(readout)

    override fun onStop() {
        if (::prayers.isInitialized) prayers.release()
    }

    private fun parseTile(text: String): Tile? {
        val parts = text.split(',').mapNotNull { it.trim().toIntOrNull() }
        return if (parts.size == 3) Tile(parts[0], parts[1], parts[2]) else null
    }

    private fun formatDuration(millis: Long): String {
        val seconds = millis / 1000
        return "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    }

    private companion object {
        const val PRAYER_GRACE_TICKS = 10
        const val TICK_MILLIS = 600L
        val BANK_PIN = Regex("[0-9]{4}")
    }
}
