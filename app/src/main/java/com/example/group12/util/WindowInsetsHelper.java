package com.example.group12.util;

import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public final class WindowInsetsHelper {

    private WindowInsetsHelper() {
    }

    public static void applyRootInsets(
            AppCompatActivity activity,
            View rootView,
            boolean includeIme
    ) {
        if (activity == null || rootView == null) {
            return;
        }
        EdgeToEdge.enable(activity);

        final int baseLeft = rootView.getPaddingLeft();
        final int baseTop = rootView.getPaddingTop();
        final int baseRight = rootView.getPaddingRight();
        final int baseBottom = rootView.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = includeIme
                    ? windowInsets.getInsets(WindowInsetsCompat.Type.ime())
                    : Insets.NONE;
            int bottom = Math.max(bars.bottom, ime.bottom);

            v.setPadding(
                    baseLeft + bars.left,
                    baseTop + bars.top,
                    baseRight + bars.right,
                    baseBottom + bottom
            );
            return windowInsets;
        });
    }

    public static void applyStandardInsets(
            AppCompatActivity activity,
            View rootView,
            View topHeaderView,
            View contentView,
            View bottomBarView,
            boolean includeIme
    ) {
        applyStandardInsets(
                activity,
                rootView,
                topHeaderView,
                contentView,
                null,
                bottomBarView,
                includeIme
        );
    }

    public static void applyStandardInsets(
            AppCompatActivity activity,
            View rootView,
            View topHeaderView,
            View contentView,
            View emptyStateView,
            View bottomBarView,
            boolean includeIme
    ) {
        if (activity == null || rootView == null) {
            return;
        }
        EdgeToEdge.enable(activity);

        final int topBaseLeft = topHeaderView != null ? topHeaderView.getPaddingLeft() : 0;
        final int topBaseTop = topHeaderView != null ? topHeaderView.getPaddingTop() : 0;
        final int topBaseRight = topHeaderView != null ? topHeaderView.getPaddingRight() : 0;
        final int topBaseBottom = topHeaderView != null ? topHeaderView.getPaddingBottom() : 0;

        final int bottomBaseLeft = bottomBarView != null ? bottomBarView.getPaddingLeft() : 0;
        final int bottomBaseTop = bottomBarView != null ? bottomBarView.getPaddingTop() : 0;
        final int bottomBaseRight = bottomBarView != null ? bottomBarView.getPaddingRight() : 0;
        final int bottomBaseBottom = bottomBarView != null ? bottomBarView.getPaddingBottom() : 0;

        final int contentBaseLeft = contentView != null ? contentView.getPaddingLeft() : 0;
        final int contentBaseTop = contentView != null ? contentView.getPaddingTop() : 0;
        final int contentBaseRight = contentView != null ? contentView.getPaddingRight() : 0;
        final int contentBaseBottom = contentView != null ? contentView.getPaddingBottom() : 0;

        final int emptyBaseLeft = emptyStateView != null ? emptyStateView.getPaddingLeft() : 0;
        final int emptyBaseTop = emptyStateView != null ? emptyStateView.getPaddingTop() : 0;
        final int emptyBaseRight = emptyStateView != null ? emptyStateView.getPaddingRight() : 0;
        final int emptyBaseBottom = emptyStateView != null ? emptyStateView.getPaddingBottom() : 0;

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = includeIme
                    ? windowInsets.getInsets(WindowInsetsCompat.Type.ime())
                    : Insets.NONE;
            int bottom = Math.max(bars.bottom, ime.bottom);

            if (topHeaderView != null) {
                topHeaderView.setPadding(
                        topBaseLeft + bars.left,
                        topBaseTop + bars.top,
                        topBaseRight + bars.right,
                        topBaseBottom
                );
            }

            if (bottomBarView != null) {
                bottomBarView.setPadding(
                        bottomBaseLeft + bars.left,
                        bottomBaseTop,
                        bottomBaseRight + bars.right,
                        bottomBaseBottom + bottom
                );
            }

            int extraTop = (topHeaderView == null) ? bars.top : 0;
            int extraBottom = (bottomBarView == null) ? bottom : 0;

            if (contentView != null) {
                contentView.setPadding(
                        contentBaseLeft + bars.left,
                        contentBaseTop + extraTop,
                        contentBaseRight + bars.right,
                        contentBaseBottom + extraBottom
                );
            }

            if (emptyStateView != null) {
                emptyStateView.setPadding(
                        emptyBaseLeft + bars.left,
                        emptyBaseTop + extraTop,
                        emptyBaseRight + bars.right,
                        emptyBaseBottom + extraBottom
                );
            }

            return windowInsets;
        });
    }
}
