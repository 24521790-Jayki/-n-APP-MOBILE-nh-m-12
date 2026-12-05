package com.example.group12;

import android.app.Application;
import android.util.Log;

import com.example.group12.api.ApiClient;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.LanguageManager;
import com.google.android.material.color.DynamicColors;

// Application class quan ly lifecycle toan app
public class TramDocApplication extends Application {

    private static final String TAG = "TramDocApplication";

    @Override
    public void onCreate() {
        super.onCreate();
        DynamicColors.applyToActivitiesIfAvailable(this);
        LanguageManager.applySavedLanguage(this);
        ApiClient.init(this);
        Log.d(TAG, "Application onCreate");
    }

    @Override
    public void onTerminate() {
        super.onTerminate();
        Log.d(TAG, "Application onTerminate");
    }
}
