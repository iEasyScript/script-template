package com.example.script.navigation;

import com.projectx.script.BooleanConfigItem;
import com.projectx.script.ConfigurableScript;
import com.projectx.script.EnumConfigItem;
import com.projectx.script.JavaScript;
import com.projectx.script.ScriptDescription;
import com.projectx.script.Wait;
import com.projectx.ui.backend.dsl.utils.ImGuiColors;
import com.projectx.webwalker.WebLink;
import com.projectx.webwalker.WebPath;
import com.projectx.webwalker.WebWalkResult;
import com.projectx.webwalker.WebWalkStatus;
import com.projectx.webwalker.WebWalker;

import static com.projectx.script.api.APIKt.getLocalPlayer;
import static com.projectx.script.api.StopGuardKt.stopWithProblem;
import static com.projectx.ui.backend.dsl.Overlay.*;

@ScriptDescription(
    name = "Example Java Navigator",
    version = "1.0.0",
    author = "Your Name",
    description = "The navigator in Java: plan, draw and walk a web walker route, and handle every way a walk can end."
)
public class ExampleJavaNavigator extends JavaScript implements ConfigurableScript {

    private static final int MAX_FAILURES = 4;

    private final EnumConfigItem<Place> destination =
        new EnumConfigItem<>("Destination", "Where to go.", Place.values(), Place.GRAND_EXCHANGE);
    private final BooleanConfigItem previewOnly =
        new BooleanConfigItem("Preview only", "Plan the route and draw it without walking.", false);
    private final BooleanConfigItem teleports =
        new BooleanConfigItem("Teleports", "Let routes start with a lodestone, a spell or the Passage of the Abyss.", true);
    private final BooleanConfigItem teleportItems =
        new BooleanConfigItem("Teleport items", "Let routes spend teleport items and their charges.", false);
    private final BooleanConfigItem surgeAndDive =
        new BooleanConfigItem("Surge and Dive", "Surge and Dive along straight stretches of the route.", true);

    private String status = "Starting";
    private Place planned;
    private WebPath route;
    private WebWalkResult lastResult;
    private int failures;
    private int plane;

    @Override
    public Wait onLoop() {
        applyRouteOptions();
        plane = getLocalPlayer().getPlane();
        Place target = destination.getValue();
        if (target != planned) {
            planned = target;
            route = null;
            failures = 0;
        }
        if (target.reached()) {
            status = "At " + target;
            route = null;
            return Wait.ms(1200, 400);
        }
        if (route == null) {
            status = "Planning a route to " + target;
            return Wait.sequence(
                () -> target.plan(result -> lastResult = result),
                () -> {
                    if (lastResult != null && lastResult.isSuccess()) {
                        route = lastResult.getPath();
                        return null;
                    }
                    return handle(target);
                });
        }
        if (previewOnly.getValue()) {
            status = "Previewing the route to " + target;
            return Wait.ms(900, 300);
        }
        status = "Walking to " + target;
        return Wait.sequence(
            () -> target.travel(this, result -> lastResult = result),
            () -> handle(target));
    }

    // These are global: every web walk from any script routes with them until they change.
    private void applyRouteOptions() {
        WebWalker.INSTANCE.getOptions().setTeleports(teleports.getValue());
        WebWalker.INSTANCE.setUseItemTeleports(teleportItems.getValue());
        WebWalker.INSTANCE.setUseMovementAbilities(surgeAndDive.getValue());
    }

    private Wait handle(Place target) {
        WebWalkResult result = lastResult;
        if (result == null || result.isSuccess()) {
            failures = 0;
            return null;
        }
        if (result.getPlannerUnavailable()) {
            stopWithProblem(this, "Start the game from the Project X launcher: it runs the route planner");
            return Wait.abort();
        }
        WebWalkStatus walk = result.getStatus();
        if (walk == WebWalkStatus.STOPPED) return Wait.abort();
        if (walk == WebWalkStatus.NOT_IN_WORLD) {
            stopWithProblem(this, "Leave the instance first; routes only cover the open world");
            return Wait.abort();
        }
        if (walk == WebWalkStatus.NO_PATH) {
            stopWithProblem(this, "No route to " + target + " for this account: " + result.getMessage());
            return Wait.abort();
        }
        if (++failures >= MAX_FAILURES) {
            stopWithProblem(this, "Gave up on " + target + " after " + failures + " tries: " + result);
            return Wait.abort();
        }
        status = "Retrying after: " + result;
        route = null;
        return Wait.ms(1800 * failures, 600);
    }

    @Override
    public void render() {
        WebPath path = route;
        window("Example Java Navigator", w -> {
            text(w, "Status: " + status);
            section(w, "Route");
            if (path == null) {
                text(w, "No route planned");
            } else {
                text(w, "Steps: " + path.getSize() + ", links: " + path.getLinkCount() + (path.getChangesPlane() ? ", changes floor" : ""));
                for (int i = 0; i <= path.getLastIndex(); i++) {
                    WebLink link = path.linkAt(i);
                    if (link != null) text(w, (i + 1) + ". " + link.getKind() + ": " + link.getAction());
                }
            }
            if (lastResult != null) text(w, "Last result: " + lastResult);
        });
        if (path == null) return;
        backgroundDrawList(draw -> {
            for (int i = 0; i <= path.getLastIndex(); i++) {
                if (path.getPlane(i) != plane) continue;
                WebLink link = path.linkAt(i);
                if (link == null) {
                    draw.tile(path.getX(i), path.getY(i), plane, ImGuiColors.INSTANCE.getGREEN());
                } else {
                    draw.tile(path.getX(i), path.getY(i), plane, ImGuiColors.INSTANCE.getYELLOW());
                    draw.textOnTile(path.getX(i), path.getY(i), plane, ImGuiColors.INSTANCE.getYELLOW(), link.getAction());
                }
            }
        });
    }
}
