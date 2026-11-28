package com.scotty.provpn;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

public class OnboardingActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_onboarding);
        findViewById(R.id.btn_start).setOnClickListener(v -> {
            Prefs.putBool(Prefs.ONBOARDED, true);
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
    }
}
