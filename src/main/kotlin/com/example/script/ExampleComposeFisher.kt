package com.example.script

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.projectx.script.ComposePanel
import com.projectx.script.Script
import com.projectx.script.ScriptDescription
import com.projectx.script.api.interactClosestNPC
import com.projectx.script.api.inventory
import com.projectx.ui.compose.components.ActionButton
import com.projectx.ui.compose.components.Dropdown
import com.projectx.ui.compose.components.Hint
import com.projectx.ui.compose.components.Stat
import com.projectx.ui.compose.theme.Palette
import org.projectx.core.game.skill.Skill

@ScriptDescription(
    name = "Example Compose Fisher",
    version = "1.0.0",
    author = "Your Name",
    description = "The same kind of script as the woodcutters, with a panel drawn in Compose.",
)
class ExampleComposeFisher : Script(), ComposePanel {

    // Plain Compose state. loop() writes it, the panel reads it, and the panel redraws when it changes.
    private var status by mutableStateOf("Starting")
    private var spot by mutableStateOf("Net")
    private var paused by mutableStateOf(false)

    // Read from the game every half second on the game thread, never while the panel draws.
    private val freeSlots by live(28, everyMillis = 500) { inventory.freeSlots }

    override suspend fun loop() {
        if (paused) {
            status = "Paused"
            delay(600, 200)
            return
        }
        if (inventory.isFull) {
            status = "Inventory full"
            delay(600, 200)
            return
        }
        status = "Fishing"
        if (interactClosestNPC("Fishing spot", spot)) {
            waitForXPDrop(Skill.FISHING)
            delay(240, 90)
        } else {
            status = "No fishing spot"
            delay(320, 200)
        }
    }

    @Composable
    override fun Panel() {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Stat("Status", status, color = if (paused) Palette.muted else Palette.running)
            Stat("Free slots", freeSlots.toString())
        }
        Dropdown(spot, listOf("Net", "Bait", "Lure", "Cage", "Harpoon"), { spot = it })
        ActionButton(if (paused) "Resume" else "Pause", { paused = !paused })
        Hint("The panel only shows state. Anything that reads the game belongs in loop() or live { }.")
    }
}
