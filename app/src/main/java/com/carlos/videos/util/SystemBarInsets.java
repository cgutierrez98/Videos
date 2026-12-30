package com.carlos.videos.util;

import android.view.View;
import android.view.Window;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

public final class SystemBarInsets {
    private SystemBarInsets() {
    }

    public static void applyTo(View view) {
        applyEdges(view, true, true, true, true);
    }

    public static void applyEdges(View view, boolean left, boolean top, boolean right, boolean bottom) {
        int initialLeft = view.getPaddingLeft();
        int initialTop = view.getPaddingTop();
        int initialRight = view.getPaddingRight();
        int initialBottom = view.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(view, (target, windowInsets) -> {
            Insets insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            target.setPadding(
                    initialLeft + (left ? insets.left : 0),
                    initialTop + (top ? insets.top : 0),
                    initialRight + (right ? insets.right : 0),
                    initialBottom + (bottom ? insets.bottom : 0));
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(view);
    }

    public static void configureEdgeToEdge(Window window) {
        WindowCompat.setDecorFitsSystemWindows(window, false);
    }

    public static void setSystemBarsVisible(Window window, View anchorView, boolean visible) {
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(window, anchorView);
        if (controller == null) {
            return;
        }
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars());
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars());
        }
    }
}
