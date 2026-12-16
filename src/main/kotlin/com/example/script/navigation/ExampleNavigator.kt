package com.example.script.navigation

import com.projectx.script.BooleanConfigItem
import com.projectx.script.ConfigurableScript
import com.projectx.script.EnumConfigItem
import com.projectx.script.Script
import com.projectx.script.ScriptDescription
import com.projectx.script.api.localPlayer
import com.projectx.script.api.stopWithProblem
import com.projectx.script.api.walkingDistanceTo
import com.projectx.ui.backend.dsl.ImGuiDsl
import com.projectx.ui.backend.dsl.scopes.section
import com.projectx.ui.backend.dsl.scopes.text
import com.projectx.ui.backend.dsl.utils.ImGuiColors
import com.projectx.webwalker.WebPath
import com.projectx.webwalker.WebWalkResult
import com.projectx.webwalker.WebWalkStatus
import com.projectx.webwalker.WebWalker
import world.gregs.voidps.type.Tile

@ScriptDescription(
    name = "Example Navigator",
    version = "1.0.0",
    author = "Your Name",
    description = "Plans, draws and walks a web walker route to the place you pick, and handles every way a walk can end.",
)
class ExampleNavigator : Script(), ConfigurableScript {

    private val destination = EnumConfigItem(
        "Destination", "Where to go.", Destination.entries.toTypedArray(), Destination.GRAND_EXCHANGE,
    )
    private val previewOnly = BooleanConfigItem("Preview only", "Plan the route and draw it without walking.", false)
    private val teleports = BooleanConfigItem("Teleports", "Let routes start with a lodestone, a spell or the Passage of the Abyss.", true)
    private val teleportItems = BooleanConfigItem("Teleport items", "Let routes spend teleport items and their charges.", false)
    private val surgeAndDive = BooleanConfigItem("Surge and Dive", "Surge and Dive along straight stretches of the route.", true)

    private var status = "Starting"
    private var planned: Destination? = null
    private var route: WebPath? = null
    private var routeTiles: List<Tile> = emptyList()
    private var lastResult: WebWalkResult? = null
    private var tilesAway = -1
    private var plane = 0
    private var failures = 0

    override suspend fun loop() {
        applyRouteOptions()
        plane = localPlayer.plane
        val target = destination.value
        if (target != planned) {
            planned = target
            route = null
            failures = 0
        }
        if (target.goal.reached()) {
            status = "At $target"
            route = null
            delay(1200, 400)
            return
        }
        if (route == null && !planRoute(target)) return
        if (previewOnly.value) {
            status = "Previewing the route to $target"
            measureFinalStretch()
            delay(900, 300)
            return
        }
        status = "Walking to $target"
        handle(target, target.goal.travel(this))
    }

    // These are global: every web walk from any script routes with them until they change.
    private fun applyRouteOptions() {
        WebWalker.options.teleports = teleports.value
        WebWalker.useItemTeleports = teleportItems.value
        WebWalker.useMovementAbilities = surgeAndDive.value
    }

    private suspend fun planRoute(target: Destination): Boolean {
        status = "Planning a route to $target"
        val plan = target.goal.plan(this)
        lastResult = plan
        if (!plan.isSuccess) {
            handle(target, plan)
            return false
        }
        route = plan.path
        routeTiles = plan.path?.tiles.orEmpty()
        return true
    }

    private suspend fun handle(target: Destination, result: WebWalkResult) {
        lastResult = result
        when {
            result.isSuccess -> failures = 0
            result.plannerUnavailable -> stopWithProblem("Start the game from the Project X launcher: it runs the route planner")
            result.status == WebWalkStatus.STOPPED -> Unit
            result.status == WebWalkStatus.NOT_IN_WORLD -> stopWithProblem("Leave the instance first; routes only cover the open world")
            result.status == WebWalkStatus.NO_PATH -> stopWithProblem("No route to $target for this account: ${result.message}")
            ++failures >= MAX_FAILURES -> stopWithProblem("Gave up on $target after $failures tries: $result")
            else -> {
                status = "Retrying after: $result"
                route = null
                delay(1800 * failures, 600)
            }
        }
    }

    // The planner works on the whole map; walkingDistanceTo reads the live scene around you, so it is the one to ask
    // "how far is it really from here", walls and shut doors included. -1 is out of range, -2 is unknown.
    private fun measureFinalStretch() {
        val end = routeTiles.lastOrNull() ?: return
        tilesAway = if (end.plane == plane) walkingDistanceTo(end.x, end.y, end.plane) else -2
    }

    override fun render() {
        val path = route
        ImGuiDsl.window("Example Navigator") {
            text("Status: $status")
            section("Route")
            if (path == null) {
                text("No route planned")
            } else {
                text("Steps: ${path.size}, links: ${path.linkCount}${if (path.changesPlane) ", changes floor" else ""}")
                lastResult?.lodestone?.let { text("Starts at the $it lodestone") }
                if (tilesAway >= 0) text("Walk from here to the end: $tilesAway tiles")
                for (i in 0..path.lastIndex) {
                    val link = path.linkAt(i) ?: continue
                    text("${i + 1}. ${link.kind}: ${link.action}")
                }
            }
            lastResult?.let { text("Last result: $it") }
        }
        if (path == null) return
        ImGuiDsl.backgroundDrawList {
            for (i in 0..path.lastIndex) {
                if (path.getPlane(i) != plane) continue
                val link = path.linkAt(i)
                if (link == null) {
                    tile(path.tile(i), ImGuiColors.GREEN)
                } else {
                    tile(path.tile(i), ImGuiColors.YELLOW)
                    textOnTile(path.tile(i), ImGuiColors.YELLOW, link.action)
                }
            }
        }
    }

    private companion object {
        const val MAX_FAILURES = 4
    }
}
