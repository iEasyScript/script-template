package com.example.script.crafter

import com.projectx.script.api.interfaces
import com.projectx.script.api.varcs
import com.projectx.script.api.varps
import world.gregs.voidps.cache.Cache

/**
 * The Make-X window and the progress window that follows it, read straight from the game.
 *
 * The API's `makeX`, `makeXSelect` and `makeXConfirm` already drive this window. This file spells out how they
 * work so you can do the same for an interface the API has no helper for:
 * - is it open: `interfaces.isOpen(interfaceId)`
 * - what does it show: a var (`varps`, `varcs`) or a component's `text`, `itemId` and `ops`
 * - act on it: an `IFSlot` click
 * - did it work: wait for the var or interface that proves it
 */
object MakeXScreen {
    private val window by lazy { GameIds.iface("makex2012") }
    private val progressWindow by lazy { GameIds.iface("makex2012_progress_dialogue") }
    private val makeButton by lazy { GameIds.component("makex2012:make_click") }
    private val progressTitle by lazy { GameIds.component("makex2012_progress_dialogue:info_name") }
    private val activeRecipe by lazy { GameIds.varp("makex2012_active_recipe") }
    private val maxQuantity by lazy { GameIds.varp("makex2012_max") }
    private val totalRemaining by lazy { GameIds.varc("makex2012_total_remaining") }

    val isOpen: Boolean get() = interfaces.isOpen(window)

    /** The progress window stays up for a moment after the last item, so the count is what says it is still working. */
    val isProducing: Boolean get() = interfaces.isOpen(progressWindow) && remaining > 0

    /** The obj id of the product selected in the window. */
    val selectedProductId: Int get() = varps.getVar(activeRecipe)

    val selectedProductName: String? get() = Cache.obj(selectedProductId)?.name

    /** How many of the selected product the backpack can make. */
    val makeable: Int get() = varps.getVar(maxQuantity)

    val remaining: Int get() = varcs.getVar(totalRemaining)

    /** A component's text, read the same way as any other. */
    val progressText: String?
        get() = interfaces.getComponent(progressTitle.interfaceId, progressTitle.componentId)?.text

    fun isSelected(product: String): Boolean = selectedProductName.equals(product, ignoreCase = true)

    /** The Make button continues a paused dialogue rather than taking a menu op, so it is a dialogue continue. */
    fun pressMake(): Boolean = makeButton.dialogueContinue()
}
