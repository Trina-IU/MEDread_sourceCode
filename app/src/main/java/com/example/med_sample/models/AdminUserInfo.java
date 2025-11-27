package com.example.med_sample.models;

import java.util.Date;

/**
 * Model class for admin user information
 */
public class AdminUserInfo {
    private String uid;
    private String email;
    private String displayName;
    private String role;
    private boolean isAdmin;
    private Date createdAt;
    private Date lastLoginAt;
    private String accountStatus;
    private int totalScans;
    private int totalMedications;

    public AdminUserInfo() {
        // Default constructor
    }

    // Getters
    public String getUid() { return uid; }
    public String getEmail() { return email; }
    public String getDisplayName() { return displayName; }
    public String getRole() { return role; }
    public boolean isAdmin() { return isAdmin; }
    public Date getCreatedAt() { return createdAt; }
    public Date getLastLoginAt() { return lastLoginAt; }
    public String getAccountStatus() { return accountStatus; }
    public int getTotalScans() { return totalScans; }
    public int getTotalMedications() { return totalMedications; }

    // Setters
    public void setUid(String uid) { this.uid = uid; }
    public void setEmail(String email) { this.email = email; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public void setRole(String role) { this.role = role; }
    public void setAdmin(boolean admin) { isAdmin = admin; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public void setLastLoginAt(Date lastLoginAt) { this.lastLoginAt = lastLoginAt; }
    public void setAccountStatus(String accountStatus) { this.accountStatus = accountStatus; }
    public void setTotalScans(int totalScans) { this.totalScans = totalScans; }
    public void setTotalMedications(int totalMedications) { this.totalMedications = totalMedications; }
}
