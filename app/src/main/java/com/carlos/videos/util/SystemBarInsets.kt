package com.carlos.videos.util

import android.view.View
import android.view.Window
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

object SystemBarInsets {
    @JvmStatic
    fun applyTo(view: View) {
        applyEdges(view, left = true, top = true, right = true, bottom = true)
    }

    @JvmStatic
    fun applyEdges(view: View, left: Boolean, top: Boolean, right: Boolean, bottom: Boolean) {
        val initialLeft = view.paddingLeft
        val initialTop = view.paddingTop
        val initialRight = view.paddingRight
        val initialBottom = view.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(view) { target, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            target.setPadding(
                initialLeft + if (left) insets.left else 0,
                initialTop + if (top) insets.top else 0,
                initialRight + if (right) insets.right else 0,
                initialBottom + if (bottom) insets.bottom else 0
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(view)
    }

    @JvmStatic
    fun configureEdgeToEdge(window: Window) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
    }

    @JvmStatic
    fun setSystemBarsVisible(window: Window, anchorView: View, visible: Boolean) {
        val controller = WindowCompat.getInsetsController(window, anchorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
