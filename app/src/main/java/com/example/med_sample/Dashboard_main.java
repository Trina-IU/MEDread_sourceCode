package com.example.med_sample;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.med_sample.fragments.home;
import com.example.med_sample.fragments.profile;
import com.example.med_sample.fragments.scan;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import android.content.Intent;
import android.util.Log;

public class Dashboard_main extends AppCompatActivity {

    private static final String TAG = "Dashboard_main";
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.dashboard_main);

        db = FirebaseFirestore.getInstance();
        // Check maintenance mode on app start and show maintenance screen if enabled
        checkMaintenanceMode();

        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);
        bottomNav.setOnItemSelectedListener(BottomNavigationUtil.getNavListener(this));

        if (savedInstanceState == null) {
            // Check which fragment to open based on intent extras
            if (getIntent().getBooleanExtra("open_profile", false)) {
                getSupportFragmentManager().beginTransaction()
                        .replace(R.id.fragment_container, new profile())
                        .commit();
                bottomNav.setSelectedItemId(R.id.nav_profile);
            } else if (getIntent().getBooleanExtra("open_scan", false)) {
                getSupportFragmentManager().beginTransaction()
                        .replace(R.id.fragment_container, new scan())
                        .commit();
                bottomNav.setSelectedItemId(R.id.nav_scan);
            } else {
                getSupportFragmentManager().beginTransaction()
                        .replace(R.id.fragment_container, new home())
                        .commit();
                bottomNav.setSelectedItemId(R.id.nav_home);
            }
        }
    }

    private void checkMaintenanceMode() {
        DocumentReference doc = FirebaseFirestore.getInstance().collection("app_settings").document("global");
        doc.get().addOnSuccessListener((DocumentSnapshot snapshot) -> {
            if (snapshot != null && snapshot.exists()) {
                Boolean maintenance = snapshot.getBoolean("maintenanceMode");
                if (maintenance != null && maintenance) {
                    Log.d(TAG, "Maintenance mode enabled - redirecting to MaintenanceActivity");
                    startActivity(new Intent(this, MaintenanceActivity.class));
                    finish();
                }
            }
        }).addOnFailureListener(e -> Log.e(TAG, "Failed to read maintenance mode", e));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        BottomNavigationUtil.handlePermissionsResult(requestCode, grantResults, this);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        BottomNavigationUtil.handleActivityResult(requestCode, resultCode, data, this);
    }
}