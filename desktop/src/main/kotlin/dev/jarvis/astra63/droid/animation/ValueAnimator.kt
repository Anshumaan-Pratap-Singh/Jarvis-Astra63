package dev.jarvis.astra63.droid.animation

import java.awt.Toolkit

internal object ValueAnimator {
    /** Windows has a switch for this, under Accessibility, Visual effects. */
    fun areAnimatorsEnabled() = Toolkit.getDefaultToolkit().getDesktopProperty("win.menu.animation.enabled") != false ||
        Toolkit.getDefaultToolkit().getDesktopProperty("win.frame.fullWindowDragsOn") != false
}
