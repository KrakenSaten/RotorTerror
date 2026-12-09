/* Activity shell: immersive window, highest refresh rate, lifecycle and posture.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Bundle
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.window.OnBackInvokedDispatcher

class MainActivity : Activity() {
    private lateinit var view: GameView
    private var tabletop = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setDecorFitsSystemWindows(false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        view = GameView(this)
        setContentView(view)
        view.requestFocus()
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
            if (!view.back()) finish()
        }
    }

    private fun immerse() {
        window.insetsController?.let {
            it.hide(WindowInsets.Type.systemBars())
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        // Ask for the fastest mode the current display offers (main and cover differ).
        val display = display ?: return
        val current = display.mode
        val fastest = display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = fastest.modeId }
    }

    /** Half-folded on a table the game turns upright; otherwise it flies in landscape. */
    fun setTabletop(value: Boolean) {
        if (value == tabletop) return
        tabletop = value
        requestedOrientation = if (value) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    /**
     * EXIT GAME. The view is halted first (sensors, audio thread, haptics, frame loop), then the
     * activity and its task are finished the ordinary way; the process is left to the system.
     */
    fun exit() {
        view.halt()
        finishAndRemoveTask()
    }

    override fun onResume() {
        super.onResume()
        immerse()
        view.resume()
    }

    override fun onPause() {
        view.halt()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immerse() else view.pause()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Moving between the cover and main displays lands here: the run survives, paused.
        view.pause()
        immerse()
        view.requestApplyInsets()
    }
}
