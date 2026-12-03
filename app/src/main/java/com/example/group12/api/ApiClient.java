
package com.example.group12.api;

import android.content.Context;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class ApiClient {

    private static final String BASE_URL =
            "http://103.195.239.204/api/";

    private static volatile Context appContext;
    private static volatile OkHttpClient okHttpClient;
    private static volatile Retrofit retrofit;
    private static volatile ApiService apiService;

    public static void init(Context context) {
        if (context != null && appContext == null) {
            appContext = context.getApplicationContext();
        }
    }

    public static OkHttpClient getOkHttpClient() {
        if (okHttpClient == null) {
            synchronized (ApiClient.class) {
                if (okHttpClient == null) {
                    okHttpClient = new OkHttpClient.Builder()
                            .connectTimeout(20, TimeUnit.SECONDS)
                            .readTimeout(30, TimeUnit.SECONDS)
                            .writeTimeout(30, TimeUnit.SECONDS)
                            .addInterceptor(chain -> {
                                Request original = chain.request();
                                if (original.header("Authorization") == null && appContext != null) {
                                    String token = new SessionManager(appContext).getToken();
                                    if (token != null && !token.trim().isEmpty()) {
                                        Request authed = original.newBuilder()
                                                .header("Authorization", "Bearer " + token.trim())
                                                .build();
                                        return chain.proceed(authed);
                                    }
                                }
                                return chain.proceed(original);
                            })
                            .build();
                }
            }
        }
        return okHttpClient;
    }

    public static Retrofit getClient() {

        if (retrofit == null) {
            synchronized (ApiClient.class) {
                if (retrofit == null) {
                    retrofit = new Retrofit.Builder()
                            .baseUrl(BASE_URL)
                            .client(getOkHttpClient())
                            .addConverterFactory(
                                    GsonConverterFactory.create()
                            )
                            .build();
                }
            }
        }

        return retrofit;
    }

    public static ApiService getApiService() {

        if (apiService == null) {
            apiService = getClient()
                    .create(ApiService.class);
        }

        return apiService;
    }
}

