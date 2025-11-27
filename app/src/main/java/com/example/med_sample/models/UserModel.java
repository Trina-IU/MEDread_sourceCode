package com.example.med_sample.models;

public class UserModel {
    private String userId;
    private String email;
    private String displayName;
    private long createdAt;
    private int totalScans;
    private int accurateScans;
    private boolean isAdmin;

    public UserModel() {
        // Empty constructor for Firebase
    }

    public UserModel(String userId, String email, String displayName, long createdAt,
                    int totalScans, int accurateScans, boolean isAdmin) {
        this.userId = userId;
        this.email = email;
        this.displayName = displayName;
        this.createdAt = createdAt;
        this.totalScans = totalScans;
        this.accurateScans = accurateScans;
        this.isAdmin = isAdmin;
    }

    // Getters
    public String getUserId() {
        return userId;
    }

    public String getEmail() {
        return email;
    }

    public String getDisplayName() {
        return displayName;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public int getTotalScans() {
        return totalScans;
    }

    public int getAccurateScans() {
        return accurateScans;
    }

    public boolean isAdmin() {
        return isAdmin;
    }

    // Setters
    public void setUserId(String userId) {
        this.userId = userId;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public void setTotalScans(int totalScans) {
        this.totalScans = totalScans;
    }

    public void setAccurateScans(int accurateScans) {
        this.accurateScans = accurateScans;
    }

    public void setAdmin(boolean admin) {
        isAdmin = admin;
    }

    // Helper methods
    public double getAccuracyPercentage() {
        return totalScans > 0 ? (accurateScans * 100.0 / totalScans) : 0.0;
    }

    public boolean hasScanned() {
        return totalScans > 0;
    }

    @Override
    public String toString() {
        return "UserModel{" +
                "userId='" + userId + '\'' +
                ", email='" + email + '\'' +
                ", displayName='" + displayName + '\'' +
                ", createdAt=" + createdAt +
                ", totalScans=" + totalScans +
                ", accurateScans=" + accurateScans +
                ", isAdmin=" + isAdmin +
                '}';
    }
}
