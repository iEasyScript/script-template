package com.example.script.combat

import com.projectx.script.BooleanConfigItem
import com.projectx.script.ConfigHolder
import com.projectx.script.ConfigSection
import com.projectx.script.EnumConfigItem
import com.projectx.script.IntConfigItem
import com.projectx.script.StringConfigItem
import com.projectx.script.api.Prayer

enum class OffensivePrayer(val prayer: Prayer?) {
    NONE(null),
    SORROW(Prayer.SORROW),
    RUINATION(Prayer.RUINATION),
    ECLIPSED_SOUL(Prayer.ECLIPSED_SOUL),
    TURMOIL(Prayer.TURMOIL),
    ANGUISH(Prayer.ANGUISH),
    TORMENT(Prayer.TORMENT),
    MALEVOLENCE(Prayer.MALEVOLENCE),
    DESOLATION(Prayer.DESOLATION),
    AFFLICTION(Prayer.AFFLICTION),
}

enum class IdlePrayer(val prayer: Prayer?) {
    NONE(null),
    SOUL_SPLIT(Prayer.SOUL_SPLIT),
    DEFLECT_MAGIC(Prayer.DEFLECT_MAGIC),
    DEFLECT_RANGED(Prayer.DEFLECT_RANGE),
    DEFLECT_MELEE(Prayer.DEFLECT_MELEE),
    DEFLECT_NECROMANCY(Prayer.DEFLECT_NECROMANCY),
    PROTECT_FROM_MAGIC(Prayer.PROTECT_MAGIC),
    PROTECT_FROM_MISSILES(Prayer.PROTECT_RANGED),
    PROTECT_FROM_MELEE(Prayer.PROTECT_MELEE),
    PROTECT_FROM_NECROMANCY(Prayer.PROTECT_NECROMANCY),
}

class BossFighterSettings : ConfigHolder {
    val fightSection = ConfigSection("Fight")
    val targets = StringConfigItem("Targets", "NPC names or ids to fight, separated by commas.", "")
    val searchRange = IntConfigItem("Search range", "How far from you to look for a target, in tiles.", 15, 1, 40)
    val fightTile = StringConfigItem("Fight tile", "x, y, plane to fight at. Blank uses the tile the script starts on.", "")
    val fightRadius = IntConfigItem("Fight radius", "How far from the fight tile still counts as being at the fight.", 12, 1, 40)
    val reengageTicks = IntConfigItem("Re-engage after (ticks)", "Attack the target again once you have not been fighting it for this long.", 3, 1, 20)
    val loot = BooleanConfigItem("Loot", "Pick up the drop after each kill.", true)
    val dodgeAnimation = IntConfigItem("Dodge animation", "Example mechanic: move away when the target plays this animation id. 0 turns it off.", 0, 0, 1_000_000)
    val dodgeDistance = IntConfigItem("Dodge distance", "Tiles to step away when Surge is not ready.", 5, 2, 10)

    val rotationSection = ConfigSection("Rotation")
    val bigTargetHealth = IntConfigItem("Big target life", "Targets with at least this much maximum life get the big-target rotation.", 50_000, 0, 10_000_000)
    val packSize = IntConfigItem("AoE pack size", "This many targets standing together get the AoE rotation.", 3, 2, 10)
    val debug = BooleanConfigItem("Debug logging", "Log every rotation step.", false)

    val healthSection = ConfigSection("Health and prayer")
    val eatBelow = IntConfigItem("Eat below (%)", "Eat food once health is this low.", 60, 0, 100)
    val brewBelow = IntConfigItem("Brew below (%)", "Sip a brew once health is this low.", 45, 0, 100)
    val fastDrop = IntConfigItem("Eat on a drop of (%)", "Eat when health falls this much within three ticks. 0 turns it off.", 30, 0, 100)
    val excaliburBelow = IntConfigItem("Excalibur below (%)", "Use Enhanced Excalibur once health is this low.", 70, 0, 100)
    val defensiveBelow = IntConfigItem("Defensives below (%)", "Use Devotion, Resonance, Debilitate, Reflect or Barricade once health is this low.", 35, 0, 100)
    val fleeBelow = IntConfigItem("Flee below (%)", "With no food left, teleport out once health is this low. 0 turns it off.", 25, 0, 100)
    val restoreBelow = IntConfigItem("Restore below (points)", "Sip a prayer restore once prayer points are this low.", 300, 0, 990)
    val elvenShardBelow = IntConfigItem("Elven shard below (points)", "Use the ancient elven ritual shard once prayer points are this low.", 600, 0, 990)
    val criticalPrayer = IntConfigItem("Critical prayer (%)", "With no restores left, teleport out once prayer is this low.", 10, 0, 100)
    val offensivePrayer = EnumConfigItem("Offensive prayer", "Kept on while fighting.", OffensivePrayer.entries.toTypedArray(), OffensivePrayer.SORROW)
    val flickProtection = BooleanConfigItem("Flick protection prayers", "Switch protection prayers on the threats listed in Mechanics.kt.", false)
    val idlePrayer = EnumConfigItem("Prayer between threats", "What the flicker keeps up while nothing threatens.", IdlePrayer.entries.toTypedArray(), IdlePrayer.SOUL_SPLIT)
    val magicAttackAnimation = IntConfigItem("Magic attack animation", "Example threat: pray against magic when the target plays this animation id. 0 turns it off.", 0, 0, 1_000_000)

    val suppliesSection = ConfigSection("Supplies")
    val keepOverload = BooleanConfigItem("Keep an overload up", "Drink an overload whenever it runs out.", true)
    val adrenalinePotionBelow = IntConfigItem("Adrenaline potion below (%)", "On a big target, drink an adrenaline potion below this adrenaline. 0 turns it off.", 50, 0, 100)
    val teleportWhenOut = BooleanConfigItem("Teleport when out", "Teleport to War's Retreat when there is nothing left to eat or drink at the thresholds.", true)

    val warsRetreatSection = ConfigSection("War's Retreat")
    val useWarsRetreat = BooleanConfigItem("Restock at War's Retreat", "Prepare at War's Retreat whenever you arrive there. Off stops the script there instead.", true)
    val loadPreset = BooleanConfigItem("Load last preset", "Load the last bank preset from the chest.", true)
    val prayAtAltar = BooleanConfigItem("Pray at the altar", "Restore prayer at the Altar of War.", true)
    val adrenalineCrystal = BooleanConfigItem("Adrenaline crystal", "Fill adrenaline at the crystal before leaving.", true)
    val summonConjures = BooleanConfigItem("Summon conjures", "Raise the undead army before leaving.", false)
    val waitForFullHealth = BooleanConfigItem("Wait for full health", "Wait at War's Retreat until health is full.", true)
    val restockEveryKill = BooleanConfigItem("Restock after every kill", "Teleport to War's Retreat after each kill, as for a boss.", false)
    val bankPin = StringConfigItem("Bank PIN", "Your four-digit bank PIN, typed if the bank asks for it.", "")

    val limitsSection = ConfigSection("Limits")
    val stopAfterKills = IntConfigItem("Stop after kills", "0 keeps going.", 0, 0, 100_000)
    val stopAfterDeaths = IntConfigItem("Stop after deaths", "0 keeps going.", 0, 0, 1_000)
}
