package com.example.script.crafter

import com.projectx.script.ConfigurableScript
import com.projectx.script.Script
import com.projectx.script.ScriptDescription
import com.projectx.script.api.bank
import com.projectx.script.api.bankOpen
import com.projectx.script.api.captureSerenSpirit
import com.projectx.script.api.closeBank
import com.projectx.script.api.depositBankInventory
import com.projectx.script.api.findSerenSpirit
import com.projectx.script.api.inventory
import com.projectx.script.api.makeXSelect
import com.projectx.script.api.openNearestBank
import com.projectx.script.api.stopWithProblem
import com.projectx.script.api.withdrawBankAmount
import com.projectx.ui.backend.dsl.ImGuiDsl
import com.projectx.ui.backend.dsl.scopes.section
import com.projectx.ui.backend.dsl.scopes.text
import com.projectx.util.gaussian

@ScriptDescription(
    name = "Example Bank Crafter",
    version = "1.0.0",
    author = "Your Name",
    description = "Uses a tool on a material, makes the product through Make-X and banks. Reads every interface and var by name.",
)
class ExampleBankCrafter : Script(), ConfigurableScript {

    private val settings = CrafterSettings()

    private var stageName = "Starting"
    private var made = 0
    private var selected = "-"
    private var leftToMake = 0
    private var progressText: String? = null

    // Register, don't dispatch: each stage says when it applies and what it does, and the loop runs the first that
    // applies. A new situation is one more entry here, never another branch in loop().
    private val stages = listOf(
        Stage("Making", { MakeXScreen.isProducing }) { waitForProduction() },
        Stage("Choosing", { MakeXScreen.isOpen }) { chooseAndMake() },
        Stage("Banking", { !readyToMake() }) { restock() },
        Stage("Opening Make-X", { true }) { openMakeX() },
    )

    override suspend fun loop() {
        if (captureSerenSpirit()) return
        readScreen()
        val stage = stages.first { it.applies() }
        stageName = stage.name
        stage.run(this)
    }

    // Game memory is read here, on the game thread; render() only draws what this stored.
    private fun readScreen() {
        selected = MakeXScreen.selectedProductName ?: "-"
        leftToMake = MakeXScreen.remaining
        progressText = MakeXScreen.progressText
    }

    private fun readyToMake(): Boolean =
        inventory.hasItem(settings.tool.value) && inventory.hasItem(settings.material.value)

    private suspend fun openMakeX() {
        if (bankOpen) {
            if (closeBank()) delayUntil(gaussian(1800L, 90_000L)) { !bankOpen }
            return
        }
        val tool = inventory.getItem(settings.tool.value) ?: return
        val material = inventory.getItem(settings.material.value) ?: return
        if (tool.useOn(material)) {
            delayUntil(gaussian(2400L, 160_000L)) { MakeXScreen.isOpen || MakeXScreen.isProducing }
        }
        delay(220, 90)
    }

    private suspend fun chooseAndMake() {
        val product = settings.product.value
        if (!MakeXScreen.isSelected(product)) {
            makeXSelect({ it.equals(product, ignoreCase = true) })
            // Prove the choice from the game's own var, not from the click having been sent.
            delayUntil(gaussian(1800L, 90_000L)) { MakeXScreen.isSelected(product) }
            if (!MakeXScreen.isSelected(product)) {
                stopWithProblem("Make-X has no \"$product\" for ${settings.material.value}")
                return
            }
        }
        delayUntil(gaussian(1200L, 40_000L)) { MakeXScreen.makeable > 0 }
        if (MakeXScreen.makeable == 0) {
            stopWithProblem("Can't make $product: missing a level or materials")
            return
        }
        delay(380, 160)
        if (MakeXScreen.pressMake()) delayUntil(gaussian(3000L, 160_000L)) { MakeXScreen.isProducing }
    }

    private suspend fun waitForProduction() {
        val before = MakeXScreen.remaining
        // The window counts down for the whole backpack; a Seren spirit ends the wait early so loop() can catch it.
        delayUntil(gaussian(90_000L, 25_000_000L)) { !MakeXScreen.isProducing || findSerenSpirit() != null }
        made += before - MakeXScreen.remaining
        delay(240, 110)
    }

    private suspend fun restock() {
        if (!bankOpen) {
            if (!openNearestBank(settings.bankPin.value.ifBlank { null })) delay(1400, 500)
            return
        }
        if (BankScreen.withdrawsNotes) {
            if (BankScreen.flipNoteSwitch()) delayUntil(gaussian(1800L, 90_000L)) { !BankScreen.withdrawsNotes }
            return
        }
        val tool = settings.tool.value
        val material = settings.material.value
        if (inventory.any { it.name != tool }) {
            if (depositBankInventory()) delayUntil(gaussian(2400L, 160_000L)) { inventory.all { it.name == tool } }
            delay(260, 120)
            return
        }
        if (!inventory.hasItem(tool)) {
            if (bank.count(tool) == 0) return stopWithProblem("No $tool in the bank or the backpack")
            withdrawBankAmount(tool, 1)
            delayUntil(gaussian(2000L, 120_000L)) { inventory.hasItem(tool) }
            return
        }
        if (bank.count(material) == 0) return stopWithProblem("Out of $material")
        withdrawBankAmount(material, 0)
        delayUntil(gaussian(2000L, 120_000L)) { inventory.hasItem(material) }
        delay(260, 120)
    }

    override fun render() {
        ImGuiDsl.window("Example Bank Crafter") {
            text("Stage: $stageName")
            text("Made: $made")
            section("Read from the game")
            text("Selected: $selected")
            text("Left to make: $leftToMake")
            progressText?.let { text("Progress window: $it") }
        }
    }

    private class Stage(
        val name: String,
        val applies: () -> Boolean,
        val run: suspend ExampleBankCrafter.() -> Unit,
    )
}
