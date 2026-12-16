package com.example.script.navigation

import com.projectx.script.Script
import com.projectx.script.api.Area
import com.projectx.script.api.BankLocation
import com.projectx.script.api.bankOpen
import com.projectx.script.api.findClosestObject
import com.projectx.script.api.findWebPath
import com.projectx.script.api.findWebPathToArea
import com.projectx.script.api.localPlayer
import com.projectx.script.api.webWalk
import com.projectx.script.api.webWalkToArea
import com.projectx.script.api.webWalkToObject
import com.projectx.util.gaussian
import com.projectx.webwalker.WebWalkResult
import world.gregs.voidps.type.Tile
import kotlin.math.abs
import kotlin.math.max

/** The places the navigator can go. Each entry is a [Goal], so adding a place never touches the script's loop. */
enum class Destination(private val label: String, val goal: Goal) {
    GRAND_EXCHANGE("Grand Exchange", Goal.InArea(Area.Rectangular(3160, 3478, 3170, 3500, 0))),
    VARROCK_WEST_BANK("Varrock West bank booth", Goal.UseObject(BankLocation.VARROCK_WEST.area, "Bank booth", "Bank") { bankOpen }),
    DRAYNOR_VILLAGE("Draynor Village", Goal.ToTile(Tile.of(3103, 3259, 0), arriveDistance = 3)),
    FALADOR_PARK("Falador park", Goal.InArea(Area.Rectangular(2985, 3374, 3000, 3388, 0))),
    BURTHORPE("Burthorpe", Goal.ToTile(Tile.of(2898, 3540, 0))),
    NEAREST_BANK("Nearest bank", Goal.NearestBank),
    ;

    override fun toString() = label
}

/** Where to go and how to know you are there. `plan` asks for a route without moving; `travel` walks it. */
sealed interface Goal {
    fun reached(): Boolean

    suspend fun plan(script: Script): WebWalkResult

    suspend fun travel(script: Script): WebWalkResult

    /** Stand within [arriveDistance] tiles of [tile]; 0 means on it. */
    class ToTile(private val tile: Tile, private val arriveDistance: Int = 2) : Goal {
        override fun reached(): Boolean {
            val here = localPlayer.tile
            return here.plane == tile.plane && max(abs(here.x - tile.x), abs(here.y - tile.y)) <= arriveDistance
        }

        override suspend fun plan(script: Script) = script.findWebPath(tile, arriveDistance)

        override suspend fun travel(script: Script) = script.webWalk(tile, arriveDistance)
    }

    /** Stand anywhere in [area]. The route ends on whichever of its tiles is quickest to reach. */
    class InArea(private val area: Area) : Goal {
        override fun reached() = area.contains(localPlayer.tile)

        override suspend fun plan(script: Script) = script.findWebPathToArea(area)

        override suspend fun travel(script: Script) = script.webWalkToArea(area)
    }

    /**
     * Use an object in [area]: walk into the area, then to a tile the nearest [objectName] can be used from, so a shut
     * door or a counter between you and it is part of the route. [done] is the game state that proves it worked.
     */
    class UseObject(
        private val area: Area,
        private val objectName: String,
        private val option: String,
        private val done: () -> Boolean,
    ) : Goal {
        override fun reached() = done()

        override suspend fun plan(script: Script) = script.findWebPathToArea(area)

        override suspend fun travel(script: Script): WebWalkResult {
            val target = findClosestObject(objectName, range = 20)
                ?: return script.webWalkToArea(area)
            val walk = script.webWalkToObject(target)
            if (walk.isSuccess && target.interact(option)) {
                script.delayUntil(gaussian(3000L, 250_000L)) { done() }
            }
            script.delay(320, 140)
            return walk
        }
    }

    /**
     * The bank with the shortest planned route. Planning is cheap, so it compares real routes, doors, stairs and
     * teleports included, for the few banks nearest in a straight line.
     */
    data object NearestBank : Goal {
        private var chosen: BankLocation? = null

        override fun reached() = chosen?.area?.contains(localPlayer.tile) == true

        override suspend fun plan(script: Script): WebWalkResult {
            val here = localPlayer.tile
            val candidates = BankLocation.entries
                .sortedBy { bank -> bank.area.centreTile()?.let { here.getDistance(it) } ?: Int.MAX_VALUE }
                .take(CANDIDATES)
            var best: BankLocation? = null
            var bestRoute: WebWalkResult? = null
            var lastFailure: WebWalkResult? = null
            for (bank in candidates) {
                val route = script.findWebPathToArea(bank.area)
                val steps = route.path?.size
                if (!route.isSuccess || steps == null) {
                    lastFailure = route
                    continue
                }
                if (steps < (bestRoute?.path?.size ?: Int.MAX_VALUE)) {
                    best = bank
                    bestRoute = route
                }
            }
            chosen = best
            return bestRoute ?: lastFailure ?: script.findWebPathToArea(BankLocation.entries.first().area)
        }

        override suspend fun travel(script: Script): WebWalkResult {
            val bank = chosen ?: return plan(script)
            return script.webWalkToArea(bank.area)
        }

        override fun toString() = chosen?.name ?: "nearest bank"

        private const val CANDIDATES = 4
    }
}
