package com.example.group12.util;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.RelativeLayout;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.example.group12.DashboardActivity;
import com.example.group12.LibraryActivity;
import com.example.group12.ProfileActivity;
import com.example.group12.R;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.util.ArrayList;
import java.util.List;

/**
 * Helper dung chung cho BottomNavigationView (M3) giua 3 man hinh chinh:
 * DashboardActivity, LibraryActivity, ProfileActivity.
 * Khi chuyen tab, thanh dieu huong duoi cung giu nguyen vi tri (chi chuyen hieu ung
 * chon giua 3 muc), con phan noi dung phia tren truot theo huong trang dich.
 */
public final class BottomNavHelper {

    public static final String EXTRA_FROM_TAB_ID = "extra_bottom_nav_from_tab_id";
    public static final String EXTRA_TO_TAB_ID = "extra_bottom_nav_to_tab_id";

    private static final long TAB_SLIDE_DURATION_MS = 260L;

    private static PendingSnapshot pendingSnapshot;
    private static ValueAnimator activeTabAnimator;

    private static final class PendingSnapshot {
        final int fromTabId;
        final int toTabId;
        final Bitmap bitmap;

        PendingSnapshot(int fromTabId, int toTabId, Bitmap bitmap) {
            this.fromTabId = fromTabId;
            this.toTabId = toTabId;
            this.bitmap = bitmap;
        }
    }

    private BottomNavHelper() {
    }

    public static int getTabIndex(@IdRes int tabId) {
        if (tabId == R.id.navHome) return 0;
        if (tabId == R.id.navLibrary) return 1;
        if (tabId == R.id.navProfile) return 2;
        return -1;
    }

    public static int computeSlideDirectionForIndices(int fromIdx, int toIdx) {
        if (fromIdx < 0 || toIdx < 0 || fromIdx == toIdx) {
            return 0;
        }
        return toIdx > fromIdx ? 1 : -1;
    }

    public static int computeSlideDirection(@IdRes int fromTabId, @IdRes int toTabId) {
        return computeSlideDirectionForIndices(getTabIndex(fromTabId), getTabIndex(toTabId));
    }

    @Nullable
    private static Class<?> resolveActivityClass(@IdRes int tabId) {
        if (tabId == R.id.navHome) {
            return DashboardActivity.class;
        } else if (tabId == R.id.navLibrary) {
            return LibraryActivity.class;
        } else if (tabId == R.id.navProfile) {
            return ProfileActivity.class;
        }
        return null;
    }

    public static void setup(
            Activity activity,
            BottomNavigationView bottomNav,
            @IdRes int selectedItemId
    ) {
        setup(activity, bottomNav, selectedItemId, null);
    }

    public static void setup(
            Activity activity,
            BottomNavigationView bottomNav,
            @IdRes int selectedItemId,
            @Nullable View bottomBarAnchor,
            View... incomingContentViews
    ) {
        if (activity == null || bottomNav == null) {
            return;
        }

        // WindowInsetsHelper da dem bottomNavContainer, tranh double-padding
        ViewCompat.setOnApplyWindowInsetsListener(bottomNav, (v, insets) -> insets);

        Intent launchIntent = activity.getIntent();
        int fromTabId = launchIntent != null ? launchIntent.getIntExtra(EXTRA_FROM_TAB_ID, 0) : 0;
        int toTabId = launchIntent != null ? launchIntent.getIntExtra(EXTRA_TO_TAB_ID, 0) : 0;
        if (launchIntent != null) {
            launchIntent.removeExtra(EXTRA_FROM_TAB_ID);
            launchIntent.removeExtra(EXTRA_TO_TAB_ID);
        }

        int direction = (toTabId == selectedItemId)
                ? computeSlideDirection(fromTabId, selectedItemId)
                : 0;
        Bitmap snapshotBitmap = (direction != 0)
                ? consumePendingSnapshot(fromTabId, selectedItemId)
                : null;
        if (direction == 0) {
            clearPendingSnapshot();
        } else {
            disableWindowOpenTransition(activity);
        }

        final boolean[] programmaticSync = {false};

        boolean animateBottomSelection = direction != 0
                && bottomNav.getMenu().findItem(fromTabId) != null;
        if (animateBottomSelection) {
            // Dat muc cu truoc khi layout de khung hinh dau khop trang truoc, sau do moi chay hieu ung chuyen muc
            bottomNav.setSelectedItemId(fromTabId);
        } else {
            bottomNav.setSelectedItemId(selectedItemId);
        }

        // Material 3 NavigationBarItemView tri hoan cap nhat kich thuoc activeIndicatorView sang onSizeChanged -> post().
        // Neu khong ap dung truoc khi layout dau tien, frame 0 se ve icon/label lech len 6-12px roi AutoTransition keo tut xuong.
        preinitializeActiveIndicators(activity, bottomNav);

        bottomNav.setOnItemSelectedListener(item -> {
            if (programmaticSync[0]) {
                return true;
            }
            int id = item.getItemId();
            if (id == selectedItemId) {
                return true;
            }
            if (resolveActivityClass(id) == null) {
                return false;
            }
            View anchor = bottomBarAnchor != null
                    ? bottomBarAnchor
                    : (bottomNav.getParent() instanceof View ? (View) bottomNav.getParent() : bottomNav);
            navigateTo(activity, selectedItemId, id, anchor);
            // Giu trang thai muc cu tren Activity hien tai, Activity dich se thuc hien chuyen muc muot ma
            return false;
        });

        if (direction != 0) {
            startIncomingUpperSlideTransition(
                    activity,
                    bottomNav,
                    selectedItemId,
                    direction,
                    snapshotBitmap,
                    bottomBarAnchor,
                    programmaticSync,
                    animateBottomSelection,
                    incomingContentViews
            );
        }
    }

    public static void navigateTo(
            Activity activity,
            @IdRes int currentTabId,
            @IdRes int targetTabId
    ) {
        navigateTo(activity, currentTabId, targetTabId, null);
    }

    public static void navigateTo(
            Activity activity,
            @IdRes int currentTabId,
            @IdRes int targetTabId,
            @Nullable View bottomBarAnchor
    ) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (currentTabId == targetTabId) {
            return;
        }
        Class<?> target = resolveActivityClass(targetTabId);
        if (target == null) {
            return;
        }

        cancelActiveAnimator();

        ViewGroup rootGroup = getContentRoot(activity);
        View anchor = bottomBarAnchor != null
                ? bottomBarAnchor
                : activity.findViewById(R.id.bottomNavContainer);
        Bitmap snapshot = captureUpperAreaSnapshot(rootGroup, anchor);
        if (snapshot != null) {
            pendingSnapshot = new PendingSnapshot(currentTabId, targetTabId, snapshot);
        } else {
            clearPendingSnapshot();
        }

        Intent intent = new Intent(activity, target);
        intent.putExtra(EXTRA_FROM_TAB_ID, currentTabId);
        intent.putExtra(EXTRA_TO_TAB_ID, targetTabId);
        intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        activity.startActivity(intent);
        disableWindowOpenTransition(activity);
        disableWindowCloseTransition(activity);
        activity.finish();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            disableLegacyTransition(activity);
        }
    }

    private static void startIncomingUpperSlideTransition(
            Activity activity,
            BottomNavigationView bottomNav,
            @IdRes int selectedItemId,
            int direction,
            @Nullable Bitmap snapshotBitmap,
            @Nullable View bottomBarAnchor,
            boolean[] programmaticSync,
            boolean animateBottomSelection,
            View... incomingContentViews
    ) {
        ViewGroup rootGroup = getContentRoot(activity);
        if (rootGroup == null) {
            if (animateBottomSelection) {
                bottomNav.post(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    programmaticSync[0] = true;
                    bottomNav.setSelectedItemId(selectedItemId);
                    programmaticSync[0] = false;
                });
            }
            return;
        }

        final List<View> animatedViews = new ArrayList<>();
        if (incomingContentViews != null) {
            for (View v : incomingContentViews) {
                if (v != null) {
                    animatedViews.add(v);
                }
            }
        }
        if (animatedViews.isEmpty()) {
            View anchorDirectChild = findDirectChildContaining(rootGroup, bottomBarAnchor != null ? bottomBarAnchor : bottomNav);
            for (int i = 0; i < rootGroup.getChildCount(); i++) {
                View child = rootGroup.getChildAt(i);
                if (child != anchorDirectChild) {
                    animatedViews.add(child);
                }
            }
        }

        final ImageView snapshotView;
        if (snapshotBitmap != null && !snapshotBitmap.isRecycled()) {
            snapshotView = new ImageView(activity);
            snapshotView.setImageBitmap(snapshotBitmap);
            snapshotView.setScaleType(ImageView.ScaleType.FIT_XY);
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    snapshotBitmap.getHeight()
            );
            lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            View anchorDirectChild = findDirectChildContaining(rootGroup, bottomBarAnchor != null ? bottomBarAnchor : bottomNav);
            int insertIndex = anchorDirectChild != null ? rootGroup.indexOfChild(anchorDirectChild) : -1;
            rootGroup.addView(snapshotView, Math.max(0, insertIndex), lp);
        } else {
            snapshotView = null;
        }

        final ValueAnimator[] ownAnimator = {null};
        if (activity instanceof LifecycleOwner) {
            ((LifecycleOwner) activity).getLifecycle().addObserver(new DefaultLifecycleObserver() {
                @Override
                public void onDestroy(@NonNull LifecycleOwner owner) {
                    if (ownAnimator[0] != null) {
                        if (activeTabAnimator == ownAnimator[0]) {
                            activeTabAnimator = null;
                        }
                        ownAnimator[0].cancel();
                        ownAnimator[0] = null;
                    }
                }
            });
        }

        rootGroup.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (ensureActiveIndicatorsSized(bottomNav)) {
                    return false;
                }

                ViewTreeObserver vto = rootGroup.getViewTreeObserver();
                if (vto.isAlive()) {
                    vto.removeOnPreDrawListener(this);
                }

                if (activity.isFinishing() || activity.isDestroyed()) {
                    cleanupSnapshotView(rootGroup, snapshotView);
                    return true;
                }

                final float width = rootGroup.getWidth() > 0
                        ? rootGroup.getWidth()
                        : activity.getResources().getDisplayMetrics().widthPixels;

                for (View v : animatedViews) {
                    v.setTranslationX(direction * width);
                }
                if (snapshotView != null) {
                    snapshotView.setTranslationX(0f);
                }

                if (animateBottomSelection) {
                    bottomNav.post(() -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        programmaticSync[0] = true;
                        bottomNav.setSelectedItemId(selectedItemId);
                        programmaticSync[0] = false;
                    });
                }

                cancelActiveAnimator();
                ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
                animator.setDuration(TAB_SLIDE_DURATION_MS);
                animator.setInterpolator(new FastOutSlowInInterpolator());
                animator.addUpdateListener(anim -> {
                    float p = (float) anim.getAnimatedValue();
                    float incomingTx = direction * width * (1f - p);
                    float outgoingTx = -direction * width * p;
                    for (View v : animatedViews) {
                        v.setTranslationX(incomingTx);
                    }
                    if (snapshotView != null) {
                        snapshotView.setTranslationX(outgoingTx);
                    }
                });
                animator.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        finishCleanup();
                    }

                    @Override
                    public void onAnimationCancel(Animator animation) {
                        finishCleanup();
                    }

                    private void finishCleanup() {
                        if (activeTabAnimator == animator) {
                            activeTabAnimator = null;
                        }
                        if (ownAnimator[0] == animator) {
                            ownAnimator[0] = null;
                        }
                        for (View v : animatedViews) {
                            v.setTranslationX(0f);
                        }
                        cleanupSnapshotView(rootGroup, snapshotView);
                    }
                });
                ownAnimator[0] = animator;
                activeTabAnimator = animator;
                animator.start();
                return true;
            }
        });
    }

    private static void cleanupSnapshotView(@Nullable ViewGroup rootGroup, @Nullable ImageView snapshotView) {
        if (snapshotView == null) return;
        snapshotView.setImageDrawable(null);
        if (rootGroup != null) {
            rootGroup.removeView(snapshotView);
        }
    }

    private static void cancelActiveAnimator() {
        if (activeTabAnimator != null) {
            ValueAnimator running = activeTabAnimator;
            activeTabAnimator = null;
            running.cancel();
        }
    }

    @Nullable
    private static ViewGroup getContentRoot(Activity activity) {
        View content = activity.findViewById(android.R.id.content);
        if (content instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) content;
            if (vg.getChildCount() > 0 && vg.getChildAt(0) instanceof ViewGroup) {
                return (ViewGroup) vg.getChildAt(0);
            }
        }
        return null;
    }

    @Nullable
    private static View findDirectChildContaining(ViewGroup rootGroup, @Nullable View target) {
        View cur = target;
        while (cur != null) {
            ViewParent parent = cur.getParent();
            if (parent == rootGroup) {
                return cur;
            }
            cur = (parent instanceof View) ? (View) parent : null;
        }
        return null;
    }

    private static int getTopInRoot(ViewGroup rootGroup, @Nullable View target) {
        View cur = target;
        int top = 0;
        while (cur != null && cur != rootGroup) {
            top += cur.getTop();
            ViewParent parent = cur.getParent();
            cur = (parent instanceof View) ? (View) parent : null;
        }
        return cur == rootGroup ? top : -1;
    }

    @Nullable
    private static Bitmap captureUpperAreaSnapshot(@Nullable ViewGroup rootGroup, @Nullable View bottomAnchor) {
        if (rootGroup == null || bottomAnchor == null) {
            return null;
        }
        int width = rootGroup.getWidth();
        int bottomNavTop = getTopInRoot(rootGroup, bottomAnchor);
        if (width <= 0 || bottomNavTop <= 0) {
            return null;
        }
        try {
            Bitmap bmp = Bitmap.createBitmap(width, bottomNavTop, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            rootGroup.draw(canvas);
            return bmp;
        } catch (Throwable t) {
            return null;
        }
    }

    @Nullable
    private static Bitmap consumePendingSnapshot(int fromTabId, int toTabId) {
        PendingSnapshot snap = pendingSnapshot;
        pendingSnapshot = null;
        if (snap != null && snap.fromTabId == fromTabId && snap.toTabId == toTabId) {
            return snap.bitmap;
        }
        return null;
    }

    private static void clearPendingSnapshot() {
        pendingSnapshot = null;
    }

    private static void preinitializeActiveIndicators(Activity activity, BottomNavigationView bottomNav) {
        if (!bottomNav.isItemActiveIndicatorEnabled()) {
            return;
        }
        if (bottomNav.getChildCount() == 0 || !(bottomNav.getChildAt(0) instanceof ViewGroup)) {
            return;
        }
        ViewGroup menuView = (ViewGroup) bottomNav.getChildAt(0);
        int visibleCount = 0;
        for (int i = 0; i < menuView.getChildCount(); i++) {
            if (menuView.getChildAt(i).getVisibility() != View.GONE) {
                visibleCount++;
            }
        }
        if (visibleCount <= 0) {
            return;
        }
        int totalWidth = bottomNav.getWidth() > 0
                ? bottomNav.getWidth()
                : activity.getResources().getDisplayMetrics().widthPixels;
        int estItemWidth = Math.max(1, totalWidth / visibleCount);
        int desiredWidth = bottomNav.getItemActiveIndicatorWidth();
        int desiredHeight = bottomNav.getItemActiveIndicatorHeight();
        int marginH = bottomNav.getItemActiveIndicatorMarginHorizontal();
        int targetWidth = Math.max(0, Math.min(desiredWidth, estItemWidth - 2 * marginH));
        if (targetWidth <= 0 || desiredHeight <= 0) {
            return;
        }
        for (int i = 0; i < menuView.getChildCount(); i++) {
            View item = menuView.getChildAt(i);
            View indicator = item.findViewById(com.google.android.material.R.id.navigation_bar_item_active_indicator_view);
            if (indicator != null && indicator.getLayoutParams() != null) {
                ViewGroup.LayoutParams lp = indicator.getLayoutParams();
                if (lp.width != targetWidth || lp.height != desiredHeight) {
                    lp.width = targetWidth;
                    lp.height = desiredHeight;
                    indicator.setLayoutParams(lp);
                }
            }
        }
    }

    private static boolean ensureActiveIndicatorsSized(BottomNavigationView bottomNav) {
        if (!bottomNav.isItemActiveIndicatorEnabled()) {
            return false;
        }
        if (bottomNav.getChildCount() == 0 || !(bottomNav.getChildAt(0) instanceof ViewGroup)) {
            return false;
        }
        int desiredWidth = bottomNav.getItemActiveIndicatorWidth();
        int desiredHeight = bottomNav.getItemActiveIndicatorHeight();
        int marginH = bottomNav.getItemActiveIndicatorMarginHorizontal();
        if (desiredWidth <= 0 || desiredHeight <= 0) {
            return false;
        }
        ViewGroup menuView = (ViewGroup) bottomNav.getChildAt(0);
        boolean adjusted = false;
        for (int i = 0; i < menuView.getChildCount(); i++) {
            View item = menuView.getChildAt(i);
            if (item.getWidth() <= 0) {
                continue;
            }
            View indicator = item.findViewById(com.google.android.material.R.id.navigation_bar_item_active_indicator_view);
            if (indicator != null && indicator.getLayoutParams() != null
                    && (indicator.getWidth() <= 0 || indicator.getHeight() <= 0)) {
                int targetWidth = Math.max(0, Math.min(desiredWidth, item.getWidth() - 2 * marginH));
                ViewGroup.LayoutParams lp = indicator.getLayoutParams();
                lp.width = targetWidth;
                lp.height = desiredHeight;
                indicator.setLayoutParams(lp);
                adjusted = true;
            }
        }
        return adjusted;
    }

    private static void disableWindowOpenTransition(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(
                    Activity.OVERRIDE_TRANSITION_OPEN,
                    R.anim.tab_window_stay,
                    R.anim.tab_window_stay
            );
        } else {
            disableLegacyTransition(activity);
        }
    }

    private static void disableWindowCloseTransition(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(
                    Activity.OVERRIDE_TRANSITION_CLOSE,
                    R.anim.tab_window_stay,
                    R.anim.tab_window_stay
            );
        } else {
            disableLegacyTransition(activity);
        }
    }

    @SuppressWarnings("deprecation")
    private static void disableLegacyTransition(Activity activity) {
        activity.overridePendingTransition(0, 0);
    }
}
