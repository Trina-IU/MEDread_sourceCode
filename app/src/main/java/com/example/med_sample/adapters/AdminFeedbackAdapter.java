package com.example.med_sample.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.R;
import com.example.med_sample.models.FeedbackModel;
import java.util.List;

public class AdminFeedbackAdapter extends RecyclerView.Adapter<AdminFeedbackAdapter.FeedbackViewHolder> {

    private List<FeedbackModel> feedbackList;

    public AdminFeedbackAdapter(List<FeedbackModel> feedbackList) {
        this.feedbackList = feedbackList;
    }

    public void updateFeedbackList(List<FeedbackModel> newFeedbackList) {
        if (newFeedbackList != null) {
            this.feedbackList = newFeedbackList;
            notifyDataSetChanged();
        }
    }

    @NonNull
    @Override
    public FeedbackViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_feedback, parent, false);
        return new FeedbackViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull FeedbackViewHolder holder, int position) {
        if (feedbackList != null && position < feedbackList.size()) {
            FeedbackModel feedback = feedbackList.get(position);
            holder.bind(feedback);
        }
    }

    @Override
    public int getItemCount() {
        return feedbackList != null ? feedbackList.size() : 0;
    }

    static class FeedbackViewHolder extends RecyclerView.ViewHolder {
        private TextView userEmailText, feedbackText, ratingText, categoryText, dateText, starsText;

        public FeedbackViewHolder(@NonNull View itemView) {
            super(itemView);
            userEmailText = itemView.findViewById(R.id.userEmailText);
            feedbackText = itemView.findViewById(R.id.feedbackText);
            ratingText = itemView.findViewById(R.id.ratingText);
            categoryText = itemView.findViewById(R.id.categoryText);
            dateText = itemView.findViewById(R.id.dateText);
            starsText = itemView.findViewById(R.id.starsText);
        }

        public void bind(FeedbackModel feedback) {
            if (feedback == null) return;

            userEmailText.setText(feedback.getUserEmail() != null && !feedback.getUserEmail().isEmpty()
                ? feedback.getUserEmail() : "Anonymous User");
            feedbackText.setText(feedback.getFeedbackText() != null && !feedback.getFeedbackText().trim().isEmpty()
                ? feedback.getFeedbackText() : "No comment provided");
            ratingText.setText(String.format("%.1f", feedback.getRating()));
            categoryText.setText(feedback.getCategory() != null && !feedback.getCategory().isEmpty()
                ? feedback.getCategory() : "General");
            dateText.setText(feedback.getFormattedDate());
            starsText.setText(feedback.getRatingStars());

            // Set text color for rating based on rating value
            int ratingColor;
            if (feedback.getRating() >= 4.0) {
                ratingColor = itemView.getContext().getColor(R.color.success_green);
            } else if (feedback.getRating() >= 3.0) {
                ratingColor = itemView.getContext().getColor(R.color.warning_orange);
            } else {
                ratingColor = itemView.getContext().getColor(R.color.error_red);
            }
            ratingText.setTextColor(ratingColor);
            starsText.setTextColor(ratingColor);
        }
    }
}
