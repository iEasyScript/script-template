package com.example.script.navigation;

import com.projectx.script.Script;
import com.projectx.script.Wait;
import com.projectx.script.api.Area;
import com.projectx.script.api.BankLocation;
import com.projectx.webwalker.WebWalkResult;

import java.util.function.Consumer;

import static com.projectx.script.api.APIKt.findClosestObject;
import static com.projectx.script.api.APIKt.getBankOpen;
import static com.projectx.script.api.APIKt.getLocalPlayer;
import static com.projectx.util.UtilsKt.gaussian;

/** Each place says how to plan to it, how to get there and how to know you are there; the script never asks which one it is. */
enum Place {
    GRAND_EXCHANGE("Grand Exchange") {
        private final Area area = new Area.Rectangular(3160, 3478, 3170, 3500, 0);

        @Override
        boolean reached() {
            var me = getLocalPlayer();
            return area.contains(me.getTileX(), me.getTileY(), me.getPlane());
        }

        @Override
        Wait plan(Consumer<WebWalkResult> onResult) {
            return Wait.findWebPathToArea(area, onResult);
        }

        @Override
        Wait travel(Script script, Consumer<WebWalkResult> onResult) {
            return Wait.webWalkToArea(area, onResult);
        }
    },
    VARROCK_WEST_BANK("Varrock West bank booth") {
        private final Area area = BankLocation.VARROCK_WEST.getArea();
        private WebWalkResult walk;

        @Override
        boolean reached() {
            return getBankOpen();
        }

        @Override
        Wait plan(Consumer<WebWalkResult> onResult) {
            return Wait.findWebPathToArea(area, onResult);
        }

        // Walk to a tile the booth can be used from, then use it, and wait for the bank to open as the proof.
        @Override
        Wait travel(Script script, Consumer<WebWalkResult> onResult) {
            var booth = findClosestObject("Bank booth", 20);
            if (booth == null) return Wait.webWalkToArea(area, onResult);
            return Wait.sequence(
                () -> Wait.webWalkToObject(booth, result -> {
                    walk = result;
                    onResult.accept(result);
                }, true),
                () -> walk != null && walk.isSuccess() && booth.interact("Bank")
                    ? Wait.until(() -> getBankOpen(), gaussian(3000L, 250_000L))
                    : Wait.ms(320, 140));
        }
    },
    DRAYNOR_VILLAGE("Draynor Village") {
        private static final int X = 3103;
        private static final int Y = 3259;
        private static final int ARRIVE = 3;

        @Override
        boolean reached() {
            var me = getLocalPlayer();
            return me.getPlane() == 0 && Math.max(Math.abs(me.getTileX() - X), Math.abs(me.getTileY() - Y)) <= ARRIVE;
        }

        @Override
        Wait plan(Consumer<WebWalkResult> onResult) {
            return Wait.findWebPath(X, Y, 0, onResult, ARRIVE);
        }

        @Override
        Wait travel(Script script, Consumer<WebWalkResult> onResult) {
            return Wait.webWalk(X, Y, 0, ARRIVE, onResult);
        }
    };

    private final String label;

    Place(String label) {
        this.label = label;
    }

    abstract boolean reached();

    abstract Wait plan(Consumer<WebWalkResult> onResult);

    abstract Wait travel(Script script, Consumer<WebWalkResult> onResult);

    @Override
    public String toString() {
        return label;
    }
}
