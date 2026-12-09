/* SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

/**
 * A menu action that would cost the player something asks for a second tap.
 * The first tap arms it for a few seconds; only a tap while armed goes through.
 */
class Confirm(private val window: Float = 3f) {
    private var left = 0f
    val armed get() = left > 0f

    /** Returns true when the action should happen now. Nothing at stake: it happens at once. */
    fun tap(atStake: Boolean = true): Boolean {
        if (!atStake || armed) { left = 0f; return true }
        left = window
        return false
    }

    fun tick(seconds: Float) { if (left > 0f) left -= seconds }
    fun cancel() { left = 0f }
}
