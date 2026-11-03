package com.example.script.combat

import com.projectx.script.Script
import com.projectx.script.api.ServerTick
import com.projectx.script.api.areaLootOpen
import com.projectx.script.api.awaitServerTick
import com.projectx.script.api.groundItems
import com.projectx.script.api.inventory
import com.projectx.script.api.localPlayer
import com.projectx.script.api.lootAllAreaLoot
import com.projectx.util.gaussian
import world.gregs.voidps.type.Tile

class Loot {
    private var tile: Tile? = null
    private var deadline = 0L

    val pending: Boolean get() = tile != null

    fun start(at: Tile) {
        tile = at
        deadline = ServerTick.count + LOOT_TICKS
    }

    fun cancel() {
        tile = null
    }

    suspend fun collect(script: Script) {
        val at = tile ?: return
        if (areaLootOpen) {
            if (lootAllAreaLoot()) script.delayUntil(gaussian(2400L, 500L)) { !areaLootOpen }
            script.delay(260, 90)
            cancel()
            return
        }
        if (ServerTick.count > deadline || inventory.isFull) {
            cancel()
            return
        }
        val pile = groundItems
            .filter { it.plane == at.level && it.tile.distanceTo(at) <= LOOT_RADIUS }
            .minByOrNull { it.tile.distanceTo(localPlayer.tile) }
        if (pile == null) {
            script.awaitServerTick()
            return
        }
        if (pile.interact("Take")) script.delayUntil(gaussian(3000L, 700L)) { areaLootOpen || pile !in groundItems }
        else script.delay(420, 150)
    }

    private companion object {
        const val LOOT_TICKS = 25
        const val LOOT_RADIUS = 6
    }
}
