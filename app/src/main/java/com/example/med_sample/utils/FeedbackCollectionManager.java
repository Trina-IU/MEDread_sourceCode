package com.example.med_sample.utils;

import android.content.Context;
import android.util.Log;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldValue;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Feedback Collection System for statistical analysis and usability validation
 * Based on manuscript requirements for survey + interview feedback and ≥95% satisfaction
 */
public class FeedbackCollectionManager {
    private static final String TAG = "FeedbackCollection";

    private final Context context;
    private final FirebaseFirestore db;
    private final FirebaseAuth auth;

    public FeedbackCollectionManager(Context context) {
        this.context = context;
        this.db = FirebaseFirestore.getInstance();
        this.auth = FirebaseAuth.getInstance();
    }

    /**
     * User feedback model
     */
    public static class UserFeedback {
        private String userId;
        private String userEmail;
        private int overallSatisfaction; // 1-5 scale
        private int easeOfUse; // 1-5 scale
        private int accuracySatisfaction; // 1-5 scale
        private int speedSatisfaction; // 1-5 scale
        private String mostUsefulFeature;
        private String leastUsefulFeature;
        private String improvementSuggestions;
        private List<String> usedFeatures;
        private boolean wouldRecommend;
        private String additionalComments;
        private long timestamp;
        private String version;
        private String deviceInfo;

        public UserFeedback() {
            this.timestamp = System.currentTimeMillis();
        }

        // Getters and setters
        public String getUserId() { return userId; }
        public void setUserId(String userId) { this.userId = userId; }

        public String getUserEmail() { return userEmail; }
        public void setUserEmail(String userEmail) { this.userEmail = userEmail; }

        public int getOverallSatisfaction() { return overallSatisfaction; }
        public void setOverallSatisfaction(int overallSatisfaction) { this.overallSatisfaction = overallSatisfaction; }

        public int getEaseOfUse() { return easeOfUse; }
        public void setEaseOfUse(int easeOfUse) { this.easeOfUse = easeOfUse; }

        public int getAccuracySatisfaction() { return accuracySatisfaction; }
        public void setAccuracySatisfaction(int accuracySatisfaction) { this.accuracySatisfaction = accuracySatisfaction; }

        public int getSpeedSatisfaction() { return speedSatisfaction; }
        public void setSpeedSatisfaction(int speedSatisfaction) { this.speedSatisfaction = speedSatisfaction; }

        public String getMostUsefulFeature() { return mostUsefulFeature; }
        public void setMostUsefulFeature(String mostUsefulFeature) { this.mostUsefulFeature = mostUsefulFeature; }

        public String getLeastUsefulFeature() { return leastUsefulFeature; }
        public void setLeastUsefulFeature(String leastUsefulFeature) { this.leastUsefulFeature = leastUsefulFeature; }

        public String getImprovementSuggestions() { return improvementSuggestions; }
        public void setImprovementSuggestions(String improvementSuggestions) { this.improvementSuggestions = improvementSuggestions; }

        public List<String> getUsedFeatures() { return usedFeatures; }
        public void setUsedFeatures(List<String> usedFeatures) { this.usedFeatures = usedFeatures; }

        public boolean isWouldRecommend() { return wouldRecommend; }
        public void setWouldRecommend(boolean wouldRecommend) { this.wouldRecommend = wouldRecommend; }

        public String getAdditionalComments() { return additionalComments; }
        public void setAdditionalComments(String additionalComments) { this.additionalComments = additionalComments; }

        public long getTimestamp() { return timestamp; }
        public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

        public String getVersion() { return version; }
        public void setVersion(String version) { this.version = version; }

        public String getDeviceInfo() { return deviceInfo; }
        public void setDeviceInfo(String deviceInfo) { this.deviceInfo = deviceInfo; }

        public Map<String, Object> toFirestoreMap() {
            Map<String, Object> data = new HashMap<>();
            data.put("userId", userId);
            data.put("userEmail", userEmail);
            data.put("overallSatisfaction", overallSatisfaction);
            data.put("easeOfUse", easeOfUse);
            data.put("accuracySatisfaction", accuracySatisfaction);
            data.put("speedSatisfaction", speedSatisfaction);
            data.put("mostUsefulFeature", mostUsefulFeature);
            data.put("leastUsefulFeature", leastUsefulFeature);
            data.put("improvementSuggestions", improvementSuggestions);
            data.put("usedFeatures", usedFeatures);
            data.put("wouldRecommend", wouldRecommend);
            data.put("additionalComments", additionalComments);
            data.put("timestamp", FieldValue.serverTimestamp());
            data.put("version", version);
            data.put("deviceInfo", deviceInfo);
            return data;
        }
    }

    /**
     * Usage analytics model
     */
    public static class UsageAnalytics {
        private String userId;
        private String feature;
        private String action;
        private long duration;
        private boolean successful;
        private String errorMessage;
        private Map<String, Object> additionalData;
        private long timestamp;

        public UsageAnalytics() {
            this.timestamp = System.currentTimeMillis();
            this.additionalData = new HashMap<>();
        }

        // Getters and setters
        public String getUserId() { return userId; }
        public void setUserId(String userId) { this.userId = userId; }

        public String getFeature() { return feature; }
        public void setFeature(String feature) { this.feature = feature; }

        public String getAction() { return action; }
        public void setAction(String action) { this.action = action; }

        public long getDuration() { return duration; }
        public void setDuration(long duration) { this.duration = duration; }

        public boolean isSuccessful() { return successful; }
        public void setSuccessful(boolean successful) { this.successful = successful; }

        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

        public Map<String, Object> getAdditionalData() { return additionalData; }
        public void setAdditionalData(Map<String, Object> additionalData) { this.additionalData = additionalData; }

        public long getTimestamp() { return timestamp; }

        public Map<String, Object> toFirestoreMap() {
            Map<String, Object> data = new HashMap<>();
            data.put("userId", userId);
            data.put("feature", feature);
            data.put("action", action);
            data.put("duration", duration);
            data.put("successful", successful);
            data.put("errorMessage", errorMessage);
            data.put("additionalData", additionalData);
            data.put("timestamp", FieldValue.serverTimestamp());
            return data;
        }
    }

    /**
     * Submit user feedback
     */
    public CompletableFuture<Boolean> submitFeedback(UserFeedback feedback) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();

        FirebaseUser user = auth.getCurrentUser();
        if (user != null) {
            feedback.setUserId(user.getUid());
            feedback.setUserEmail(user.getEmail());
        }

        // Add device and app info
        feedback.setDeviceInfo(getDeviceInfo());
        feedback.setVersion(getAppVersion());

        db.collection("user_feedback")
            .add(feedback.toFirestoreMap())
            .addOnSuccessListener(documentReference -> {
                Log.d(TAG, "Feedback submitted successfully: " + documentReference.getId());
                future.complete(true);

                // Update user feedback statistics
                updateFeedbackStatistics(feedback);
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error submitting feedback", e);
                future.complete(false);
            });

        return future;
    }

    /**
     * Log usage analytics
     */
    public void logUsageAnalytics(String feature, String action, long duration, boolean successful, String errorMessage) {
        // Analytics collection has been disabled. Keep method as a no-op so callers
        // don't need to be changed throughout the codebase.
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) return;
        Log.d(TAG, "Analytics disabled - skipping logUsageAnalytics for feature='" + feature + "' action='" + action + "'");
    }

    /**
     * Log OCR scan result for accuracy tracking
     */
    public void logOcrScanResult(String originalText, String correctedText, double confidence, long processingTime, boolean userCorrected) {
        // Analytics collection has been disabled. Keep method as a no-op so callers
        // don't need to be changed throughout the codebase.
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) return;
        Log.d(TAG, "Analytics disabled - skipping logOcrScanResult (originalText length=" + (originalText==null?0:originalText.length()) + ")");
    }

    /**
     * Calculate text accuracy for OCR results
     */
    private double calculateTextAccuracy(String original, String corrected) {
        if (original == null || corrected == null) return 0.0;
        if (original.equals(corrected)) return 100.0;

        // Simple accuracy calculation based on character similarity
        int maxLength = Math.max(original.length(), corrected.length());
        if (maxLength == 0) return 100.0;

        int differences = 0;
        int minLength = Math.min(original.length(), corrected.length());

        for (int i = 0; i < minLength; i++) {
            if (original.charAt(i) != corrected.charAt(i)) {
                differences++;
            }
        }

        differences += Math.abs(original.length() - corrected.length());

        return Math.max(0.0, ((double)(maxLength - differences) / maxLength) * 100.0);
    }

    /**
     * Update feedback statistics
     */
    private void updateFeedbackStatistics(UserFeedback feedback) {
        Map<String, Object> stats = new HashMap<>();
        stats.put("lastUpdated", FieldValue.serverTimestamp());
        stats.put("totalFeedbacks", FieldValue.increment(1));
        stats.put("averageOverallSatisfaction", feedback.getOverallSatisfaction());
        stats.put("averageEaseOfUse", feedback.getEaseOfUse());
        stats.put("averageAccuracySatisfaction", feedback.getAccuracySatisfaction());
        stats.put("averageSpeedSatisfaction", feedback.getSpeedSatisfaction());
        stats.put("recommendationRate", feedback.isWouldRecommend() ? 1 : 0);

        db.collection("app_statistics").document("feedback_summary")
            .set(stats, com.google.firebase.firestore.SetOptions.merge())
            .addOnSuccessListener(aVoid -> Log.d(TAG, "Feedback statistics updated"))
            .addOnFailureListener(e -> Log.e(TAG, "Error updating feedback statistics", e));
    }

    /**
     * Get device information
     */
    private String getDeviceInfo() {
        return android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL +
               " (Android " + android.os.Build.VERSION.RELEASE + ")";
    }

    /**
     * Get app version
     */
    private String getAppVersion() {
        try {
            android.content.pm.PackageInfo pInfo = context.getPackageManager()
                .getPackageInfo(context.getPackageName(), 0);
            return pInfo.versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "Unknown";
        }
    }

    /**
     * Check if user should be prompted for feedback
     */
    public CompletableFuture<Boolean> shouldPromptForFeedback() {
        CompletableFuture<Boolean> future = new CompletableFuture<>();

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            future.complete(false);
            return future;
        }

        // Check if user has already provided feedback recently
        db.collection("user_feedback")
            .whereEqualTo("userId", user.getUid())
            .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(1)
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                if (queryDocumentSnapshots.isEmpty()) {
                    // No previous feedback, should prompt
                    future.complete(true);
                } else {
                    // Check if last feedback was more than 30 days ago
                    long lastFeedbackTime = queryDocumentSnapshots.getDocuments().get(0).getLong("timestamp");
                    long currentTime = System.currentTimeMillis();
                    long thirtyDaysInMs = 30L * 24 * 60 * 60 * 1000; // 30 days in milliseconds

                    future.complete(currentTime - lastFeedbackTime > thirtyDaysInMs);
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error checking feedback history", e);
                future.complete(false);
            });

        return future;
    }

    /**
     * Get feedback statistics for admin dashboard
     */
    public CompletableFuture<Map<String, Object>> getFeedbackStatistics() {
        CompletableFuture<Map<String, Object>> future = new CompletableFuture<>();

        db.collection("app_statistics").document("feedback_summary")
            .get()
            .addOnSuccessListener(documentSnapshot -> {
                if (documentSnapshot.exists()) {
                    future.complete(documentSnapshot.getData());
                } else {
                    future.complete(new HashMap<>());
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error getting feedback statistics", e);
                future.complete(new HashMap<>());
            });

        return future;
    }
}
