package com.example.med_sample.models;

/**
 * Model class for individual accuracy test results
 */
public class AccuracyTestResult {
    private String testCaseName;
    private String category;
    private String expectedText;
    private String actualText;
    private double textAccuracy;
    private double classificationAccuracy;
    private long processingTime;
    private double confidence;
    private boolean passed;

    public AccuracyTestResult() {
        // Default constructor
    }

    // Getters
    public String getTestCaseName() { return testCaseName; }
    public String getCategory() { return category; }
    public String getExpectedText() { return expectedText; }
    public String getActualText() { return actualText; }
    public double getTextAccuracy() { return textAccuracy; }
    public double getClassificationAccuracy() { return classificationAccuracy; }
    public long getProcessingTime() { return processingTime; }
    public double getConfidence() { return confidence; }
    public boolean isPassed() { return passed; }

    // Setters
    public void setTestCaseName(String testCaseName) { this.testCaseName = testCaseName; }
    public void setCategory(String category) { this.category = category; }
    public void setExpectedText(String expectedText) { this.expectedText = expectedText; }
    public void setActualText(String actualText) { this.actualText = actualText; }
    public void setTextAccuracy(double textAccuracy) { this.textAccuracy = textAccuracy; }
    public void setClassificationAccuracy(double classificationAccuracy) { this.classificationAccuracy = classificationAccuracy; }
    public void setProcessingTime(long processingTime) { this.processingTime = processingTime; }
    public void setConfidence(double confidence) { this.confidence = confidence; }
    public void setPassed(boolean passed) { this.passed = passed; }
}
