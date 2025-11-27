package com.example.med_sample.models;

public class FeedbackModel {
    private String feedbackId;
    private String userId;
    private String userEmail;
    private String feedbackText;
    private float rating;
    private String category;
    private long timestamp;

    public FeedbackModel() {
        // Default constructor required for Firestore
    }

    public FeedbackModel(String feedbackId, String userId, String userEmail,
                        String feedbackText, float rating, String category, long timestamp) {
        this.feedbackId = feedbackId;
        this.userId = userId;
        this.userEmail = userEmail;
        this.feedbackText = feedbackText;
        this.rating = rating;
        this.category = category;
        this.timestamp = timestamp;
    }

    // Getters
    public String getFeedbackId() { return feedbackId; }
    public String getUserId() { return userId; }
    public String getUserEmail() { return userEmail; }
    public String getFeedbackText() { return feedbackText; }
    public float getRating() { return rating; }
    public String getCategory() { return category; }
    public long getTimestamp() { return timestamp; }

    // Setters
    public void setFeedbackId(String feedbackId) { this.feedbackId = feedbackId; }
    public void setUserId(String userId) { this.userId = userId; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }
    public void setFeedbackText(String feedbackText) { this.feedbackText = feedbackText; }
    public void setRating(float rating) { this.rating = rating; }
    public void setCategory(String category) { this.category = category; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    public String getFormattedDate() {
        return new java.text.SimpleDateFormat("MMM dd, yyyy HH:mm", java.util.Locale.getDefault())
                .format(new java.util.Date(timestamp));
    }

    public String getRatingStars() {
        StringBuilder stars = new StringBuilder();
        int fullStars = (int) rating;
        boolean hasHalfStar = (rating % 1) >= 0.5;

        for (int i = 0; i < 5; i++) {
            if (i < fullStars) {
                stars.append("★");
            } else if (i == fullStars && hasHalfStar) {
                stars.append("★"); // Use filled star for half star for better visibility
            } else {
                stars.append("☆");
            }
        }
        return stars.toString();
    }
}
