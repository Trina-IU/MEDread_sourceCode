package com.example.med_sample.models;

import java.util.Date;

public class PrescriptionRecord {
    private String id;
    private String userId;
    private String originalText;
    private String extractedMedications;
    private Date timestamp;
    private boolean isFlagged;
    private String flagReason;
    private String ocrAccuracy;

    public PrescriptionRecord() {
        // Empty constructor required for Firestore
    }

    public PrescriptionRecord(String id, String userId, String originalText, String extractedMedications,
                            Date timestamp, Boolean isFlagged, String flagReason, String ocrAccuracy) {
        this.id = id;
        this.userId = userId;
        this.originalText = originalText;
        this.extractedMedications = extractedMedications;
        this.timestamp = timestamp;
        this.isFlagged = isFlagged != null ? isFlagged : false;
        this.flagReason = flagReason;
        this.ocrAccuracy = ocrAccuracy;
    }

    // Getters and Setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getOriginalText() { return originalText; }
    public void setOriginalText(String originalText) { this.originalText = originalText; }

    public String getExtractedMedications() { return extractedMedications; }
    public void setExtractedMedications(String extractedMedications) { this.extractedMedications = extractedMedications; }

    public Date getTimestamp() { return timestamp; }
    public void setTimestamp(Date timestamp) { this.timestamp = timestamp; }

    public boolean isFlagged() { return isFlagged; }
    public void setFlagged(boolean flagged) { isFlagged = flagged; }

    public String getFlagReason() { return flagReason; }
    public void setFlagReason(String flagReason) { this.flagReason = flagReason; }

    public String getOcrAccuracy() { return ocrAccuracy; }
    public void setOcrAccuracy(String ocrAccuracy) { this.ocrAccuracy = ocrAccuracy; }

    public String getStatusIndicator() {
        if (isFlagged) {
            return "FLAGGED";
        } else {
            return "NORMAL";
        }
    }

    public String getShortUserId() {
        if (userId != null && userId.length() > 8) {
            return userId.substring(0, 8) + "...";
        }
        return userId;
    }
}