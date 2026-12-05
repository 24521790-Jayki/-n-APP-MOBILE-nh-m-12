package com.example.group12.util;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;

import androidx.annotation.IdRes;
import androidx.core.view.ViewCompat;

import com.example.group12.DashboardActivity;
import com.example.group12.LibraryActivity;
import com.example.group12.ProfileActivity;
import com.example.group12.R;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * Helper dung chung cho BottomNavigationView (M3) giua 3 man hinh chinh:
 * DashboardActivity, LibraryActivity, ProfileActivity.
 */
public final class BottomNavHelper {

    private BottomNavHelper() {
    }

    public static void setup(
            Activity activity,
            BottomNavigationView bottomNav,
            @IdRes int selectedItemId
    ) {
        if (activity == null || bottomNav == null) {
            return;
        }
        // WindowInsetsHelper da dem bottomNavContainer, tranh double-padding
        ViewCompat.setOnApplyWindowInsetsListener(bottomNav, (v, insets) -> insets);
        bottomNav.setSelectedItemId(selectedItemId);
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == selectedItemId) {
                return true;
            }
            Class<?> target = null;
            if (id == R.id.navHome) {
                target = DashboardActivity.class;
            } else if (id == R.id.navLibrary) {
                target = LibraryActivity.class;
            } else if (id == R.id.navProfile) {
                target = ProfileActivity.class;
            }
            if (target == null) {
                return false;
            }
            Intent intent = new Intent(activity, target);
            activity.startActivity(intent);
            disableTransitionAnimation(activity);
            activity.finish();
            return true;
        });
    }

    private static void disableTransitionAnimation(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, 0, 0);
        } else {
            disableLegacyTransition(activity);
        }
    }

    @SuppressWarnings("deprecation")
    private static void disableLegacyTransition(Activity activity) {
        activity.overridePendingTransition(0, 0);
    }
}
