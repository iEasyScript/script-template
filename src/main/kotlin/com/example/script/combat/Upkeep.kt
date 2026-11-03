package com.example.script.combat

import com.projectx.script.api.BuffRequest
import com.projectx.script.api.CombatSupplies
import com.projectx.script.api.Prayer
import com.projectx.script.api.PrayerFlicker
import com.projectx.script.api.PrayerThreat
import com.projectx.script.api.ServerTick
import com.projectx.script.api.Threshold
import com.projectx.script.api.WarsRetreat
import com.projectx.script.api.actionBarName
import com.projectx.script.api.adrenaline
import com.projectx.script.api.castAbility
import com.projectx.script.api.drinkAdrenPot
import com.projectx.script.api.eatFood
import com.projectx.script.api.effectNamed
import com.projectx.script.api.foodInBackpack
import com.projectx.script.api.healthPercent
import com.projectx.script.api.inventory
import com.projectx.script.api.isOnActionBar
import com.projectx.script.api.isOverloaded
import org.projectx.core.game.combat.Effect
import java.util.function.BooleanSupplier

object Survival {
    val FREEDOM = Spell("Freedom", offGcd = true, needsTarget = false)
    val DEVOTION = Spell("Devotion", offGcd = true, needsTarget = false, effect = Effect.DEVOTION.type)
    val RESONANCE = Spell("Resonance", offGcd = true, needsTarget = false, effect = Effect.RESONANCE.type)
    val DEBILITATE = Spell("Debilitate", offGcd = true)
    val REFLECT = Spell("Reflect", offGcd = true, needsTarget = false, effect = Effect.REFLECT.type)
    val BARRICADE = Spell("Barricade", offGcd = true, needsTarget = false, effect = Effect.BARRICADE.type)
}

class Upkeep(
    private val settings: BossFighterSettings,
    private val gate: ActionBarGate,
    private val targeting: Targeting,
    private val log: (String) -> Unit,
) {
    val supplies = CombatSupplies()

    private val defensives = listOf(
        Pick(Survival.DEVOTION),
        Pick(Survival.RESONANCE),
        Pick(Survival.DEBILITATE),
        Pick(Survival.REFLECT),
        Pick(Survival.BARRICADE) { adrenaline >= FULL_ADRENALINE },
    )

    private val elderOverload by lazy { effectNamed("Elder overload") }

    private val healthSamples = ArrayDeque<Double>()
    private var sampledTick = NEVER
    private var lastFastEatTick = NEVER
    private var lastFleeTick = NEVER
    private var lastAdrenalinePotionTick = NEVER

    private val now: Long get() = ServerTick.count

    init {
        supplies.keepUp(
            listOf(
                BuffRequest(
                    name = "Overload",
                    effect = Effect.OVERLOADED.type,
                    apply = BooleanSupplier { inventory.clickItem(OVERLOAD, 1) },
                    canApply = BooleanSupplier {
                        settings.keepOverload.value && !overloaded() && inventory.any { OVERLOAD.matches(it.name) }
                    },
                ),
            ),
        )
    }

    fun urgent(): Boolean {
        sampleHealth()
        return flee() || defend() || eatOnFastDrop()
    }

    fun update() {
        supplies.food = Threshold.percent(settings.eatBelow.value)
        supplies.jellyfish = Threshold.percent(settings.eatBelow.value)
        supplies.healingPotion = Threshold.percent(settings.brewBelow.value)
        supplies.excalibur = Threshold.percent(settings.excaliburBelow.value)
        supplies.prayerPotion = Threshold.fixed(settings.restoreBelow.value)
        supplies.elvenShard = Threshold.fixed(settings.elvenShardBelow.value)
        supplies.criticalPrayer = Threshold.percent(settings.criticalPrayer.value)
        supplies.emergencyTeleport = if (settings.teleportWhenOut.value) WarsRetreat.TELEPORT else null
        supplies.debug = settings.debug.value
        supplies.update()
        drinkAdrenalinePotion()
    }

    private fun flee(): Boolean {
        val below = settings.fleeBelow.value
        if (below <= 0 || healthPercent > below || foodInBackpack > 0 || now - lastFleeTick < FLEE_RETRY_TICKS) return false
        if (!gate.claim { WarsRetreat.teleport() }) return false
        lastFleeTick = now
        log("Out of food at ${healthPercent.toInt()}% health - teleporting out")
        return true
    }

    private fun defend(): Boolean {
        if (healthPercent > settings.defensiveBelow.value || defensiveUp()) return false
        val pick = defensives.firstOrNull { it.wanted() && gate.ready(it.spell) } ?: return false
        if (!gate.cast(pick.spell)) return false
        log("Low health - ${pick.spell.name}")
        return true
    }

    private fun eatOnFastDrop(): Boolean {
        val drop = settings.fastDrop.value
        if (drop <= 0 || healthSamples.size <= TREND_TICKS || now - lastFastEatTick < FAST_EAT_RETRY_TICKS) return false
        if (healthSamples.first() - healthSamples.last() < drop || healthPercent >= FULL_HEALTH) return false
        if (!gate.claim { eatFood() }) return false
        lastFastEatTick = now
        return true
    }

    private fun drinkAdrenalinePotion() {
        val below = settings.adrenalinePotionBelow.value
        val target = targeting.locked ?: return
        if (below <= 0 || adrenaline >= below || !targeting.engaged || target.maxHealth < settings.bigTargetHealth.value) return
        if (now - lastAdrenalinePotionTick < ADRENALINE_RETRY_TICKS || !drinkAdrenPot()) return
        lastAdrenalinePotionTick = now
        supplies.holdDrinks(1)
    }

    private fun sampleHealth() {
        if (now == sampledTick) return
        sampledTick = now
        healthSamples.addLast(healthPercent)
        while (healthSamples.size > TREND_TICKS + 1) healthSamples.removeFirst()
    }

    private fun defensiveUp(): Boolean =
        Effect.DEVOTION.active || Effect.RESONANCE.active || Effect.REFLECT.active || Effect.BARRICADE.active ||
            Effect.DEBILITATE.activeOnOpponent

    private fun overloaded(): Boolean = isOverloaded || elderOverload?.active() == true

    private companion object {
        const val NEVER = Long.MIN_VALUE / 2
        const val FULL_ADRENALINE = 100.0
        const val FULL_HEALTH = 100.0
        const val TREND_TICKS = 3
        const val FAST_EAT_RETRY_TICKS = 3
        const val FLEE_RETRY_TICKS = 10
        const val ADRENALINE_RETRY_TICKS = 4
        val OVERLOAD = Regex(".*overload.*", RegexOption.IGNORE_CASE)
    }
}

class Prayers(
    private val settings: BossFighterSettings,
    private val gate: ActionBarGate,
    private val threats: List<PrayerThreat>,
) {
    private var flicking = settings.flickProtection.value
    private var flicker = build()
    private var lastOffensiveTick = Long.MIN_VALUE / 2

    val missingPrayers: List<String>
        get() = (flicker.prayers + listOfNotNull(settings.offensivePrayer.value.prayer))
            .map { actionBarName(it) }
            .filterNot { isOnActionBar(it) }

    fun update(fighting: Boolean) {
        if (!fighting) {
            release()
            return
        }
        if (flicker.defaultPrayer != settings.idlePrayer.value.prayer || flicking != settings.flickProtection.value) {
            flicking = settings.flickProtection.value
            flicker = build()
        }
        gate.claim { flicker.update() }
        val offensive = settings.offensivePrayer.value.prayer ?: return
        if (!offensive.active) toggle(offensive)
    }

    fun release() {
        gate.claim { flicker.deactivate() }
        val offensive = settings.offensivePrayer.value.prayer ?: return
        if (offensive.active) toggle(offensive)
    }

    private fun toggle(prayer: Prayer) {
        if (ServerTick.count - lastOffensiveTick < TOGGLE_RETRY_TICKS) return
        if (gate.claim { castAbility(actionBarName(prayer)) }) lastOffensiveTick = ServerTick.count
    }

    private fun build() = PrayerFlicker(settings.idlePrayer.value.prayer, if (flicking) threats else emptyList())

    private companion object {
        const val TOGGLE_RETRY_TICKS = 4
    }
}
