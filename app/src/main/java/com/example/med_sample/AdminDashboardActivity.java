package com.example.med_sample;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.drawerlayout.widget.DrawerLayout;
import com.google.android.material.navigation.NavigationView;
import androidx.core.view.GravityCompat;
// ...existing imports...
import com.example.med_sample.utils.AdminUtils;
import com.example.med_sample.fragments.AdminUsersFragment;
import com.example.med_sample.fragments.AdminSettingsFragment;
// Removed AdminAccuracyFragment and TeachOcrFragment imports since menu items are removed
import com.example.med_sample.activities.MLTrainingActivity;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class AdminDashboardActivity extends AppCompatActivity {
    private static final String TAG = "AdminDashboardActivity";

    private TextView welcomeText;
    // Per-layout: stats and cards were moved into fragments; activity hosts the container only
    private Button logoutButton; // inline navbar buttons moved into navigation drawer
    // content container for swapping admin sub-views
    private View adminContentContainer;
    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private ImageButton menuButton;
    // recent activity list removed; content is controlled by adminContentContainer via drawer
    private ImageButton backButton;

    private FirebaseFirestore db;
    private FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_dashboard);

        db = FirebaseFirestore.getInstance();
        mAuth = FirebaseAuth.getInstance();

    initializeViews();
    checkAdminAccess();
    setupClickListeners();
        // Load default content (Manage Users) into the content container
        loadFragment(new AdminUsersFragment());
        // mark Users nav item active
        if (navigationView != null) navigationView.setCheckedItem(R.id.nav_users);
    }

    private void initializeViews() {
        backButton = findViewById(R.id.backButton);
    welcomeText = findViewById(R.id.welcomeText);
    // Note: per-fragment UI (stats/cards) removed from activity layout

    // hamburger menu in layout; find menuButton
    menuButton = findViewById(R.id.menuButton);

    drawerLayout = findViewById(R.id.drawerLayout);
    navigationView = findViewById(R.id.navigationView);

    adminContentContainer = findViewById(R.id.adminContentContainer);
    }

    private void checkAdminAccess() {
        AdminUtils.checkAdminStatus(new AdminUtils.AdminStatusCallback() {
            @Override
            public void onAdminStatusResult(boolean isAdmin) {
                if (!isAdmin) {
                    Toast.makeText(AdminDashboardActivity.this,
                        "Access denied. Admin privileges required.", Toast.LENGTH_LONG).show();
                    startActivity(new Intent(AdminDashboardActivity.this, Dashboard_main.class));
                    finish();
                } else {
                    Log.d(TAG, "Admin access confirmed");
                    FirebaseUser user = mAuth.getCurrentUser();
                    if (user != null) {
                        welcomeText.setText("Welcome, Admin " +
                            (user.getDisplayName() != null ? user.getDisplayName() : user.getEmail()));
                    }
                }
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Error checking admin status: " + error);
                Toast.makeText(AdminDashboardActivity.this,
                    "Error verifying admin access: " + error, Toast.LENGTH_LONG).show();
                finish();
            }
        });
    }

    // Fragments now manage their own data loading/UI; activity no longer populates stats



    // recent activity removed from this activity; dynamic content now supplied by fragments

    private void setupClickListeners() {
        backButton.setOnClickListener(v -> {
            // If the drawer is open, close it first
            if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.END)) {
                drawerLayout.closeDrawer(GravityCompat.END);
                return;
            }

            // If there are fragments on the back stack, pop to go back to previous content
            FragmentManager fm = getSupportFragmentManager();
            if (fm.getBackStackEntryCount() > 0) {
                fm.popBackStack();
                return;
            }

            // Default behavior: finish the activity
            finish();
        });

        // open drawer when menu/hamburger pressed
        if (menuButton != null) {
            menuButton.setOnClickListener(v -> {
                if (drawerLayout != null) drawerLayout.openDrawer(GravityCompat.END);
            });
        }

        // Navigation is handled exclusively by the drawer. Drawer item selection
        // listener (below) calls loadFragment(...) and updates UI state.

        // NavigationView selection handling
        if (navigationView != null) {
            navigationView.setNavigationItemSelectedListener(item -> {
                int id = item.getItemId();
                Log.d(TAG, "Navigation item selected: id=" + id + " title=" + item.getTitle());
                if (id == R.id.nav_users) {
                    loadFragment(new AdminUsersFragment());
                } else if (id == R.id.nav_settings) {
                    loadFragment(new AdminSettingsFragment());
                // Removed handlers for OCR Accuracy and Teach OCR
                } else if (id == R.id.nav_ml_training) {
                    // Navigate to ML Training Activity
                    startActivity(new Intent(this, MLTrainingActivity.class));
                } else if (id == R.id.nav_logout) {
                    mAuth.signOut();
                    startActivity(new Intent(this, LoginActivity.class));
                    finish();
                    return true;
                }

                // highlight selected and close drawer
                item.setChecked(true);
                if (drawerLayout != null) drawerLayout.closeDrawer(GravityCompat.END);
                return true;
            });
        }

        // Add new activity buttons
        // TODO: Add systemMonitoringButton and prescriptionOversightButton to layout
        /*
        Button systemMonitoringButton = findViewById(R.id.systemMonitoringButton);
        if (systemMonitoringButton != null) {
            systemMonitoringButton.setOnClickListener(v -> {
                startActivity(new Intent(this, SystemMonitoringActivity.class));
            });
        }

        Button prescriptionOversightButton = findViewById(R.id.prescriptionOversightButton);
        if (prescriptionOversightButton != null) {
            prescriptionOversightButton.setOnClickListener(v -> {
                startActivity(new Intent(this, PrescriptionOversightActivity.class));
            });
        }
        */
    }

    private void loadFragment(Fragment fragment) {
        if (adminContentContainer == null) return;
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction ft = fm.beginTransaction();
        ft.replace(R.id.adminContentContainer, fragment);
        ft.commitAllowingStateLoss();
    }
}