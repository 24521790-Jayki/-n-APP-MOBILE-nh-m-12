package com.example.group12.util;

import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.shape.MaterialShapeDrawable;

public final class WindowInsetsHelper {

    private static final int LIGHT_NAV_SCRIM = Color.argb(0xE6, 0xFF, 0xFF, 0xFF);
    private static final int DARK_NAV_SCRIM = Color.argb(0x80, 0x1B, 0x1B, 0x1B);
    private static final int BAR_TYPES =
            WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout();

    private WindowInsetsHelper() {
    }

    /**
     * Bat edge-to-edge va chon mau icon system bar theo mau nen thuc te cua header/bottom bar
     * (header xanh -> icon trang, header sang -> icon toi), khong phu thuoc che do toi cua he thong.
     */
    public static void enableEdgeToEdge(
            AppCompatActivity activity,
            View statusBarBackground,
            View navigationBarBackground
    ) {
        enableEdgeToEdge(
                activity,
                isDarkBackground(statusBarBackground),
                isDarkBackground(navigationBarBackground)
        );
    }

    public static void enableEdgeToEdge(
            AppCompatActivity activity,
            boolean darkStatus,
            boolean darkNav
    ) {
        if (activity == null) {
            return;
        }
        EdgeToEdge.enable(
                activity,
                SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT, res -> darkStatus),
                SystemBarStyle.auto(LIGHT_NAV_SCRIM, DARK_NAV_SCRIM, res -> darkNav)
        );
    }

    /**
     * Mot View nen (layout_height=0dp, nam tren cung, ve sau noi dung cuon) duoc keo dai
     * bang chieu cao status bar, giu nen header phia sau status bar khi header da cuon mat.
     */
    public static void applyStatusBarScrim(View scrimView) {
        if (scrimView == null) {
            return;
        }
        ViewCompat.setOnApplyWindowInsetsListener(scrimView, (v, windowInsets) -> {
            int top = windowInsets.getInsets(BAR_TYPES).top;
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp != null && lp.height != top) {
                lp.height = top;
                v.setLayoutParams(lp);
            }
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(scrimView);
    }

    public static void applyRootInsets(
            AppCompatActivity activity,
            View rootView,
            boolean includeIme
    ) {
        if (activity == null || rootView == null) {
            return;
        }
        enableEdgeToEdge(activity, rootView, rootView);

        final int baseLeft = rootView.getPaddingLeft();
        final int baseTop = rootView.getPaddingTop();
        final int baseRight = rootView.getPaddingRight();
        final int baseBottom = rootView.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(BAR_TYPES);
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
        ViewCompat.requestApplyInsets(rootView);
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
        enableEdgeToEdge(
                activity,
                topHeaderView != null ? topHeaderView : rootView,
                bottomBarView != null ? bottomBarView : rootView
        );

        final int[] topBase = basePadding(topHeaderView);
        final int[] bottomBase = basePadding(bottomBarView);
        final int[] contentBase = basePadding(contentView);
        final int[] emptyBase = basePadding(emptyStateView);

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(BAR_TYPES);
            Insets ime = includeIme
                    ? windowInsets.getInsets(WindowInsetsCompat.Type.ime())
                    : Insets.NONE;
            int bottom = Math.max(bars.bottom, ime.bottom);

            if (topHeaderView != null) {
                topHeaderView.setPadding(
                        topBase[0] + bars.left,
                        topBase[1] + bars.top,
                        topBase[2] + bars.right,
                        topBase[3]
                );
            }

            if (bottomBarView != null) {
                bottomBarView.setPadding(
                        bottomBase[0] + bars.left,
                        bottomBase[1],
                        bottomBase[2] + bars.right,
                        bottomBase[3] + bottom
                );
            }

            int extraTop = (topHeaderView == null) ? bars.top : 0;
            int extraBottom = (bottomBarView == null) ? bottom : 0;
            applyContentPadding(contentView, contentBase, bars, extraTop, extraBottom);
            applyContentPadding(emptyStateView, emptyBase, bars, extraTop, extraBottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(rootView);
    }

    private static void applyContentPadding(
            View view,
            int[] base,
            Insets bars,
            int extraTop,
            int extraBottom
    ) {
        if (view == null) {
            return;
        }
        view.setPadding(
                base[0] + bars.left,
                base[1] + extraTop,
                base[2] + bars.right,
                base[3] + extraBottom
        );
    }

    private static int[] basePadding(View view) {
        if (view == null) {
            return new int[]{0, 0, 0, 0};
        }
        return new int[]{
                view.getPaddingLeft(),
                view.getPaddingTop(),
                view.getPaddingRight(),
                view.getPaddingBottom()
        };
    }

    /** Lay mau nen dac (ColorDrawable hoac MaterialShapeDrawable) gan nhat, leo len View cha neu trong suot. */
    private static boolean isDarkBackground(View view) {
        return isDarkBackgroundAt(view, 0);
    }

    private static boolean isDarkBackgroundAt(View view, int depth) {
        if (view == null || depth >= 6) {
            return isNightMode(view);
        }
        Drawable background = view.getBackground();
        if (background instanceof ColorDrawable) {
            int color = ((ColorDrawable) background).getColor();
            if (Color.alpha(color) >= 0x80) {
                return ColorUtils.calculateLuminance(color) < 0.5;
            }
        } else if (background instanceof MaterialShapeDrawable) {
            ColorStateList fill = ((MaterialShapeDrawable) background).getFillColor();
            if (fill != null) {
                int color = fill.getDefaultColor();
                if (Color.alpha(color) >= 0x80) {
                    return ColorUtils.calculateLuminance(color) < 0.5;
                }
            }
        } else if (background != null) {
            return isNightMode(view);
        }
        ViewParent parent = view.getParent();
        if (parent instanceof View) {
            return isDarkBackgroundAt((View) parent, depth + 1);
        }
        return isNightMode(view);
    }

    private static boolean isNightMode(View view) {
        if (view == null || view.getResources() == null) {
            return false;
        }
        int nightFlags = view.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return nightFlags == Configuration.UI_MODE_NIGHT_YES;
    }
}
