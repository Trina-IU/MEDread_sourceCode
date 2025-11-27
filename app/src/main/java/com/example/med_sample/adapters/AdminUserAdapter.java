package com.example.med_sample.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.R;
import com.example.med_sample.models.AdminUserInfo;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import java.text.SimpleDateFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class AdminUserAdapter extends RecyclerView.Adapter<AdminUserAdapter.ViewHolder> {

    private List<AdminUserInfo> usersList;
    private SimpleDateFormat dateFormat;
    private OnUserClickListener clickListener;
    private OnUserDeletedListener deletedListener;

    public interface OnUserClickListener {
        void onUserClick(AdminUserInfo user, int position);
    }

    public interface OnUserDeletedListener {
        void onUserDeleted(AdminUserInfo user, int position);
    }

    public AdminUserAdapter(List<AdminUserInfo> usersList, OnUserClickListener listener) {
        this.usersList = usersList;
        this.dateFormat = new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault());
        this.clickListener = listener;
        setHasStableIds(true);
    }

    // Backwards-compatible constructor used by older callers that don't need click handling
    public AdminUserAdapter(List<AdminUserInfo> usersList) {
        this(usersList, null);
    }

    public void updateUsersList(List<AdminUserInfo> newUsersList) {
        this.usersList = newUsersList;
        notifyDataSetChanged();
    }

    public void setOnUserDeletedListener(OnUserDeletedListener listener) {
        this.deletedListener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_user, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        AdminUserInfo user = usersList.get(position);

        // User basic info
        holder.userEmailText.setText(user.getEmail());
        holder.userNameText.setText(user.getDisplayName() != null ? user.getDisplayName() : "No Name");
        holder.userRoleText.setText(user.getRole() != null ? user.getRole() : "user");

        // Admin indicator
        if (user.isAdmin()) {
            holder.adminIndicator.setVisibility(View.VISIBLE);
            // Use direct background color to avoid ColorStateList inflation issues on some devices
            holder.adminIndicator.setBackgroundTintList(null);
            holder.adminIndicator.setBackgroundColor(0xFFD32F2F); // Red
        } else {
            holder.adminIndicator.setVisibility(View.GONE);
        }

        // Account status
        String status = user.getAccountStatus();
        holder.accountStatusText.setText(status.toUpperCase());
        if ("active".equals(status)) {
            holder.accountStatusText.setTextColor(0xFF4CAF50); // Green
        } else {
            holder.accountStatusText.setTextColor(0xFFFF9800); // Orange
        }

        // Dates
        if (user.getCreatedAt() != null) {
            holder.createdDateText.setText(dateFormat.format(user.getCreatedAt()));
        } else {
            holder.createdDateText.setText("Unknown");
        }

        if (user.getLastLoginAt() != null) {
            holder.lastLoginText.setText(dateFormat.format(user.getLastLoginAt()));
        } else {
            holder.lastLoginText.setText("Never");
        }

        // Statistics
        holder.totalScansText.setText("Scans: " + user.getTotalScans());
        holder.totalMedicationsText.setText("Prescriptions History");

        // User ID for admin reference
        String uid = user.getUid();
        if (uid != null && uid.length() > 8) {
            holder.userIdText.setText(uid.substring(0, 8) + "...");
        } else {
            holder.userIdText.setText(uid != null ? uid : "Unknown");
        }

        // Configure admin toggle button
        if (user.isAdmin()) {
            holder.toggleAdminButton.setText("Remove Admin");
            holder.toggleAdminButton.setBackgroundTintList(null);
            holder.toggleAdminButton.setBackgroundColor(0xFFD32F2F); // Red
            holder.toggleAdminButton.setTextColor(0xFFFFFFFF);
        } else {
            holder.toggleAdminButton.setText("Make Admin");
            holder.toggleAdminButton.setBackgroundTintList(null);
            holder.toggleAdminButton.setBackgroundColor(0xFF4CAF50); // Green
            holder.toggleAdminButton.setTextColor(0xFFFFFFFF);
        }

        // Set click listener for admin toggle
        holder.toggleAdminButton.setOnClickListener(v -> {
            toggleAdminRole(user, position, holder);
        });

        // Set click listener for delete button
        if (holder.deleteButton != null) {
            holder.deleteButton.setOnClickListener(v -> {
                String uidLocal = user.getUid();
                if (uidLocal == null) {
                    Toast.makeText(v.getContext(), "Cannot delete: missing user id", Toast.LENGTH_SHORT).show();
                    return;
                }

                // Confirmation dialog
                new android.app.AlertDialog.Builder(v.getContext())
                    .setTitle("Delete user")
                    .setMessage("Are you sure you want to delete user '" + (user.getDisplayName() != null ? user.getDisplayName() : user.getEmail()) + "'? This cannot be undone.")
                    .setPositiveButton("Delete", (dialog, which) -> {
                        FirebaseFirestore db = FirebaseFirestore.getInstance();
                        db.collection("users").document(uidLocal)
                            .delete()
                            .addOnSuccessListener(aVoid -> {
                                Toast.makeText(v.getContext(), "User deleted", Toast.LENGTH_SHORT).show();
                                int pos = holder.getAdapterPosition();
                                if (pos != RecyclerView.NO_POSITION) {
                                        AdminUserInfo removedUser = usersList.remove(pos);
                                        notifyItemRemoved(pos);
                                        // notify listener so fragment can refresh counters / UI
                                        if (deletedListener != null) {
                                            deletedListener.onUserDeleted(removedUser, pos);
                                        }
                                }
                            })
                            .addOnFailureListener(e -> {
                                Toast.makeText(v.getContext(), "Failed to delete user: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            });
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            });
        }

        // Make totalMedicationsText clickable to open per-user history (admin view)
        holder.totalMedicationsText.setOnClickListener(v -> {
            String uidLocal = user.getUid();
            String displayName = user.getDisplayName();
            if (uidLocal == null) return;

            android.content.Context ctx = v.getContext();
            androidx.fragment.app.FragmentActivity fa = null;
            if (ctx instanceof androidx.fragment.app.FragmentActivity) fa = (androidx.fragment.app.FragmentActivity) ctx;

            if (fa != null) {
                // If there is an admin content container, show fragment there, otherwise open HistoryActivity
                int containerId = fa.getResources().getIdentifier("adminContentContainer", "id", fa.getPackageName());
                if (containerId != 0) {
                    androidx.fragment.app.Fragment frag = com.example.med_sample.fragments.AdminUserHistoryFragment.newInstance(uidLocal, displayName);
                    fa.getSupportFragmentManager()
                        .beginTransaction()
                        .replace(containerId, frag)
                        .addToBackStack(null)
                        .commitAllowingStateLoss();
                    return;
                }
            }

            // Fallback: start HistoryActivity and pass uid as extra
            android.content.Intent intent = new android.content.Intent(ctx, com.example.med_sample.HistoryActivity.class);
            intent.putExtra("user_uid", uidLocal);
            intent.putExtra("user_display_name", displayName);
            ctx.startActivity(intent);
        });
    }

    @Override
    public int getItemCount() {
        return usersList.size();
    }

    @Override
    public long getItemId(int position) {
        AdminUserInfo user = usersList.get(position);
        return user.getUid() != null ? user.getUid().hashCode() : position;
    }

    private void toggleAdminRole(AdminUserInfo user, int position, ViewHolder holder) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        String userId = user.getUid();

        if (userId == null) {
            Toast.makeText(holder.itemView.getContext(),
                "Error: User ID not found", Toast.LENGTH_SHORT).show();
            return;
        }

        boolean newAdminStatus = !user.isAdmin();

        // Update the admin custom claim in Firebase Auth via Cloud Function
        Map<String, Object> data = new HashMap<>();
        data.put("uid", userId);
        data.put("admin", newAdminStatus);

        // Update local data immediately for UI responsiveness
        user.setAdmin(newAdminStatus);
        notifyItemChanged(position);

        // Update in Firestore
        db.collection("users").document(userId)
            .update("admin", newAdminStatus)
            .addOnSuccessListener(aVoid -> {
                String message = newAdminStatus ?
                    "User promoted to admin successfully" :
                    "Admin privileges removed successfully";
                Toast.makeText(holder.itemView.getContext(), message, Toast.LENGTH_SHORT).show();
            })
            .addOnFailureListener(e -> {
                // Revert local change on failure
                user.setAdmin(!newAdminStatus);
                notifyItemChanged(position);
                Toast.makeText(holder.itemView.getContext(),
                    "Failed to update admin status: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
    TextView userEmailText, userNameText, userRoleText;
    View adminIndicator;
    TextView accountStatusText, createdDateText, lastLoginText;
        TextView totalScansText, totalMedicationsText, userIdText;
        com.google.android.material.button.MaterialButton toggleAdminButton;
        com.google.android.material.button.MaterialButton deleteButton;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            userEmailText = itemView.findViewById(R.id.userEmail);
            userNameText = itemView.findViewById(R.id.userNameText);
            userRoleText = itemView.findViewById(R.id.userRoleText);
            adminIndicator = itemView.findViewById(R.id.adminIndicator);
            // accountStatusText is not present in the layout; reuse userStatus TextView instead
            accountStatusText = itemView.findViewById(R.id.userStatus);
            createdDateText = itemView.findViewById(R.id.createdDateText);
            lastLoginText = itemView.findViewById(R.id.lastLoginText);
            totalScansText = itemView.findViewById(R.id.totalScansText);
            totalMedicationsText = itemView.findViewById(R.id.totalMedicationsText);
            userIdText = itemView.findViewById(R.id.userIdText);
            toggleAdminButton = itemView.findViewById(R.id.toggleAdminButton);
            // delete button (may be shown in admin UI)
            deleteButton = itemView.findViewById(R.id.deleteUserButton);
        }
    }
}
