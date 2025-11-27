package com.example.med_sample.ml;

import android.graphics.Bitmap;
import android.util.Log;

import java.util.*;

/**
 * Confidence Calculator for OCR Results
 *
 * Calculates confidence scores based on multiple factors:
 * - Text consistency and patterns
 * - Medical vocabulary matching
 * - Image quality indicators
 * - Historical accuracy data
 */
public class ConfidenceCalculator {
    private static final String TAG = "ConfidenceCalculator";

    // Confidence weights
    private static final double VOCABULARY_WEIGHT = 0.3;
    private static final double PATTERN_WEIGHT = 0.2;
    private static final double LENGTH_WEIGHT = 0.1;
    private static final double IMAGE_QUALITY_WEIGHT = 0.2;
    private static final double CONSISTENCY_WEIGHT = 0.2;

    // Medical text patterns
    private static final Set<String> MEDICAL_INDICATORS = new HashSet<>(Arrays.asList(
        "mg", "ml", "tablet", "capsule", "daily", "twice", "morning", "evening",
        "before", "after", "meal", "food", "drops", "syrup", "injection",
        "bid", "tid", "qid", "prn", "qd", "po", "im", "iv"
    ));

    private static final Set<String> COMMON_MEDICINE_ENDINGS = new HashSet<>(Arrays.asList(
        "ine", "ate", "ide", "ase", "tion", "mycin", "cillin", "prazole", "olol"
    ));

    /**
     * Calculate overall confidence for OCR result
     */
    public double calculateConfidence(String text, Bitmap image) {
        if (text == null || text.trim().isEmpty()) {
            return 0.0;
        }

        try {
            double vocabularyScore = calculateVocabularyScore(text);
            double patternScore = calculatePatternScore(text);
            double lengthScore = calculateLengthScore(text);
            double imageQualityScore = calculateImageQualityScore(image);
            double consistencyScore = calculateConsistencyScore(text);

            double totalScore =
                vocabularyScore * VOCABULARY_WEIGHT +
                patternScore * PATTERN_WEIGHT +
                lengthScore * LENGTH_WEIGHT +
                imageQualityScore * IMAGE_QUALITY_WEIGHT +
                consistencyScore * CONSISTENCY_WEIGHT;

            // Normalize to [0, 1] range
            return Math.max(0.0, Math.min(1.0, totalScore));

        } catch (Exception e) {
            Log.w(TAG, "Error calculating confidence", e);
            return 0.5; // Default moderate confidence
        }
    }

    private double calculateVocabularyScore(String text) {
        String[] words = text.toLowerCase().split("\\s+");
        if (words.length == 0) return 0.0;

        int medicalWords = 0;
        int totalWords = words.length;

        for (String word : words) {
            String cleanWord = word.replaceAll("[^a-z0-9]", "");
            if (cleanWord.isEmpty()) continue;

            if (isMedicalWord(cleanWord)) {
                medicalWords++;
            }
        }

        // Higher score for more medical content
        double medicalRatio = (double) medicalWords / totalWords;
        return Math.min(1.0, 0.3 + medicalRatio * 0.7);
    }

    private boolean isMedicalWord(String word) {
        // Check direct medical indicators
        if (MEDICAL_INDICATORS.contains(word)) {
            return true;
        }

        // Check common medicine endings
        for (String ending : COMMON_MEDICINE_ENDINGS) {
            if (word.endsWith(ending) && word.length() > ending.length() + 2) {
                return true;
            }
        }

        // Check for numeric patterns (dosages)
        if (word.matches("\\d+") && word.length() <= 4) {
            return true;
        }

        return false;
    }

    private double calculatePatternScore(String text) {
        double score = 0.5; // Base score

        // Check for common prescription patterns
        String lowerText = text.toLowerCase();

        // Dosage patterns
        if (lowerText.matches(".*\\d+\\s*(mg|ml|g|drops?).*")) {
            score += 0.2;
        }

        // Frequency patterns
        if (lowerText.matches(".*(daily|twice|bid|tid|qid|once|morning|evening).*")) {
            score += 0.15;
        }

        // Medical abbreviations
        if (lowerText.matches(".*(p\\.?o\\.?|i\\.?m\\.?|i\\.?v\\.?|s\\.?c\\.?).*")) {
            score += 0.1;
        }

        // Instruction patterns
        if (lowerText.matches(".*(before|after|with|without)\\s+(meal|food|eating).*")) {
            score += 0.1;
        }

        // Penalty for unusual characters or patterns
        if (lowerText.matches(".*[#@$%^&*()+={}\\[\\]|\\\\:;\"'<>?,./].*")) {
            score -= 0.2;
        }

        return Math.max(0.0, Math.min(1.0, score));
    }

    private double calculateLengthScore(String text) {
        int length = text.trim().length();

        // Optimal length for medical prescriptions: 10-100 characters
        if (length >= 10 && length <= 100) {
            return 1.0;
        } else if (length >= 5 && length <= 150) {
            return 0.8;
        } else if (length >= 2 && length <= 200) {
            return 0.6;
        } else {
            return 0.3;
        }
    }

    private double calculateImageQualityScore(Bitmap image) {
        if (image == null) return 0.5;

        try {
            // Simple image quality metrics
            double aspectRatio = (double) image.getWidth() / image.getHeight();
            double pixelCount = image.getWidth() * image.getHeight();

            double score = 0.5; // Base score

            // Resolution score
            if (pixelCount > 300000) { // > 300K pixels
                score += 0.2;
            } else if (pixelCount > 100000) { // > 100K pixels
                score += 0.1;
            }

            // Aspect ratio score (prefer landscape for prescriptions)
            if (aspectRatio > 1.2 && aspectRatio < 3.0) {
                score += 0.15;
            } else if (aspectRatio > 0.8 && aspectRatio < 1.5) {
                score += 0.1;
            }

            // Size consistency
            if (image.getWidth() > 200 && image.getHeight() > 150) {
                score += 0.15;
            }

            return Math.max(0.0, Math.min(1.0, score));

        } catch (Exception e) {
            Log.w(TAG, "Error calculating image quality score", e);
            return 0.5;
        }
    }

    private double calculateConsistencyScore(String text) {
        if (text == null || text.trim().isEmpty()) return 0.0;

        double score = 0.5; // Base score
        String[] words = text.split("\\s+");

        // Check for consistent capitalization
        int capitalizedWords = 0;
        int lowercaseWords = 0;

        for (String word : words) {
            if (word.isEmpty()) continue;

            if (Character.isUpperCase(word.charAt(0))) {
                capitalizedWords++;
            } else if (Character.isLowerCase(word.charAt(0))) {
                lowercaseWords++;
            }
        }

        // Prefer consistent case or proper sentence case
        if (lowercaseWords > capitalizedWords * 2) {
            score += 0.1; // Consistent lowercase
        } else if (capitalizedWords == 1 && lowercaseWords > 0) {
            score += 0.15; // Proper sentence case
        }

        // Check for repeated characters (OCR artifacts)
        if (!text.matches(".*([a-zA-Z])\\1{2,}.*")) {
            score += 0.1;
        }

        // Check for mixed numbers and letters inappropriately
        if (!text.matches(".*[a-zA-Z]+\\d+[a-zA-Z]+.*") &&
            !text.matches(".*\\d+[a-zA-Z]+\\d+.*")) {
            score += 0.1;
        }

        // Penalty for excessive punctuation
        long punctuationCount = text.chars().filter(c -> ".,;:!?()[]{}".indexOf(c) >= 0).count();
        if (punctuationCount <= text.length() * 0.1) {
            score += 0.1;
        }

        // Check for reasonable word lengths
        boolean hasReasonableWords = Arrays.stream(words)
            .anyMatch(word -> word.length() >= 3 && word.length() <= 15);
        if (hasReasonableWords) {
            score += 0.1;
        }

        return Math.max(0.0, Math.min(1.0, score));
    }

    /**
     * Calculate confidence based on historical accuracy
     */
    public double calculateHistoricalConfidence(String text, Map<String, Double> historicalAccuracy) {
        if (text == null || historicalAccuracy == null || historicalAccuracy.isEmpty()) {
            return 0.5;
        }

        String[] words = text.toLowerCase().split("\\s+");
        double totalConfidence = 0.0;
        int wordCount = 0;

        for (String word : words) {
            String cleanWord = word.replaceAll("[^a-z0-9]", "");
            if (!cleanWord.isEmpty()) {
                Double wordConfidence = historicalAccuracy.get(cleanWord);
                if (wordConfidence != null) {
                    totalConfidence += wordConfidence;
                } else {
                    totalConfidence += 0.5; // Default for unknown words
                }
                wordCount++;
            }
        }

        return wordCount > 0 ? totalConfidence / wordCount : 0.5;
    }

    /**
     * Combine multiple confidence scores
     */
    public double combineConfidenceScores(double... scores) {
        if (scores == null || scores.length == 0) return 0.0;

        // Use weighted average with higher weight for higher scores
        double totalWeight = 0.0;
        double weightedSum = 0.0;

        for (double score : scores) {
            if (score >= 0.0 && score <= 1.0) {
                double weight = 0.5 + score; // Weight between 0.5 and 1.5
                weightedSum += score * weight;
                totalWeight += weight;
            }
        }

        return totalWeight > 0 ? weightedSum / totalWeight : 0.0;
    }

    /**
     * Get confidence category
     */
    public ConfidenceLevel getConfidenceLevel(double confidence) {
        if (confidence >= 0.85) {
            return ConfidenceLevel.HIGH;
        } else if (confidence >= 0.65) {
            return ConfidenceLevel.MEDIUM;
        } else if (confidence >= 0.45) {
            return ConfidenceLevel.LOW;
        } else {
            return ConfidenceLevel.VERY_LOW;
        }
    }

    public enum ConfidenceLevel {
        VERY_LOW("Very Low", 0.0, 0.45),
        LOW("Low", 0.45, 0.65),
        MEDIUM("Medium", 0.65, 0.85),
        HIGH("High", 0.85, 1.0);

        public final String displayName;
        public final double minScore;
        public final double maxScore;

        ConfidenceLevel(String displayName, double minScore, double maxScore) {
            this.displayName = displayName;
            this.minScore = minScore;
            this.maxScore = maxScore;
        }
    }
}