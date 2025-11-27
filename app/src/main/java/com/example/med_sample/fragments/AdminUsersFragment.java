package com.example.med_sample.fragments;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.R;
import com.example.med_sample.adapters.AdminUserAdapter;
import com.example.med_sample.models.AdminUserInfo;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import java.util.ArrayList;
import java.util.List;

public class AdminUsersFragment extends Fragment {
    private static final String TAG = "AdminUsersFragment";

    private RecyclerView usersRecyclerView;
    private AdminUserAdapter userAdapter;
    private List<AdminUserInfo> usersList;
    private TextView totalUsersText, activeUsersText, newUsersText;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        Log.d(TAG, "onCreateView - inflating AdminUsersFragment");
        View view = inflater.inflate(R.layout.fragment_admin_users, container, false);
        usersRecyclerView = view.findViewById(R.id.usersRecyclerView);
        totalUsersText = view.findViewById(R.id.totalUsersText);
        activeUsersText = view.findViewById(R.id.activeUsersText);
        newUsersText = view.findViewById(R.id.newUsersText);

        usersList = new ArrayList<>();
        userAdapter = new AdminUserAdapter(usersList, (user, position) -> {
            // open user history fragment
            AdminUserHistoryFragment frag = AdminUserHistoryFragment.newInstance(user.getUid(), user.getDisplayName());
            // Use the fragment manager to replace the container. The activity exposes the container id in layout.
            getParentFragmentManager().beginTransaction()
                .replace(R.id.adminContentContainer, frag)
                .addToBackStack(null)
                .commitAllowingStateLoss();
        });
        // When adapter deletes a user, reload counts to reflect realtime totals.
        userAdapter.setOnUserDeletedListener((user, position) -> {
            // reload data to recompute counts
            loadUsersData();
        });
        usersRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        usersRecyclerView.setAdapter(userAdapter);

        loadUsersData();

        return view;
    }

    private void loadUsersData() {
        Log.d(TAG, "loadUsersData - starting Firestore query");
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        usersList.clear();

        db.collection("users")
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                Log.d(TAG, "Firestore success - docs=" + queryDocumentSnapshots.size());
                int totalUsers = 0;
                int activeUsers = 0;
                int newUsers = 0;
                long currentTime = System.currentTimeMillis();
                long sevenDaysAgo = currentTime - (7L * 24 * 60 * 60 * 1000);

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
                        if (createdAt.toDate().getTime() > sevenDaysAgo) newUsers++;
                    }

                    Object lastLoginObj = document.get("lastLoginAt");
                    if (lastLoginObj instanceof com.google.firebase.Timestamp) {
                        com.google.firebase.Timestamp lastLogin = (com.google.firebase.Timestamp) lastLoginObj;
                        userInfo.setLastLoginAt(lastLogin.toDate());
                        long thirtyDaysAgo = currentTime - (30L * 24 * 60 * 60 * 1000);
                        if (lastLogin.toDate().getTime() > thirtyDaysAgo) activeUsers++;
                    }

                    Boolean isAdmin = document.getBoolean("isAdmin");
                    userInfo.setAdmin(isAdmin != null && isAdmin);

                    String accountStatus = document.getString("accountStatus");
                    userInfo.setAccountStatus(accountStatus != null ? accountStatus : "active");

                    // --- Timestamps: accept Firestore Timestamp OR numeric millis (Long/Integer)
                    if (userInfo.getCreatedAt() == null) {
                        Object createdNum = document.get("createdAt");
                        if (createdNum == null) createdNum = document.get("created_at");
                        if (createdNum instanceof Number) {
                            long ts = ((Number) createdNum).longValue();
                            userInfo.setCreatedAt(new java.util.Date(ts));
                            if (ts > sevenDaysAgo) newUsers++;
                        }
                    }

                    if (userInfo.getLastLoginAt() == null) {
                        Object lastLoginNum = document.get("lastLoginAt");
                        if (lastLoginNum == null) lastLoginNum = document.get("lastLogin");
                        if (lastLoginNum == null) lastLoginNum = document.get("last_login");
                        if (lastLoginNum instanceof Number) {
                            long ts = ((Number) lastLoginNum).longValue();
                            userInfo.setLastLoginAt(new java.util.Date(ts));
                            long thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000);
                            if (ts > thirtyDaysAgo) activeUsers++;
                        }
                    }

                    // --- Counters: try a few common field names and numeric types
                    Object scansObj = null;
                    scansObj = document.get("totalScans");
                    if (scansObj == null) scansObj = document.get("total_scans");
                    if (scansObj == null) scansObj = document.get("scans");
                    if (scansObj instanceof Number) {
                        userInfo.setTotalScans(((Number) scansObj).intValue());
                    }

                    Object medsObj = null;
                    medsObj = document.get("totalMedications");
                    if (medsObj == null) medsObj = document.get("total_medications");
                    if (medsObj == null) medsObj = document.get("medicationsCount");
                    if (medsObj == null) medsObj = document.get("medications");
                    if (medsObj instanceof Number) {
                        userInfo.setTotalMedications(((Number) medsObj).intValue());
                    }

                    usersList.add(userInfo);
                    totalUsers++;
                }

                if (totalUsersText != null) totalUsersText.setText(String.valueOf(totalUsers));
                if (activeUsersText != null) activeUsersText.setText(String.valueOf(activeUsers));
                if (newUsersText != null) newUsersText.setText(String.valueOf(newUsers));

                userAdapter.updateUsersList(usersList);
                Log.d(TAG, "Loaded users: " + totalUsers);
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error loading users", e);
            });
    }
}
