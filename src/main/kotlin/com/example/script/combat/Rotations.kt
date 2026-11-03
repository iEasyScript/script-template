package com.example.script.combat

import com.projectx.script.api.RotationManager
import com.projectx.script.api.RotationStep
import com.projectx.script.api.conjuresUp
import com.projectx.script.api.maxResidualSouls
import org.projectx.core.game.combat.Effect
import java.util.function.BooleanSupplier

class Pick(val spell: Spell, val wanted: () -> Boolean = { true })

class Rotation(val name: String, val opener: List<RotationStep>, val sustain: List<Pick>)

class RotationRule(val name: String, val applies: (Target) -> Boolean, val rotation: Rotation)

class RotationRunner(private val gate: ActionBarGate, private val debug: () -> Boolean) {
    private val opener = RotationManager()

    var current: Rotation? = null
        private set

    fun choose(target: Target, rules: List<RotationRule>): RotationRule {
        val rule = rules.first { it.applies(target) }
        if (rule.rotation !== current) {
            current = rule.rotation
            opener.load(rule.rotation.opener)
        }
        return rule
    }

    fun execute(): Boolean {
        val rotation = current ?: return false
        if (gate.pressedThisTick) return false
        opener.debug = debug()
        if (!opener.isFinished) return opener.execute()
        val pick = rotation.sustain.firstOrNull { (it.spell.offGcd || gate.gcdReady) && it.wanted() && gate.ready(it.spell) }
        return pick != null && gate.cast(pick.spell)
    }

    fun clear() {
        current = null
        opener.unload()
    }
}

fun ActionBarGate.step(
    spell: Spell,
    waitTicks: Int = if (spell.offGcd) 1 else GCD_TICKS,
    orElse: Spell? = null,
    onlyIf: () -> Boolean = { true },
): RotationStep {
    val step = RotationStep.custom(spell.name) { cast(spell) }.onlyIf { onlyIf() && ready(spell) }.waitTicks(waitTicks)
    return if (orElse == null) step else step.otherwise(orElse.name, BooleanSupplier { cast(orElse) }, waitTicks)
}

object Necromancy {
    val TOUCH_OF_DEATH = Spell("Touch of Death")
    val SOUL_SAP = Spell("Soul Sap")
    val BASIC_ATTACK = Spell("Basic Attack")
    val FINGER_OF_DEATH = Spell("Finger of Death")
    val VOLLEY_OF_SOULS = Spell("Volley of Souls")
    val DEATH_SKULLS = Spell("Death Skulls")
    val SOUL_STRIKE = Spell("Soul Strike")
    val SPECTRAL_SCYTHE = Spell("Spectral Scythe")
    val BLOAT = Spell("Bloat")
    val COMMAND_SKELETON_WARRIOR = Spell("Command Skeleton Warrior")
    val COMMAND_VENGEFUL_GHOST = Spell("Command Vengeful Ghost")
    val LIVING_DEATH = Spell("Living Death", needsTarget = false, effect = Effect.LIVING_DEATH.type)
    val CONJURE_UNDEAD_ARMY = Spell("Conjure Undead Army", needsTarget = false, effect = Effect.SKELETON_WARRIOR.type)
    val DARKNESS = Spell("Darkness", offGcd = true, needsTarget = false, effect = Effect.DARKNESS.type)
}

// Another combat style: give it a Spell object and a rules function like these, then pass its rules to the script.
fun necromancyRules(settings: BossFighterSettings, gate: ActionBarGate): List<RotationRule> {
    val builders = listOf(
        Pick(Necromancy.COMMAND_SKELETON_WARRIOR) { Effect.SKELETON_WARRIOR.active },
        Pick(Necromancy.TOUCH_OF_DEATH),
        Pick(Necromancy.SOUL_SAP),
        Pick(Necromancy.BASIC_ATTACK),
    )

    val bigTarget = Rotation(
        name = "Necromancy: big target",
        opener = with(gate) {
            listOf(
                step(Necromancy.CONJURE_UNDEAD_ARMY, onlyIf = { !conjuresUp }),
                step(Necromancy.DARKNESS, onlyIf = { Effect.DARKNESS.notActive }),
                step(Necromancy.SOUL_SAP),
                step(Necromancy.COMMAND_VENGEFUL_GHOST),
                step(Necromancy.TOUCH_OF_DEATH),
                step(Necromancy.LIVING_DEATH),
                step(Necromancy.FINGER_OF_DEATH, orElse = Necromancy.TOUCH_OF_DEATH),
                step(Necromancy.DEATH_SKULLS),
            )
        },
        sustain = listOf(
            Pick(Necromancy.DARKNESS) { Effect.DARKNESS.notActive },
            Pick(Necromancy.LIVING_DEATH),
            Pick(Necromancy.DEATH_SKULLS),
            Pick(Necromancy.VOLLEY_OF_SOULS) { Effect.RESIDUAL_SOUL.stacks >= maxResidualSouls },
            Pick(Necromancy.FINGER_OF_DEATH) { Effect.NECROSIS.stacks >= FINGER_NECROSIS },
        ) + builders,
    )

    val aoePack = Rotation(
        name = "Necromancy: AoE pack",
        opener = with(gate) { listOf(step(Necromancy.DEATH_SKULLS), step(Necromancy.SPECTRAL_SCYTHE)) },
        sustain = listOf(
            Pick(Necromancy.DEATH_SKULLS),
            Pick(Necromancy.VOLLEY_OF_SOULS) { Effect.RESIDUAL_SOUL.stacks >= AOE_VOLLEY_SOULS },
            Pick(Necromancy.SPECTRAL_SCYTHE),
            Pick(Necromancy.BLOAT) { Effect.BLOAT.notActiveOnOpponent },
            Pick(Necromancy.SOUL_STRIKE),
        ) + builders,
    )

    val default = Rotation(
        name = "Necromancy: default",
        opener = emptyList(),
        sustain = listOf(Pick(Necromancy.FINGER_OF_DEATH) { Effect.NECROSIS.stacks >= FINGER_NECROSIS }) + builders,
    )

    return listOf(
        RotationRule("Big target", { it.maxHealth >= settings.bigTargetHealth.value }, bigTarget),
        RotationRule("AoE pack", { it.packSize >= settings.packSize.value }, aoePack),
        RotationRule("Default", { true }, default),
    )
}

private const val FINGER_NECROSIS = 6
private const val AOE_VOLLEY_SOULS = 3
