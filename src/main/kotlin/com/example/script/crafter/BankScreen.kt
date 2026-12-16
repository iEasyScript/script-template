package com.example.script.crafter

import com.projectx.script.api.varps

/** The bank's "withdraw as notes" switch, by name. The API's `setBankWithdrawNotes(false)` does the same in one call. */
object BankScreen {
    private val withdrawAsNotes by lazy { GameIds.varp("bankcert") }
    private val noteSwitch by lazy { GameIds.component("bank:bank_cert_button") }

    val withdrawsNotes: Boolean get() = varps.getVar(withdrawAsNotes) == 1

    fun flipNoteSwitch(): Boolean = noteSwitch.click(1)
}
