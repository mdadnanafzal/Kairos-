package com.example.kairos

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

/**
 * The start of the app: Android shows our icon while the ring draws itself around the K
 * (drawable/splash_icon_animated), and Kairos loads the usage meanwhile. Then the icon fades
 * out and the screen comes in.
 */
class StartAnimation(activity: ComponentActivity, isRestart: Boolean, isLoading: () -> Boolean) {

    /** True once the icon is gone: time for the glow and the numbers to come in. */
    var finished by mutableStateOf(isRestart) // after e.g. a rotation there's no icon
        private set

    init {
        val startedAt = SystemClock.uptimeMillis()
        val splash = activity.installSplashScreen()
        // Keep the icon while loading, but never long: after that the app shows a loading circle
        splash.setKeepOnScreenCondition {
            isLoading() && SystemClock.uptimeMillis() - startedAt < MAX_WAIT_MS
        }
        splash.setOnExitAnimationListener { icon -> fadeOut(icon) }
    }

    /** For when Android shows no icon at all, so nothing tells us it's gone. */
    fun finishAnyway() {
        finished = true
    }

    private fun fadeOut(icon: androidx.core.splashscreen.SplashScreenViewProvider) {
        if (!ValueAnimator.areAnimatorsEnabled()) { // animations are turned off on this phone
            icon.remove()
            finished = true
            return
        }
        // Let the ring finish first, if it's still being drawn
        val ringEndsAt = icon.iconAnimationStartMillis + icon.iconAnimationDurationMillis
        val wait = (ringEndsAt - System.currentTimeMillis()).coerceIn(0, RING_MS)
        icon.view.postDelayed({
            finished = true
            // Android draws a moving icon on its own layer, so it has to fade by itself
            icon.iconView.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(FADE_MS).start()
            icon.view.animate().alpha(0f).setDuration(FADE_MS).withEndAction { icon.remove() }.start()
        }, wait)
    }

    private companion object {
        const val MAX_WAIT_MS = 2_000L
        const val RING_MS = 800L // keep in step with splash_icon_animated.xml and themes.xml
        const val FADE_MS = 250L
    }
}
