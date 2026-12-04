package com.example.group12.util;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Centralized thread pools for I/O, CPU-bound parsing/pagination, and Main thread callbacks.
 * Prevents ad-hoc ExecutorService leaks across Activities and Repositories.
 */
public final class AppExecutors {

    private static volatile AppExecutors instance;

    private final ExecutorService ioExecutor;
    private final ExecutorService cpuExecutor;
    private final Executor mainExecutor;

    private AppExecutors() {
        this.ioExecutor = Executors.newFixedThreadPool(3);
        int cpuThreads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() - 1));
        this.cpuExecutor = Executors.newFixedThreadPool(cpuThreads);
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        this.mainExecutor = mainHandler::post;
    }

    public static AppExecutors getInstance() {
        if (instance == null) {
            synchronized (AppExecutors.class) {
                if (instance == null) {
                    instance = new AppExecutors();
                }
            }
        }
        return instance;
    }

    public ExecutorService io() {
        return ioExecutor;
    }

    public ExecutorService cpu() {
        return cpuExecutor;
    }

    public Executor main() {
        return mainExecutor;
    }
}
