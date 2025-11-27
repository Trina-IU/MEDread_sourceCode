package com.example.med_sample.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.R;
import com.example.med_sample.models.SystemLogEntry;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

public class SystemLogAdapter extends RecyclerView.Adapter<SystemLogAdapter.LogViewHolder> {
    private List<SystemLogEntry> logEntries;
    private SimpleDateFormat dateFormat = new SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault());

    public SystemLogAdapter(List<SystemLogEntry> logEntries) {
        this.logEntries = logEntries;
    }

    @NonNull
    @Override
    public LogViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_system_log, parent, false);
        return new LogViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull LogViewHolder holder, int position) {
        SystemLogEntry entry = logEntries.get(position);

        holder.levelText.setText(entry.getFormattedLevel());
        holder.messageText.setText(entry.getMessage());
        holder.componentText.setText(entry.getComponent() != null ? entry.getComponent() : "System");
        holder.timestampText.setText(dateFormat.format(entry.getTimestamp()));

        if (entry.getUserId() != null && !entry.getUserId().isEmpty()) {
            holder.userIdText.setVisibility(View.VISIBLE);
            holder.userIdText.setText("User: " + entry.getUserId().substring(0, Math.min(8, entry.getUserId().length())) + "...");
        } else {
            holder.userIdText.setVisibility(View.GONE);
        }

        // Set background color based on log level
        int backgroundColor;
        switch (entry.getLevel()) {
            case "ERROR":
                backgroundColor = holder.itemView.getContext().getResources().getColor(android.R.color.holo_red_light);
                break;
            case "WARNING":
                backgroundColor = holder.itemView.getContext().getResources().getColor(android.R.color.holo_orange_light);
                break;
            case "INFO":
                backgroundColor = holder.itemView.getContext().getResources().getColor(android.R.color.holo_blue_light);
                break;
            default:
                backgroundColor = holder.itemView.getContext().getResources().getColor(android.R.color.white);
        }
        holder.itemView.setBackgroundColor(backgroundColor);
    }

    @Override
    public int getItemCount() {
        return logEntries.size();
    }

    static class LogViewHolder extends RecyclerView.ViewHolder {
        TextView levelText, messageText, componentText, timestampText, userIdText;

        LogViewHolder(@NonNull View itemView) {
            super(itemView);
            levelText = itemView.findViewById(R.id.levelText);
            messageText = itemView.findViewById(R.id.messageText);
            componentText = itemView.findViewById(R.id.componentText);
            timestampText = itemView.findViewById(R.id.timestampText);
            userIdText = itemView.findViewById(R.id.userIdText);
        }
    }
}