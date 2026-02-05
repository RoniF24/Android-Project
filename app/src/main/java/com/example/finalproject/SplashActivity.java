package com.example.finalproject;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import androidx.appcompat.app.AppCompatActivity;
import com.google.firebase.auth.FirebaseAuth;

public class SplashActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        // Delay for 3 seconds
        new Handler().postDelayed(() -> {
            FirebaseAuth auth = FirebaseAuth.getInstance();

            // Check if user is already logged in
            if (auth.getCurrentUser() != null) {
                // Go to MainActivity (which hosts HomeFragment)
                startActivity(new Intent(SplashActivity.this, MainActivity.class));
            } else {
                // Go to MainActivity to start NavGraph from Login
                startActivity(new Intent(SplashActivity.this, MainActivity.class));
            }
            finish(); // Close SplashActivity so user can't go back to it
        }, 3000); // 3000 milliseconds = 3 seconds
    }
}