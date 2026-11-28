package com.scotty.provpn;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.view.animation.DecelerateInterpolator;
import android.widget.ProgressBar;

import androidx.appcompat.app.AppCompatActivity;

public class SplashActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_splash);
        ProgressBar pb = findViewById(R.id.splash_progress);
        ObjectAnimator a = ObjectAnimator.ofInt(pb, "progress", 0, 1000);
        a.setDuration(1800);
        a.setInterpolator(new DecelerateInterpolator());
        a.start();
        App.MAIN.postDelayed(() -> {
            if (isFinishing()) return;
            Class<?> next = Prefs.getBool(Prefs.ONBOARDED, false) ? MainActivity.class : OnboardingActivity.class;
            startActivity(new Intent(this, next));
            finish();
        }, 2000);
    }
}
