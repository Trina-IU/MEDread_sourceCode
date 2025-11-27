package com.example.med_sample.data.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import java.util.HashMap;
import java.util.Map;

@Entity(tableName = "medications")
public class Medication {
    @PrimaryKey
    @NonNull
    private String id;
    private String name;
    private String dosage;
    private String frequency;
    private String startDate;
    private String endDate;
    private String instructions;
    private boolean taken;
    private String userId;
    private long timestamp;
    private boolean isSynced;
    private String genericName;
    private String standardDosage;
    private String date;  // For scheduling
    private long scheduledTime;  // For scheduling
    private boolean isDeleted;  // For soft delete
    private String intakeSchedule;  // For scheduling
    private long time;  // For time tracking
    private int durationInDays;  // Duration of prescription in days
    private boolean isCompleted;  // Whether the prescription is completed
    private String completionDate;  // Date when the prescription was completed

    // Empty constructor required for Room
    public Medication() {
    }

    @Ignore
    public Medication(String id, String name, String dosage, String frequency,
                      String startDate, String endDate, String instructions,
                      boolean taken, String userId) {
        this.id = id;
        this.name = name;
        this.dosage = dosage;
        this.frequency = frequency;
        this.startDate = startDate;
        this.endDate = endDate;
        this.instructions = instructions;
        this.taken = taken;
        this.userId = userId;
        this.timestamp = System.currentTimeMillis();
        this.isSynced = false;
        this.isDeleted = false;
    }

    @Ignore
    public Medication(String id, String name, String genericName, String dosage,
                      String standardDosage, String instructions, String contraindications) {
        this.id = id;
        this.name = name;
        this.genericName = genericName;
        this.dosage = dosage;
        this.standardDosage = standardDosage;
        this.instructions = instructions;
        this.timestamp = System.currentTimeMillis();
        this.isSynced = false;
        this.isDeleted = false;
    }

    @Ignore
    public Medication(String id, String name, String intakeSchedule, long time, int durationInDays) {
        this.id = id;
        this.name = name;
        this.intakeSchedule = intakeSchedule;
        this.time = time;
        this.durationInDays = durationInDays;
        this.timestamp = System.currentTimeMillis();
        this.isSynced = false;
        this.isDeleted = false;
        this.isCompleted = false;
    }

    // Getters and setters
    @NonNull
    public String getId() { return id; }
    public void setId(@NonNull String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDosage() { return dosage; }
    public void setDosage(String dosage) { this.dosage = dosage; }

    public String getFrequency() { return frequency; }
    public void setFrequency(String frequency) { this.frequency = frequency; }

    public String getStartDate() { return startDate; }
    public void setStartDate(String startDate) { this.startDate = startDate; }

    public String getEndDate() { return endDate; }
    public void setEndDate(String endDate) { this.endDate = endDate; }

    public String getInstructions() { return instructions; }
    public void setInstructions(String instructions) { this.instructions = instructions; }

    public boolean isTaken() { return taken; }
    public void setTaken(boolean taken) { this.taken = taken; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    public boolean isSynced() { return isSynced; }
    public void setSynced(boolean synced) { isSynced = synced; }

    public String getGenericName() { return genericName; }
    public void setGenericName(String genericName) { this.genericName = genericName; }

    public String getStandardDosage() { return standardDosage; }
    public void setStandardDosage(String standardDosage) { this.standardDosage = standardDosage; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public long getScheduledTime() { return scheduledTime; }
    public void setScheduledTime(long scheduledTime) { this.scheduledTime = scheduledTime; }

    public boolean isDeleted() { return isDeleted; }
    public void setDeleted(boolean deleted) { isDeleted = deleted; }

    public String getIntakeSchedule() { return intakeSchedule; }
    public void setIntakeSchedule(String intakeSchedule) { this.intakeSchedule = intakeSchedule; }

    public long getTime() { return time; }
    public void setTime(long time) { this.time = time; }

    public int getDurationInDays() { return durationInDays; }
    public void setDurationInDays(int durationInDays) { this.durationInDays = durationInDays; }

    public boolean isCompleted() { return isCompleted; }
    public void setCompleted(boolean completed) { isCompleted = completed; }

    public String getCompletionDate() { return completionDate; }
    public void setCompletionDate(String completionDate) { this.completionDate = completionDate; }

    public void setLastUpdated(long lastUpdated) {
        this.timestamp = lastUpdated;
    }

    public long getLastUpdated() {
        return this.timestamp;
    }

    // Convert to HashMap for Firebase
    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("id", id);
        map.put("name", name);
        map.put("dosage", dosage);
        map.put("frequency", frequency);
        map.put("startDate", startDate);
        map.put("endDate", endDate);
        map.put("instructions", instructions);
        map.put("taken", taken);
        map.put("userId", userId);
        map.put("timestamp", timestamp);
        map.put("isSynced", isSynced);
        map.put("genericName", genericName);
        map.put("standardDosage", standardDosage);
        map.put("date", date);
        map.put("scheduledTime", scheduledTime);
        map.put("isDeleted", isDeleted);
        map.put("intakeSchedule", intakeSchedule);
        map.put("time", time);
        map.put("durationInDays", durationInDays);
        map.put("isCompleted", isCompleted);
        map.put("completionDate", completionDate);
        return map;
    }
}