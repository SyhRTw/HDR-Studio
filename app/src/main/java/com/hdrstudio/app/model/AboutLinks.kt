package com.hdrstudio.app.model

/**
 * Links shown on the About secondary page.
 *
 * OWN_REPOSITORY_URL is intentionally left empty for now. The page reserves the
 * first repository slot and shows “待填写”; filling this single constant makes
 * the row display the repository name and become tappable without other edits.
 */
object AboutLinks {
    const val OWN_REPOSITORY_URL = ""

    const val LIQUID_GLASS_AUTHOR = "Kyant0"
    const val LIQUID_GLASS_REPOSITORY = "AndroidLiquidGlass"
    const val LIQUID_GLASS_URL = "https://github.com/Kyant0/AndroidLiquidGlass"
}
