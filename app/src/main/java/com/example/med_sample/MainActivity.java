package com.example.med_sample;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.example.med_sample.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private static final String TAG = "MainActivity";
    private static final int PERMISSIONS_REQUEST_CODE = 1001;
    private SessionManager sessionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // ! Initialize session manager to prevent navigation bugs
        sessionManager = new SessionManager(this);
        
        Log.d(TAG, "onCreate: Starting permission check");
        checkAndRequestPermissions();
    }

    private String[] getRequiredPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13 and above
            return new String[] {
                Manifest.permission.CAMERA,
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.POST_NOTIFICATIONS
            };
        } else {
            // Android 12 and below
            return new String[] {
                Manifest.permission.CAMERA,
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            };
        }
    }

    private void checkAndRequestPermissions() {
        String[] requiredPermissions = getRequiredPermissions();
        List<String> permissionsToRequest = new ArrayList<>();

        for (String permission : requiredPermissions) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(permission);
            }
        }

        if (!permissionsToRequest.isEmpty()) {
            ActivityCompat.requestPermissions(this, permissionsToRequest.toArray(new String[0]), PERMISSIONS_REQUEST_CODE);
        } else {
            proceedWithAppStart();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSIONS_REQUEST_CODE) {
            boolean allGranted = true;
            boolean showSettings = false;
            for (int i = 0; i < permissions.length; i++) {
                if (grantResults[i] != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    // If user checked 'Don't ask again', show settings dialog
                    if (!ActivityCompat.shouldShowRequestPermissionRationale(this, permissions[i])) {
                        showSettings = true;
                    }
                }
            }
            if (allGranted) {
                proceedWithAppStart();
            } else if (showSettings) {
                showPermissionSettingsDialog();
            } else {
                showPermissionDeniedDialog();
            }
        }
    }

    private void showPermissionDeniedDialog() {
        new AlertDialog.Builder(this)
            .setTitle("Permissions Required")
            .setMessage("Some permissions were denied. The app needs these permissions to function properly. Please grant all permissions to continue.")
            .setPositiveButton("Try Again", (dialog, which) -> checkAndRequestPermissions())
            .setCancelable(false)
            .show();
    }

    private void showPermissionSettingsDialog() {
        new AlertDialog.Builder(this)
            .setTitle("Permissions Required")
            .setMessage("Some permissions were permanently denied. Please enable them in app settings.")
            .setPositiveButton("Open Settings", (dialog, which) -> {
                Intent intent = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                intent.setData(android.net.Uri.fromParts("package", getPackageName(), null));
                startActivity(intent);
            })
            .setNegativeButton("Cancel", (dialog, which) -> finish())
            .setCancelable(false)
            .show();
    }

    private void proceedWithAppStart() {
        Log.d(TAG, "Proceeding with app start using SessionManager");
        
        // ! Use SessionManager to handle navigation logic
        if (sessionManager.isLoggedIn()) {
            // ! User is logged in - go directly to appropriate dashboard
            Log.d(TAG, "User is logged in, checking admin status");
            
            // ! Ensure session is updated
            sessionManager.refreshSession();
            
            com.example.med_sample.utils.AdminUtils.checkAdminStatus(new com.example.med_sample.utils.AdminUtils.AdminStatusCallback() {
                @Override
                public void onAdminStatusResult(boolean isAdmin) {
                    Intent intent;
                    if (isAdmin) {
                        Log.d(TAG, "Admin user detected, navigating to AdminDashboard");
                        intent = new Intent(MainActivity.this, AdminDashboardActivity.class);
                    } else {
                        Log.d(TAG, "Regular user, navigating to Dashboard");
                        intent = new Intent(MainActivity.this, Dashboard_main.class);
                    }
                    
                    // ! Clear back stack to prevent returning to MainActivity
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                }

                @Override
                public void onError(String error) {
                    Log.e(TAG, "Error checking admin status: " + error);
                    // Default to regular dashboard for logged-in users
                    Intent intent = new Intent(MainActivity.this, Dashboard_main.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                }
            });
        } else {
            // ! User is not logged in - check if first launch
            if (sessionManager.shouldShowStartPage()) {
                // First launch: Navigate to StartpageActivity
                Log.d(TAG, "First launch, navigating to StartpageActivity");
                sessionManager.completeFirstLaunch();
                startActivity(new Intent(this, StartpageActivity.class));
            } else {
                // Subsequent launches: Navigate to LoginActivity
                Log.d(TAG, "Not first launch, navigating to LoginActivity");
                startActivity(new Intent(this, LoginActivity.class));
            }
            
            finish();
        }
    }
}