package com.example.med_sample.models;

import java.util.Date;

public class SystemLogEntry {
    private String id;
    private String level;
    private String message;
    private String component;
    private Date timestamp;
    private String userId;
    private String stackTrace;
    private String errorCode;

    public SystemLogEntry() {
        // Empty constructor required for Firestore
    }

    public SystemLogEntry(String id, String level, String message, String component, Date timestamp, String userId) {
        this.id = id;
        this.level = level;
        this.message = message;
        this.component = component;
        this.timestamp = timestamp;
        this.userId = userId;
    }

    // Getters and Setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getComponent() { return component; }
    public void setComponent(String component) { this.component = component; }

    public Date getTimestamp() { return timestamp; }
    public void setTimestamp(Date timestamp) { this.timestamp = timestamp; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getStackTrace() { return stackTrace; }
    public void setStackTrace(String stackTrace) { this.stackTrace = stackTrace; }

    public String getErrorCode() { return errorCode; }
    public void setErrorCode(String errorCode) { this.errorCode = errorCode; }

    public String getFormattedLevel() {
        switch (level) {
            case "ERROR": return "🔴 ERROR";
            case "WARNING": return "🟡 WARNING";
            case "INFO": return "🔵 INFO";
            case "DEBUG": return "⚪ DEBUG";
            default: return "❓ " + level;
        }
    }
}