package com.example.med_sample.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.R;
import com.example.med_sample.models.AccuracyTestResult;
import java.util.List;

public class AccuracyTestAdapter extends RecyclerView.Adapter<AccuracyTestAdapter.ViewHolder> {

    private List<AccuracyTestResult> testResults;

    public AccuracyTestAdapter(List<AccuracyTestResult> testResults) {
        this.testResults = testResults;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_accuracy_test_result, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        AccuracyTestResult result = testResults.get(position);

        holder.testNameText.setText(result.getTestCaseName());
        holder.categoryText.setText(result.getCategory());
        holder.textAccuracyText.setText(String.format("%.1f%%", result.getTextAccuracy()));
        holder.classificationAccuracyText.setText(String.format("%.1f%%", result.getClassificationAccuracy()));
        holder.processingTimeText.setText(String.format("%.2fs", result.getProcessingTime() / 1000.0));
        holder.confidenceText.setText(String.format("%.1f%%", result.getConfidence() * 100));

        // Set status indicator
        if (result.isPassed()) {
            holder.statusIndicator.setText("✓");
            holder.statusIndicator.setTextColor(holder.itemView.getContext().getResources().getColor(android.R.color.holo_green_dark));
        } else {
            holder.statusIndicator.setText("❌");
            holder.statusIndicator.setTextColor(holder.itemView.getContext().getResources().getColor(android.R.color.holo_red_dark));
        }
    }

    @Override
    public int getItemCount() {
        return testResults.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView testNameText, categoryText, textAccuracyText, classificationAccuracyText;
        TextView processingTimeText, confidenceText, statusIndicator;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            testNameText = itemView.findViewById(R.id.testNameText);
            categoryText = itemView.findViewById(R.id.categoryText);
            textAccuracyText = itemView.findViewById(R.id.textAccuracyText);
            classificationAccuracyText = itemView.findViewById(R.id.classificationAccuracyText);
            processingTimeText = itemView.findViewById(R.id.processingTimeText);
            confidenceText = itemView.findViewById(R.id.confidenceText);
            statusIndicator = itemView.findViewById(R.id.statusIndicator);
        }
    }
}
