package com.example.med_sample.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.R;
import com.example.med_sample.models.PrescriptionRecord;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

public class PrescriptionHistoryAdapter extends RecyclerView.Adapter<PrescriptionHistoryAdapter.HistoryViewHolder> {
    private List<PrescriptionRecord> prescriptionRecords;
    private SimpleDateFormat dateFormat = new SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault());
    private OnPrescriptionActionListener actionListener;

    public interface OnPrescriptionActionListener {
        void onFlagPrescription(PrescriptionRecord prescription);
        void onDeletePrescription(PrescriptionRecord prescription);
        void onViewDetails(PrescriptionRecord prescription);
    }

    public PrescriptionHistoryAdapter(List<PrescriptionRecord> prescriptionRecords, OnPrescriptionActionListener listener) {
        this.prescriptionRecords = prescriptionRecords;
        this.actionListener = listener;
    }

    public void updateData(List<PrescriptionRecord> newData) {
        this.prescriptionRecords = newData;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_prescription_history, parent, false);
        return new HistoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull HistoryViewHolder holder, int position) {
        PrescriptionRecord record = prescriptionRecords.get(position);

        holder.statusText.setText(record.getStatusIndicator());
        holder.userIdText.setText("User: " + record.getShortUserId());
        holder.timestampText.setText(dateFormat.format(record.getTimestamp()));
        holder.medicationsText.setText(record.getExtractedMedications() != null ?
            record.getExtractedMedications() : "No medications extracted");

        if (record.getOcrAccuracy() != null) {
            holder.accuracyText.setVisibility(View.VISIBLE);
            holder.accuracyText.setText("Accuracy: " + record.getOcrAccuracy());
        } else {
            holder.accuracyText.setVisibility(View.GONE);
        }

        if (record.isFlagged() && record.getFlagReason() != null) {
            holder.flagReasonText.setVisibility(View.VISIBLE);
            holder.flagReasonText.setText("Warning: " + record.getFlagReason());
        } else {
            holder.flagReasonText.setVisibility(View.GONE);
        }

        // Set background color based on status
        int backgroundColor;
        if (record.isFlagged()) {
            backgroundColor = holder.itemView.getContext().getResources().getColor(android.R.color.holo_red_light);
        } else {
            backgroundColor = holder.itemView.getContext().getResources().getColor(android.R.color.white);
        }
        holder.itemView.setBackgroundColor(backgroundColor);

        // Button visibility based on status
        if (record.isFlagged()) {
            holder.flagButton.setVisibility(View.GONE);
        } else {
            holder.flagButton.setVisibility(View.VISIBLE);
        }

        // Click listeners
        holder.flagButton.setOnClickListener(v -> {
            if (actionListener != null) {
                actionListener.onFlagPrescription(record);
            }
        });

        holder.deleteButton.setOnClickListener(v -> {
            if (actionListener != null) {
                actionListener.onDeletePrescription(record);
            }
        });

        holder.itemView.setOnClickListener(v -> {
            if (actionListener != null) {
                actionListener.onViewDetails(record);
            }
        });
    }

    @Override
    public int getItemCount() {
        return prescriptionRecords.size();
    }

    static class HistoryViewHolder extends RecyclerView.ViewHolder {
        TextView statusText, userIdText, timestampText, medicationsText, accuracyText, flagReasonText;
        Button flagButton, deleteButton;

        HistoryViewHolder(@NonNull View itemView) {
            super(itemView);
            statusText = itemView.findViewById(R.id.statusText);
            userIdText = itemView.findViewById(R.id.userIdText);
            timestampText = itemView.findViewById(R.id.timestampText);
            medicationsText = itemView.findViewById(R.id.medicationsText);
            accuracyText = itemView.findViewById(R.id.accuracyText);
            flagReasonText = itemView.findViewById(R.id.flagReasonText);
            flagButton = itemView.findViewById(R.id.flagButton);
            deleteButton = itemView.findViewById(R.id.deleteButton);
        }
    }
}