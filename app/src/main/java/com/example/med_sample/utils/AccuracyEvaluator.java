package com.example.med_sample.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;
import com.example.med_sample.models.AccuracyTestResult;
import com.google.firebase.firestore.FieldValue;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Comprehensive accuracy evaluation system for OCR performance
 * Based on manuscript requirements: ≥90% accuracy, <3s per scan, ≥85% classification accuracy
 */
public class AccuracyEvaluator {
    private static final String TAG = "AccuracyEvaluator";

    private final Context context;
    private final DualModelOcrHelper ocrHelper;
    private final MedicationTextExtractor textExtractor;

    // Test datasets with ground truth
    private final List<TestCase> testCases;

    public AccuracyEvaluator(Context context) {
        this.context = context;
        this.ocrHelper = new DualModelOcrHelper(context);
        this.textExtractor = new MedicationTextExtractor(context);
        this.testCases = loadTestCases();
    }

    /**
     * Comprehensive evaluation result container
     */
    public static class EvaluationResult {
        private double overallAccuracy;
        private double classificationAccuracy;
        private long averageProcessingTime;
        private int totalTests;
        private int passedTests;
        private List<AccuracyTestResult> detailedResults;
        private Map<String, Double> categoryAccuracies;

        public EvaluationResult() {
            this.detailedResults = new ArrayList<>();
            this.categoryAccuracies = new HashMap<>();
        }

        // Getters
        public double getOverallAccuracy() { return overallAccuracy; }
        public double getClassificationAccuracy() { return classificationAccuracy; }
        public long getAverageProcessingTime() { return averageProcessingTime; }
        public int getTotalTests() { return totalTests; }
        public int getPassedTests() { return passedTests; }
        public List<AccuracyTestResult> getDetailedResults() { return detailedResults; }
        public Map<String, Double> getCategoryAccuracies() { return categoryAccuracies; }

        // Setters
        public void setOverallAccuracy(double overallAccuracy) { this.overallAccuracy = overallAccuracy; }
        public void setClassificationAccuracy(double classificationAccuracy) { this.classificationAccuracy = classificationAccuracy; }
        public void setAverageProcessingTime(long averageProcessingTime) { this.averageProcessingTime = averageProcessingTime; }
        public void setTotalTests(int totalTests) { this.totalTests = totalTests; }
        public void setPassedTests(int passedTests) { this.passedTests = passedTests; }

        public Map<String, Object> toFirestoreMap() {
            Map<String, Object> data = new HashMap<>();
            data.put("overall_accuracy", overallAccuracy);
            data.put("classification_accuracy", classificationAccuracy);
            data.put("average_processing_time", averageProcessingTime);
            data.put("total_tests", totalTests);
            data.put("passed_tests", passedTests);
            data.put("timestamp", FieldValue.serverTimestamp());
            data.put("category_accuracies", categoryAccuracies);
            data.put("meets_manuscript_targets",
                overallAccuracy >= 90.0 && averageProcessingTime <= 3000 && classificationAccuracy >= 85.0);
            return data;
        }
    }

    /**
     * Test case with ground truth data
     */
    private static class TestCase {
        String imagePath;
        String expectedText;
        String expectedMedicine;
        String expectedDosage;
        String expectedFrequency;
        String expectedInstructions;
        String category; // e.g., "handwritten", "printed", "prescription_pad", "bottle_label"

        TestCase(String imagePath, String expectedText, String expectedMedicine,
                String expectedDosage, String expectedFrequency, String expectedInstructions, String category) {
            this.imagePath = imagePath;
            this.expectedText = expectedText;
            this.expectedMedicine = expectedMedicine;
            this.expectedDosage = expectedDosage;
            this.expectedFrequency = expectedFrequency;
            this.expectedInstructions = expectedInstructions;
            this.category = category;
        }
    }

    /**
     * Runs comprehensive OCR accuracy evaluation
     */
    public EvaluationResult runComprehensiveEvaluation() {
        Log.d(TAG, "Starting comprehensive accuracy evaluation");

        EvaluationResult result = new EvaluationResult();
        List<AccuracyTestResult> detailedResults = new ArrayList<>();
        Map<String, List<Double>> categoryScores = new HashMap<>();

        long totalProcessingTime = 0;
        int totalTests = 0;
        int passedTests = 0;
        int classificationPassed = 0;

        for (TestCase testCase : testCases) {
            try {
                Log.d(TAG, "Testing: " + testCase.imagePath);

                // Load test image
                Bitmap testImage = loadTestImage(testCase.imagePath);
                if (testImage == null) {
                    Log.w(TAG, "Could not load test image: " + testCase.imagePath);
                    continue;
                }

                // Measure processing time
                long startTime = System.currentTimeMillis();

                // Perform OCR with callback handling
                CountDownLatch latch = new CountDownLatch(1);
                final String[] ocrResult = {""};
                final double[] confidence = {0.0};

                ocrHelper.performOcr(testImage, new DualModelOcrHelper.OcrCallback() {
                    @Override
                    public void onSuccess(DualModelOcrHelper.OcrResult result) {
                        ocrResult[0] = result.text;
                        confidence[0] = result.confidence;
                        latch.countDown();
                    }

                    @Override
                    public void onError(String error) {
                        Log.e(TAG, "OCR error for test case: " + testCase.imagePath + ": " + error);
                        latch.countDown();
                    }
                });

                // Wait for OCR completion
                latch.await();
                long processingTime = System.currentTimeMillis() - startTime;
                totalProcessingTime += processingTime;

                // Extract structured information
                MedicationTextExtractor.MedicationInfo extractedInfo =
                    textExtractor.extractMedicationInfo(ocrResult[0]);

                // Calculate accuracies
                double textAccuracy = calculateTextAccuracy(ocrResult[0], testCase.expectedText);
                double classificationAccuracy = calculateClassificationAccuracy(extractedInfo, testCase);

                // Create detailed result
                AccuracyTestResult testResult = new AccuracyTestResult();
                testResult.setTestCaseName(testCase.imagePath);
                testResult.setCategory(testCase.category);
                testResult.setExpectedText(testCase.expectedText);
                testResult.setActualText(ocrResult[0]);
                testResult.setTextAccuracy(textAccuracy);
                testResult.setClassificationAccuracy(classificationAccuracy);
                testResult.setProcessingTime(processingTime);
                testResult.setConfidence(confidence[0]);
                testResult.setPassed(textAccuracy >= 80.0 && processingTime <= 3000); // 80% threshold for individual tests

                detailedResults.add(testResult);

                // Update category scores
                categoryScores.computeIfAbsent(testCase.category, k -> new ArrayList<>()).add(textAccuracy);

                totalTests++;
                if (testResult.isPassed()) passedTests++;
                if (classificationAccuracy >= 85.0) classificationPassed++;

            } catch (Exception e) {
                Log.e(TAG, "Error processing test case: " + testCase.imagePath, e);
            }
        }

        // Calculate overall results
        double overallAccuracy = detailedResults.stream()
            .mapToDouble(AccuracyTestResult::getTextAccuracy)
            .average().orElse(0.0);

        double avgClassificationAccuracy = detailedResults.stream()
            .mapToDouble(AccuracyTestResult::getClassificationAccuracy)
            .average().orElse(0.0);

        long avgProcessingTime = totalTests > 0 ? totalProcessingTime / totalTests : 0;

        // Calculate category accuracies
        Map<String, Double> categoryAccuracies = new HashMap<>();
        for (Map.Entry<String, List<Double>> entry : categoryScores.entrySet()) {
            double avgAccuracy = entry.getValue().stream()
                .mapToDouble(Double::doubleValue)
                .average().orElse(0.0);
            categoryAccuracies.put(entry.getKey(), avgAccuracy);
        }

        // Set results
        result.setOverallAccuracy(overallAccuracy);
        result.setClassificationAccuracy(avgClassificationAccuracy);
        result.setAverageProcessingTime(avgProcessingTime);
        result.setTotalTests(totalTests);
        result.setPassedTests(passedTests);
        result.detailedResults = detailedResults;
        result.categoryAccuracies = categoryAccuracies;

        Log.d(TAG, String.format("Evaluation completed - Overall: %.1f%%, Classification: %.1f%%, Avg Time: %dms",
            overallAccuracy, avgClassificationAccuracy, avgProcessingTime));

        return result;
    }

    /**
     * Calculate text accuracy using edit distance
     */
    private double calculateTextAccuracy(String actual, String expected) {
        if (expected == null || expected.isEmpty()) {
            return actual == null || actual.isEmpty() ? 100.0 : 0.0;
        }

        if (actual == null || actual.isEmpty()) {
            return 0.0;
        }

        // Normalize strings for comparison
        String normalizedActual = actual.toLowerCase().replaceAll("[^a-z0-9\\s]", "").trim();
        String normalizedExpected = expected.toLowerCase().replaceAll("[^a-z0-9\\s]", "").trim();

        // Calculate Levenshtein distance
        int distance = levenshteinDistance(normalizedActual, normalizedExpected);
        int maxLength = Math.max(normalizedActual.length(), normalizedExpected.length());

        if (maxLength == 0) return 100.0;

        double accuracy = ((double)(maxLength - distance) / maxLength) * 100.0;
        return Math.max(0.0, accuracy);
    }

    /**
     * Calculate classification accuracy for structured extraction
     */
    private double calculateClassificationAccuracy(MedicationTextExtractor.MedicationInfo actual, TestCase expected) {
        int correctFields = 0;
        int totalFields = 4; // medicine, dosage, frequency, instructions

        if (isFieldMatch(actual.getMedicineName(), expected.expectedMedicine)) correctFields++;
        if (isFieldMatch(actual.getDosage(), expected.expectedDosage)) correctFields++;
        if (isFieldMatch(actual.getFrequency(), expected.expectedFrequency)) correctFields++;
        if (isFieldMatch(actual.getInstructions(), expected.expectedInstructions)) correctFields++;

        return ((double) correctFields / totalFields) * 100.0;
    }

    /**
     * Check if extracted field matches expected field
     */
    private boolean isFieldMatch(String actual, String expected) {
        if (expected == null || expected.isEmpty()) {
            return actual == null || actual.isEmpty();
        }

        if (actual == null || actual.isEmpty()) {
            return false;
        }

        // Normalize and check similarity
        String normalizedActual = actual.toLowerCase().trim();
        String normalizedExpected = expected.toLowerCase().trim();

        // Exact match
        if (normalizedActual.equals(normalizedExpected)) {
            return true;
        }

        // Contains match (for partial extractions)
        if (normalizedActual.contains(normalizedExpected) || normalizedExpected.contains(normalizedActual)) {
            return true;
        }

        // Similarity threshold (80% similar)
        double similarity = calculateSimilarity(normalizedActual, normalizedExpected);
        return similarity >= 0.8;
    }

    /**
     * Calculate string similarity
     */
    private double calculateSimilarity(String s1, String s2) {
        int distance = levenshteinDistance(s1, s2);
        int maxLength = Math.max(s1.length(), s2.length());
        if (maxLength == 0) return 1.0;
        return 1.0 - ((double) distance / maxLength);
    }

    /**
     * Calculate Levenshtein distance between two strings
     */
    private int levenshteinDistance(String s1, String s2) {
        int[][] dp = new int[s1.length() + 1][s2.length() + 1];

        for (int i = 0; i <= s1.length(); i++) {
            dp[i][0] = i;
        }

        for (int j = 0; j <= s2.length(); j++) {
            dp[0][j] = j;
        }

        for (int i = 1; i <= s1.length(); i++) {
            for (int j = 1; j <= s2.length(); j++) {
                if (s1.charAt(i - 1) == s2.charAt(j - 1)) {
                    dp[i][j] = dp[i - 1][j - 1];
                } else {
                    dp[i][j] = 1 + Math.min(Math.min(dp[i - 1][j], dp[i][j - 1]), dp[i - 1][j - 1]);
                }
            }
        }

        return dp[s1.length()][s2.length()];
    }

    /**
     * Load test image from assets
     */
    private Bitmap loadTestImage(String imagePath) {
        try {
            InputStream inputStream = context.getAssets().open("test_images/" + imagePath);
            return BitmapFactory.decodeStream(inputStream);
        } catch (IOException e) {
            Log.e(TAG, "Error loading test image: " + imagePath, e);
            return null;
        }
    }

    /**
     * Load predefined test cases with ground truth
     */
    private List<TestCase> loadTestCases() {
        List<TestCase> cases = new ArrayList<>();

        // Sample test cases - in real implementation, these would be loaded from assets or database
        cases.add(new TestCase(
            "prescription_1.jpg",
            "Amoxicillin 500mg Take 1 capsule 3 times daily with food",
            "Amoxicillin",
            "500mg",
            "3 times daily",
            "Take with food",
            "printed_prescription"
        ));

        cases.add(new TestCase(
            "handwritten_1.jpg",
            "Ibuprofen 200mg 2 tablets every 6 hours as needed for pain",
            "Ibuprofen",
            "200mg",
            "every 6 hours as needed",
            "for pain",
            "handwritten"
        ));

        cases.add(new TestCase(
            "bottle_label_1.jpg",
            "Lisinopril 10mg Take one tablet daily in morning",
            "Lisinopril",
            "10mg",
            "once daily",
            "Take in morning",
            "bottle_label"
        ));

        // Add more test cases as needed
        return cases;
    }

    public void close() {
        if (ocrHelper != null) {
            // Clean up OCR helper if needed
        }
    }
}
