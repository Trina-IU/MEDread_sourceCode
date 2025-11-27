package com.example.med_sample;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.adapters.AdminUserAdapter;
import com.example.med_sample.models.AdminUserInfo;
import com.example.med_sample.utils.AdminUtils;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import java.util.ArrayList;
import java.util.List;

public class AdminUsersActivity extends AppCompatActivity {
    private static final String TAG = "AdminUsersActivity";

    private RecyclerView usersRecyclerView;
    private ProgressBar loadingProgress;
    private TextView totalUsersText, activeUsersText, newUsersText;

    private AdminUserAdapter userAdapter;
    private List<AdminUserInfo> usersList;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_users);

        // Check admin access
        checkAdminAccess();

        initializeComponents();
        setupRecyclerView();
        loadUsersData();
    }

    private void checkAdminAccess() {
        AdminUtils.checkAdminStatus(new AdminUtils.AdminStatusCallback() {
            @Override
            public void onAdminStatusResult(boolean isAdmin) {
                if (!isAdmin) {
                    Toast.makeText(AdminUsersActivity.this,
                        "Access denied. Admin privileges required.", Toast.LENGTH_LONG).show();
                    finish();
                }
            }

            @Override
            public void onError(String error) {
                Toast.makeText(AdminUsersActivity.this,
                    "Error verifying admin access: " + error, Toast.LENGTH_LONG).show();
                finish();
            }
        });
    }

    private void initializeComponents() {
        db = FirebaseFirestore.getInstance();
        usersList = new ArrayList<>();

        usersRecyclerView = findViewById(R.id.usersRecyclerView);
        loadingProgress = findViewById(R.id.loadingProgress);
        totalUsersText = findViewById(R.id.totalUsersText);
        activeUsersText = findViewById(R.id.activeUsersText);
        newUsersText = findViewById(R.id.newUsersText);

        // Back button removed from layout; rely on bottom navigation
    }

    private void setupRecyclerView() {
        userAdapter = new AdminUserAdapter(usersList);
        usersRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        usersRecyclerView.setAdapter(userAdapter);
    }

    private void loadUsersData() {
        loadingProgress.setVisibility(View.VISIBLE);

        db.collection("users")
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                usersList.clear();

                int totalUsers = 0;
                int activeUsers = 0;
                int newUsers = 0;
                long currentTime = System.currentTimeMillis();
                long sevenDaysAgo = currentTime - (7 * 24 * 60 * 60 * 1000); // 7 days in milliseconds

                for (QueryDocumentSnapshot document : queryDocumentSnapshots) {
                    AdminUserInfo userInfo = new AdminUserInfo();
                    userInfo.setUid(document.getId());
                    userInfo.setEmail(document.getString("email"));
                    userInfo.setDisplayName(document.getString("displayName"));
                    userInfo.setRole(document.getString("role"));

                    Object createdAtObj = document.get("createdAt");
                    if (createdAtObj instanceof com.google.firebase.Timestamp) {
                        com.google.firebase.Timestamp createdAt = (com.google.firebase.Timestamp) createdAtObj;
                        userInfo.setCreatedAt(createdAt.toDate());

                        // Check if user is new (created within last 7 days)
                        if (createdAt.toDate().getTime() > sevenDaysAgo) {
                            newUsers++;
                        }
                    }

                    Object lastLoginObj = document.get("lastLoginAt");
                    if (lastLoginObj instanceof com.google.firebase.Timestamp) {
                        com.google.firebase.Timestamp lastLogin = (com.google.firebase.Timestamp) lastLoginObj;
                        userInfo.setLastLoginAt(lastLogin.toDate());

                        // Check if user is active (logged in within last 30 days)
                        long thirtyDaysAgo = currentTime - (30 * 24 * 60 * 60 * 1000);
                        if (lastLogin.toDate().getTime() > thirtyDaysAgo) {
                            activeUsers++;
                        }
                    }

                    Boolean isAdmin = document.getBoolean("isAdmin");
                    userInfo.setAdmin(isAdmin != null && isAdmin);

                    String accountStatus = document.getString("accountStatus");
                    userInfo.setAccountStatus(accountStatus != null ? accountStatus : "active");

                    usersList.add(userInfo);
                    totalUsers++;
                }

                // Update statistics
                totalUsersText.setText(String.valueOf(totalUsers));
                activeUsersText.setText(String.valueOf(activeUsers));
                newUsersText.setText(String.valueOf(newUsers));

                userAdapter.notifyDataSetChanged();
                loadingProgress.setVisibility(View.GONE);

                Log.d(TAG, String.format("Loaded %d users - Active: %d, New: %d",
                    totalUsers, activeUsers, newUsers));
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error loading users", e);
                Toast.makeText(this, "Error loading users: " + e.getMessage(), Toast.LENGTH_LONG).show();
                loadingProgress.setVisibility(View.GONE);
            });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Refresh data when returning to this activity
        loadUsersData();
    }
}
