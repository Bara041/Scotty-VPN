package com.scotty.provpn;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatDelegate;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class App extends Application {
    /** Background work (network, file reading). */
    static final ExecutorService IO = Executors.newCachedThreadPool();
    /** Post UI work from background threads. */
    static final Handler MAIN = new Handler(Looper.getMainLooper());

    @Override
    public void onCreate() {
        super.onCreate();
        Prefs.init(this);
        ServerStore.load(this);
        AppCompatDelegate.setDefaultNightMode(Prefs.getBool(Prefs.DARK, true)
                ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_NO);
        Notif.createChannel(this);
    }
}
