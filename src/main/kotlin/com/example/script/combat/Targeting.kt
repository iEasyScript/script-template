package com.example.script.combat

import com.projectx.game.nxt.entity.npc.NPC
import com.projectx.script.api.ServerTick
import com.projectx.script.api.allNpcsWithinRange
import com.projectx.script.api.localPlayer
import com.projectx.util.gaussian
import world.gregs.voidps.type.Tile

class Target(val index: Int, val name: String, val maxHealth: Int, val packSize: Int, val lockedAtTick: Long)

class Kill(val target: Target, val tile: Tile, val ticks: Long)

class Targeting(
    private val settings: BossFighterSettings,
    private val gate: ActionBarGate,
    private val log: (String) -> Unit,
) {
    var locked: Target? = null
        private set

    var npc: NPC? = null
        private set

    private var lastTile: Tile? = null
    private var lastHealth = 0
    private var lostSinceTick = NONE
    private var nextAttackTick = NONE
    private var attacked = false
    private var releasedAtTick = NONE

    private val now: Long get() = ServerTick.count

    val engaged: Boolean get() = npc?.let { localPlayer.interactingWith(it) } == true

    val ticksSinceFight: Long get() = if (locked != null) 0 else now - releasedAtTick

    fun refresh(): Kill? {
        val target = locked ?: return null
        val seen = allNpcsWithinRange(settings.searchRange.value + LOST_SLACK) { it.serverIndex == target.index && wanted(it) }.firstOrNull()
        if (seen != null && seen.currentHealth > 0) {
            npc = seen
            lastTile = seen.tile
            lastHealth = seen.currentHealth
            return null
        }
        val tile = lastTile
        val died = seen != null || lastHealth * KILLED_BELOW_FRACTION <= target.maxHealth
        release()
        if (!died || tile == null) {
            log("Lost ${target.name}")
            return null
        }
        return Kill(target, tile, now - target.lockedAtTick)
    }

    fun acquire(): Target? {
        if (locked != null) return null
        val candidates = allNpcsWithinRange(settings.searchRange.value) { wanted(it) && it.currentHealth > 0 }
        val chosen = candidates.firstOrNull() ?: return null
        val pack = candidates.count { it.distanceTo(chosen.centerX, chosen.centerY) <= PACK_RADIUS }
        val target = Target(chosen.serverIndex, chosen.name(), chosen.maxHealth, pack, now)
        locked = target
        npc = chosen
        lastTile = chosen.tile
        lastHealth = chosen.currentHealth
        attacked = false
        lostSinceTick = NONE
        return target
    }

    fun engage() {
        val target = npc ?: return
        if (localPlayer.interactingWith(target)) {
            attacked = true
            lostSinceTick = NONE
            return
        }
        if (lostSinceTick == NONE) lostSinceTick = now
        val lostLongEnough = now - lostSinceTick >= settings.reengageTicks.value
        if ((attacked && !lostLongEnough) || now < nextAttackTick) return
        if (!gate.claim { target.interact("Attack") }) return
        attacked = true
        nextAttackTick = now + gaussian(ATTACK_RETRY_TICKS, ATTACK_RETRY_VARIANCE).coerceAtLeast(MIN_ATTACK_RETRY_TICKS)
    }

    fun release() {
        if (locked != null) releasedAtTick = now
        locked = null
        npc = null
        lastTile = null
        lastHealth = 0
    }

    private fun wanted(npc: NPC): Boolean {
        val name = npc.name()
        return settings.targets.value.split(',').map { it.trim() }.any { entry ->
            entry.isNotEmpty() && (entry.toIntOrNull()?.let { it == npc.id } ?: name.equals(entry, ignoreCase = true))
        }
    }

    private companion object {
        const val NONE = Long.MIN_VALUE / 2
        const val LOST_SLACK = 10
        const val KILLED_BELOW_FRACTION = 10
        const val PACK_RADIUS = 4.0
        const val ATTACK_RETRY_TICKS = 4
        const val ATTACK_RETRY_VARIANCE = 1
        const val MIN_ATTACK_RETRY_TICKS = 3
    }
}
