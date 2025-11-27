package com.example.med_sample.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.R;
import com.example.med_sample.utils.DrugSafetyManager;
import java.util.List;

public class InteractionAlertAdapter extends RecyclerView.Adapter<InteractionAlertAdapter.ViewHolder> {

    private List<DrugSafetyManager.InteractionAlert> interactions;

    public InteractionAlertAdapter(List<DrugSafetyManager.InteractionAlert> interactions) {
        this.interactions = interactions;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_interaction_alert, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        DrugSafetyManager.InteractionAlert interaction = interactions.get(position);

        holder.drugPairText.setText(interaction.getDrug1() + " + " + interaction.getDrug2());
        holder.severityText.setText(interaction.getSeverity().toUpperCase());
        holder.descriptionText.setText(interaction.getDescription());
        holder.recommendationText.setText(interaction.getRecommendation());

        // Set severity color
        int severityColor;
        switch (interaction.getSeverity().toLowerCase()) {
            case "severe":
                severityColor = holder.itemView.getContext().getResources().getColor(android.R.color.holo_red_dark);
                break;
            case "moderate":
                severityColor = holder.itemView.getContext().getResources().getColor(android.R.color.holo_orange_dark);
                break;
            default:
                severityColor = holder.itemView.getContext().getResources().getColor(android.R.color.holo_blue_dark);
                break;
        }

        holder.severityText.setTextColor(severityColor);
    }

    @Override
    public int getItemCount() {
        return interactions.size();
    }

    public void updateInteractions(List<DrugSafetyManager.InteractionAlert> newInteractions) {
        this.interactions = newInteractions;
        notifyDataSetChanged();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView drugPairText, severityText, descriptionText, recommendationText;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            drugPairText = itemView.findViewById(R.id.drugPairText);
            severityText = itemView.findViewById(R.id.severityText);
            descriptionText = itemView.findViewById(R.id.descriptionText);
            recommendationText = itemView.findViewById(R.id.recommendationText);
        }
    }
}
