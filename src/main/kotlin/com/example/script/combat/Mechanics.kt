package com.example.script.combat

import com.projectx.game.nxt.entity.npc.NPC
import com.projectx.pathfinder.hasLineOfSight
import com.projectx.script.Script
import com.projectx.script.api.CombatStyle
import com.projectx.script.api.PrayerThreat
import com.projectx.script.api.ServerTick
import com.projectx.script.api.isStunned
import com.projectx.script.api.isTileBlocked
import com.projectx.script.api.localPlayer
import com.projectx.script.api.protectionPrayerFor
import com.projectx.script.api.surgeToward
import com.projectx.script.api.walkToTile
import com.projectx.util.gaussian
import org.projectx.core.game.combat.Effect
import java.util.function.BooleanSupplier
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

class Mechanic(
    val name: String,
    val cooldownTicks: Int,
    val trigger: () -> Boolean,
    val response: suspend Script.() -> Boolean,
)

class Mechanics(private val entries: List<Mechanic>) {
    private val lastFired = HashMap<String, Long>()

    var last = "-"
        private set

    suspend fun update(script: Script): Boolean {
        val now = ServerTick.count
        val mechanic = entries.firstOrNull { now - (lastFired[it.name] ?: NEVER) >= it.cooldownTicks && it.trigger() } ?: return false
        lastFired[mechanic.name] = now
        last = mechanic.name
        return mechanic.response(script)
    }

    fun reset() {
        lastFired.clear()
        last = "-"
    }

    private companion object {
        const val NEVER = Long.MIN_VALUE / 2
    }
}

// Your boss's mechanics go here, most urgent first. Replace the placeholder ids in the settings with the real ones.
fun exampleMechanics(settings: BossFighterSettings, targeting: Targeting, gate: ActionBarGate): List<Mechanic> = listOf(
    Mechanic("Stunned: Freedom", cooldownTicks = 2, trigger = { isStunned || Effect.STUNNED.active }) {
        gate.cast(Survival.FREEDOM)
    },
    Mechanic(
        "Target winds up: move away",
        cooldownTicks = 4,
        trigger = { settings.dodgeAnimation.value > 0 && targeting.npc?.animationId == settings.dodgeAnimation.value },
    ) {
        targeting.npc?.let { stepAwayFrom(it, settings.dodgeDistance.value, gate) } == true
    },
)

// Protection prayers the flicker switches to, used when "Flick protection prayers" is on.
fun exampleThreats(settings: BossFighterSettings, targeting: Targeting): List<PrayerThreat> = listOf(
    PrayerThreat.condition(
        "Target magic attack",
        protectionPrayerFor(CombatStyle.MAGIC),
        BooleanSupplier {
            val animation = settings.magicAttackAnimation.value
            animation > 0 && targeting.npc?.animationId == animation
        },
    ).priority(10).durationTicks(2),
)

private suspend fun Script.stepAwayFrom(npc: NPC, tiles: Int, gate: ActionBarGate): Boolean {
    val (x, y) = openTileAwayFrom(npc, tiles) ?: return false
    if (!gate.pressedThisTick && surgeToward(x, y)) {
        gate.markPressed()
        return true
    }
    if (!walkToTile(x, y)) return false
    delayUntil(gaussian(2400L, 500L), FAST_POLL_MILLIS) { max(abs(localPlayer.tileX - x), abs(localPlayer.tileY - y)) <= 1 }
    return true
}

// Straight away from the NPC first, then turned aside, then shorter. Open tiles in view win; null when every tile is blocked.
private fun openTileAwayFrom(npc: NPC, tiles: Int): Pair<Int, Int>? {
    val me = localPlayer
    val away = atan2(me.tileY - npc.centerY, me.tileX - npc.centerX)
    val open = (tiles downTo SHORTEST_STEP).flatMap { distance ->
        TURNS.map { turn ->
            val angle = away + Math.toRadians(turn)
            me.tileX + (cos(angle) * distance).roundToInt() to me.tileY + (sin(angle) * distance).roundToInt()
        }
    }.filter { (x, y) -> isTileBlocked(x, y, me.plane) == false }
    return open.firstOrNull { (x, y) -> hasLineOfSight(me.tileX, me.tileY, me.plane, 1, x, y, 1) } ?: open.firstOrNull()
}

private val TURNS = listOf(0.0, 30.0, -30.0, 60.0, -60.0, 90.0, -90.0)
private const val SHORTEST_STEP = 2
private const val FAST_POLL_MILLIS = 30
