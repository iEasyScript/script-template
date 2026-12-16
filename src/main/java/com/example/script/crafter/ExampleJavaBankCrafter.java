package com.example.script.crafter;

import com.projectx.game.interfaces.IFSlot;
import com.projectx.game.items.Item;
import com.projectx.script.ConfigurableScript;
import com.projectx.script.JavaScript;
import com.projectx.script.ScriptDescription;
import com.projectx.script.Step;
import com.projectx.script.StringConfigItem;
import com.projectx.script.Wait;
import world.gregs.voidps.cache.Cache;
import world.gregs.voidps.gameval.Gameval;

import java.util.List;
import java.util.function.BooleanSupplier;

import static com.projectx.script.api.APIKt.closeBank;
import static com.projectx.script.api.APIKt.depositBankInventory;
import static com.projectx.script.api.APIKt.getBank;
import static com.projectx.script.api.APIKt.getBankOpen;
import static com.projectx.script.api.APIKt.getInterfaces;
import static com.projectx.script.api.APIKt.getInventory;
import static com.projectx.script.api.APIKt.getVarcs;
import static com.projectx.script.api.APIKt.getVarps;
import static com.projectx.script.api.SerenSpiritsKt.findSerenSpirit;
import static com.projectx.script.api.StopGuardKt.stopWithProblem;
import static com.projectx.ui.backend.dsl.Overlay.*;
import static com.projectx.util.UtilsKt.gaussian;

@ScriptDescription(
    name = "Example Java Bank Crafter",
    version = "1.0.0",
    author = "Your Name",
    description = "The bank crafter in Java: interfaces, vars and components looked up by name, outcomes read from the game."
)
public class ExampleJavaBankCrafter extends JavaScript implements ConfigurableScript {

    private final StringConfigItem tool =
        new StringConfigItem("Tool", "Kept in the backpack and used on the material, such as Knife or Chisel.", "Knife");
    private final StringConfigItem material = new StringConfigItem("Material", "Withdrawn from the bank each trip.", "Logs");
    private final StringConfigItem product =
        new StringConfigItem("Product", "The Make-X choice to make, such as Arrow shaft or Shortbow (u).", "Arrow shaft");
    private final StringConfigItem bankPin =
        new StringConfigItem("Bank PIN", "Typed when the bank asks. Leave it empty to type it yourself.");

    private int makeXWindow;
    private int progressWindow;
    private int activeRecipe;
    private int maxQuantity;
    private int totalRemaining;
    private int withdrawAsNotes;
    private IFSlot makeButton;
    private IFSlot noteSwitch;

    private List<Stage> stages;
    private String stageName = "Starting";
    private String selected = "-";
    private int leftToMake;
    private int made;

    // Looked up by Jagex name once the engine is running; a misspelt name stops the script here with its name.
    @Override
    public void onStart() {
        makeXWindow = Gameval.INSTANCE.requireId(Gameval.INTERFACE, "makex2012");
        progressWindow = Gameval.INSTANCE.requireId(Gameval.INTERFACE, "makex2012_progress_dialogue");
        activeRecipe = Gameval.INSTANCE.requireId(Gameval.VAR_PLAYER, "makex2012_active_recipe");
        maxQuantity = Gameval.INSTANCE.requireId(Gameval.VAR_PLAYER, "makex2012_max");
        totalRemaining = Gameval.INSTANCE.requireId(Gameval.VAR_CLIENT, "makex2012_total_remaining");
        withdrawAsNotes = Gameval.INSTANCE.requireId(Gameval.VAR_PLAYER, "bankcert");
        makeButton = component("makex2012:make_click");
        noteSwitch = component("bank:bank_cert_button");

        stages = List.of(
            new Stage("Making", this::isProducing, this::waitForProduction),
            new Stage("Choosing", () -> getInterfaces().isOpen(makeXWindow), this::chooseAndMake),
            new Stage("Banking", () -> !readyToMake(), this::restock),
            new Stage("Opening Make-X", () -> true, this::openMakeX));
    }

    private static IFSlot component(String name) {
        int hash = Gameval.INSTANCE.requireComponentHash(name);
        return new IFSlot(hash >>> 16, hash & 0xFFFF, -1);
    }

    @Override
    public Wait onLoop() {
        if (findSerenSpirit(15) != null) return Wait.captureSerenSpirit();
        selected = selectedProduct();
        leftToMake = getVarcs().getVar(totalRemaining);
        for (Stage stage : stages) {
            if (stage.applies.getAsBoolean()) {
                stageName = stage.name;
                return stage.run.run();
            }
        }
        return Wait.ms(600, 200);
    }

    private boolean isProducing() {
        return getInterfaces().isOpen(progressWindow) && getVarcs().getVar(totalRemaining) > 0;
    }

    private String selectedProduct() {
        var type = Cache.obj(getVarps().getVar(activeRecipe));
        return type == null ? "-" : type.getName();
    }

    private boolean readyToMake() {
        return getInventory().hasItem(tool.getValue()) && getInventory().hasItem(material.getValue());
    }

    private Wait openMakeX() {
        if (getBankOpen()) {
            if (!closeBank()) return Wait.ms(400, 150);
            return Wait.until(() -> !getBankOpen(), gaussian(1800L, 90_000L));
        }
        Item held = getInventory().getItem(tool.getValue());
        Item target = getInventory().getItem(material.getValue());
        if (held == null || target == null) return Wait.ms(400, 150);
        if (!held.useOn(target)) return Wait.ms(320, 140);
        return Wait.until(() -> getInterfaces().isOpen(makeXWindow) || isProducing(), gaussian(2400L, 160_000L));
    }

    private Wait chooseAndMake() {
        String want = product.getValue();
        if (!want.equalsIgnoreCase(selectedProduct())) {
            return Wait.sequence(
                () -> Wait.makeXSelect(name -> name.equalsIgnoreCase(want)),
                () -> Wait.until(() -> want.equalsIgnoreCase(selectedProduct()), gaussian(1800L, 90_000L)),
                () -> {
                    if (want.equalsIgnoreCase(selectedProduct())) return null;
                    stopWithProblem(this, "Make-X has no \"" + want + "\" for " + material.getValue());
                    return Wait.abort();
                });
        }
        return Wait.sequence(
            () -> Wait.until(() -> getVarps().getVar(maxQuantity) > 0, gaussian(1200L, 40_000L)),
            () -> {
                if (getVarps().getVar(maxQuantity) > 0) return Wait.ms(380, 160);
                stopWithProblem(this, "Can't make " + want + ": missing a level or materials");
                return Wait.abort();
            },
            () -> makeButton.dialogueContinue() ? Wait.until(this::isProducing, gaussian(3000L, 160_000L)) : Wait.ms(320, 140));
    }

    private Wait waitForProduction() {
        int before = getVarcs().getVar(totalRemaining);
        return Wait.sequence(
            () -> Wait.until(() -> !isProducing() || findSerenSpirit(15) != null, gaussian(90_000L, 25_000_000L)),
            () -> {
                made += before - getVarcs().getVar(totalRemaining);
                return Wait.ms(240, 110);
            });
    }

    private Wait restock() {
        if (!getBankOpen()) {
            String pin = bankPin.getValue().isBlank() ? null : bankPin.getValue();
            return Wait.sequence(() -> Wait.openNearestBank(pin), () -> getBankOpen() ? null : Wait.ms(1400, 500));
        }
        if (getVarps().getVar(withdrawAsNotes) == 1) {
            if (!noteSwitch.click(1)) return Wait.ms(400, 150);
            return Wait.until(() -> getVarps().getVar(withdrawAsNotes) == 0, gaussian(1800L, 90_000L));
        }
        String toolName = tool.getValue();
        String materialName = material.getValue();
        if (holdsAnythingBut(toolName)) {
            if (!depositBankInventory()) return Wait.ms(400, 150);
            return Wait.until(() -> !holdsAnythingBut(toolName), gaussian(2400L, 160_000L));
        }
        if (!getInventory().hasItem(toolName)) {
            if (getBank().count(toolName) == 0) {
                stopWithProblem(this, "No " + toolName + " in the bank or the backpack");
                return null;
            }
            return Wait.sequence(
                () -> Wait.withdrawBankAmount(toolName, 1),
                () -> Wait.until(() -> getInventory().hasItem(toolName), gaussian(2000L, 120_000L)));
        }
        if (getBank().count(materialName) == 0) {
            stopWithProblem(this, "Out of " + materialName);
            return null;
        }
        return Wait.sequence(
            () -> Wait.withdrawBankAmount(materialName, 0),
            () -> Wait.until(() -> getInventory().hasItem(materialName), gaussian(2000L, 120_000L)),
            () -> Wait.ms(260, 120));
    }

    private boolean holdsAnythingBut(String keep) {
        for (Item item : getInventory()) {
            if (!item.getName().equals(keep)) return true;
        }
        return false;
    }

    @Override
    public void render() {
        window("Example Java Bank Crafter", w -> {
            text(w, "Stage: " + stageName);
            text(w, "Made: " + made);
            section(w, "Read from the game");
            text(w, "Selected: " + selected);
            text(w, "Left to make: " + leftToMake);
        });
    }

    private record Stage(String name, BooleanSupplier applies, Step run) {
    }
}
