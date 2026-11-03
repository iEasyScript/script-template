package com.example.script.combat

import com.projectx.script.api.ServerTick
import com.projectx.script.api.abilityOnCooldown
import com.projectx.script.api.abilityUsable
import com.projectx.script.api.adrenaline
import com.projectx.script.api.castAbility
import com.projectx.util.gaussian
import org.projectx.core.game.combat.Effect
import org.projectx.core.game.combat.EffectType

const val GCD_TICKS = 3

class Spell(
    val name: String,
    val offGcd: Boolean = false,
    val needsTarget: Boolean = true,
    val effect: EffectType? = null,
)

class ActionBarGate(
    private val hasLiveTarget: () -> Boolean,
    private val log: (String) -> Unit,
) {
    private class Press(
        val spell: Spell,
        val tick: Long,
        val adrenaline: Double,
        val necrosis: Int,
        val souls: Int,
        val effectWasUp: Boolean,
    )

    private val pending = HashMap<String, Press>()
    private val misses = HashMap<String, Int>()
    private val backedOffUntil = HashMap<String, Long>()
    private var lastPressTick = NEVER
    private var lastGcdTick = NEVER

    var lastLanded = "-"
        private set

    private val now: Long get() = ServerTick.count

    val pressedThisTick: Boolean get() = lastPressTick == now

    val gcdReady: Boolean get() = now - lastGcdTick >= GCD_TICKS

    fun ready(spell: Spell): Boolean =
        spell.name !in pending &&
            now >= (backedOffUntil[spell.name] ?: NEVER) &&
            (!spell.needsTarget || hasLiveTarget()) &&
            abilityUsable(spell.name)

    fun cast(spell: Spell): Boolean {
        if (pressedThisTick || !ready(spell) || !castAbility(spell.name)) return false
        pending[spell.name] = Press(
            spell, now, adrenaline, Effect.NECROSIS.stacks, Effect.RESIDUAL_SOUL.stacks, spell.effect?.active() == true,
        )
        lastPressTick = now
        if (!spell.offGcd) lastGcdTick = now
        return true
    }

    fun claim(press: () -> Boolean): Boolean {
        if (pressedThisTick || !press()) return false
        lastPressTick = now
        return true
    }

    fun markPressed() {
        lastPressTick = now
    }

    fun update() {
        val iterator = pending.values.iterator()
        while (iterator.hasNext()) {
            val press = iterator.next()
            val name = press.spell.name
            if (landed(press)) {
                iterator.remove()
                misses.remove(name)
                lastLanded = name
                continue
            }
            if (now - press.tick < OUTCOME_TICKS) continue
            iterator.remove()
            val missed = (misses[name] ?: 0) + 1
            if (missed < MISSES_BEFORE_BACKOFF) {
                misses[name] = missed
                continue
            }
            misses.remove(name)
            val ticks = gaussian(BACKOFF_TICKS, BACKOFF_VARIANCE).coerceAtLeast(MIN_BACKOFF_TICKS)
            backedOffUntil[name] = now + ticks
            log("$name: pressed twice with no outcome, leaving it for $ticks ticks")
        }
    }

    fun reset() {
        pending.clear()
        misses.clear()
        backedOffUntil.clear()
    }

    private fun landed(press: Press): Boolean =
        abilityOnCooldown(press.spell.name) ||
            adrenaline != press.adrenaline ||
            Effect.NECROSIS.stacks != press.necrosis ||
            Effect.RESIDUAL_SOUL.stacks != press.souls ||
            (!press.effectWasUp && press.spell.effect?.active() == true)

    private companion object {
        const val NEVER = Long.MIN_VALUE / 2
        const val OUTCOME_TICKS = 3
        const val MISSES_BEFORE_BACKOFF = 2
        const val BACKOFF_TICKS = 8
        const val BACKOFF_VARIANCE = 2
        const val MIN_BACKOFF_TICKS = 4
    }
}
