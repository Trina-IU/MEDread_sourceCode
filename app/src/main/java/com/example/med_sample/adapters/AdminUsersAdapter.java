package com.example.med_sample.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.R;
import com.example.med_sample.models.UserModel;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AdminUsersAdapter extends RecyclerView.Adapter<AdminUsersAdapter.UserViewHolder> {

    private final List<UserModel> users;
    private final OnUserActionListener listener;

    public interface OnUserActionListener {
        void onUserAction(UserModel user, String action);
    }

    public AdminUsersAdapter(List<UserModel> users, OnUserActionListener listener) {
        this.users = users;
        this.listener = listener;
    }

    @NonNull
    @Override
    public UserViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_user, parent, false);
        return new UserViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull UserViewHolder holder, int position) {
        UserModel user = users.get(position);
        holder.bind(user, listener);
    }

    @Override
    public int getItemCount() {
        return users.size();
    }

    static class UserViewHolder extends RecyclerView.ViewHolder {
        private final TextView emailText;
        private final TextView nameText;
        private final TextView statsText;
        private final TextView statusText;
        private final TextView joinedText;
    private final Button toggleAdminButton;
    private final Button deleteButton;

        public UserViewHolder(@NonNull View itemView) {
            super(itemView);
            emailText = itemView.findViewById(R.id.userEmail);
            nameText = itemView.findViewById(R.id.userName);
            statsText = itemView.findViewById(R.id.userStats);
            statusText = itemView.findViewById(R.id.userStatus);
            joinedText = itemView.findViewById(R.id.userJoined);
            toggleAdminButton = itemView.findViewById(R.id.toggleAdminButton);
            deleteButton = itemView.findViewById(R.id.deleteUserButton);
        }

        public void bind(UserModel user, OnUserActionListener listener) {
            emailText.setText(user.getEmail());
            nameText.setText(user.getDisplayName() != null ? user.getDisplayName() : "No name");

            // Format stats
            double accuracy = user.getTotalScans() > 0 ?
                (user.getAccurateScans() * 100.0 / user.getTotalScans()) : 0;
            statsText.setText(String.format(Locale.getDefault(),
                "Scans: %d | Accuracy: %.1f%%", user.getTotalScans(), accuracy));

            // Status
            statusText.setText(user.isAdmin() ? "ADMIN" : "USER");
            statusText.setTextColor(user.isAdmin() ?
                itemView.getContext().getColor(android.R.color.holo_red_dark) :
                itemView.getContext().getColor(android.R.color.darker_gray));

            // Join date
            SimpleDateFormat dateFormat = new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault());
            joinedText.setText("Joined: " + dateFormat.format(new Date(user.getCreatedAt())));

            // Button text
            toggleAdminButton.setText(user.isAdmin() ? "Remove Admin" : "Make Admin");

            // Click listeners
            toggleAdminButton.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onUserAction(user, "toggle_admin");
                }
            });



            deleteButton.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onUserAction(user, "delete");
                }
            });
        }
    }
}
