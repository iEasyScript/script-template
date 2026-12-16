package com.example.script.crafter

import com.projectx.game.interfaces.IFSlot
import world.gregs.voidps.gameval.Gameval

/**
 * Looks game ids up by their Jagex names (gamevals) instead of hardcoding numbers.
 *
 * A name survives the game updates that renumber interfaces and vars, and a misspelt one throws
 * "Gameval: no ... named ..." the first time it is used, rather than quietly reading the wrong var.
 * Hold the results in `by lazy` fields so each name is looked up once.
 *
 * The overlay's debugger shows the gameval name of any interface, component, var or object you point at.
 */
object GameIds {
    fun iface(name: String): Int = Gameval.requireId(Gameval.INTERFACE, name)

    /** `"interface:component"`, e.g. `"bank:bank_cert_button"`, as a clickable slot. */
    fun component(name: String, slot: Int = -1): IFSlot =
        Gameval.requireComponentHash(name).let { IFSlot(it ushr 16, it and 0xFFFF, slot) }

    /** A player var, read with `varps.getVar(id)`. */
    fun varp(name: String): Int = Gameval.requireId(Gameval.VAR_PLAYER, name)

    /** A player varbit, read with `varps.getVarBit(id)`. */
    fun varbit(name: String): Int = Gameval.requireId(Gameval.VARBIT, name)

    /** A client var, read with `varcs.getVar(id)`. */
    fun varc(name: String): Int = Gameval.requireId(Gameval.VAR_CLIENT, name)
}
