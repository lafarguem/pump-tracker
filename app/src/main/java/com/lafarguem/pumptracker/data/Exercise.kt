package com.lafarguem.pumptracker.data

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.lafarguem.pumptracker.R

/**
 * Constant names are persisted (database and preferences): rename the label, never the constant.
 * [defaultSteps] are the one-tap amounts until the user edits them; there are always [STEP_COUNT].
 */
enum class Exercise(@StringRes val label: Int, val accent: Color, val defaultSteps: List<Int>) {
    PUSH_UPS(R.string.push_ups, Color(0xFFE8704A), listOf(10, 25, 50)),
    PULL_UPS(R.string.pull_ups, Color(0xFF4A8FE8), listOf(1, 5, 10)),
    SQUATS(R.string.squats, Color(0xFF3DAA7A), listOf(10, 25, 50));

    companion object {
        const val STEP_COUNT = 3
    }
}
