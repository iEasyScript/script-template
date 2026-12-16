package com.example.script.crafter

import com.projectx.script.ConfigHolder
import com.projectx.script.ConfigSection
import com.projectx.script.StringConfigItem

class CrafterSettings : ConfigHolder {
    val recipe = ConfigSection("Recipe", "What to make. Names are as the game shows them.")
    val tool = StringConfigItem("Tool", "Kept in the backpack and used on the material, such as Knife or Chisel.", "Knife")
    val material = StringConfigItem("Material", "Withdrawn from the bank each trip.", "Logs")
    val product = StringConfigItem("Product", "The Make-X choice to make, such as Arrow shaft or Shortbow (u).", "Arrow shaft")

    val banking = ConfigSection("Banking", "The script banks at the nearest bank it can reach.")
    val bankPin = StringConfigItem("Bank PIN", "Typed when the bank asks. Leave it empty to type it yourself.")
}
