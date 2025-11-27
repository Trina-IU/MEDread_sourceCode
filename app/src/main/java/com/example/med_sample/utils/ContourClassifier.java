package com.example.med_sample.utils;

import android.util.Log;

import java.util.List;

/**
 * Classifies contours by type based on their dimensions and characteristics
 * Determines whether to use character-level or word-level recognition
 */
public class ContourClassifier {
    private static final String TAG = "ContourClassifier";
    
    // * Size thresholds for classification
    private static final int CHARACTER_MAX_AREA = 1000;
    private static final int CHARACTER_MAX_WIDTH = 50;
    private static final int CHARACTER_MAX_HEIGHT = 50;
    private static final float CHARACTER_ASPECT_RATIO_MIN = 0.7f;
    private static final float CHARACTER_ASPECT_RATIO_MAX = 1.4f;
    
    private static final int WORD_MIN_WIDTH = 50;
    private static final int WORD_MAX_WIDTH = 200;
    private static final int WORD_MIN_AREA = 500;
    private static final int WORD_MAX_AREA = 5000;
    private static final float WORD_ASPECT_RATIO_MIN = 1.5f;
    
    private static final int PHRASE_MIN_WIDTH = 200;
    private static final int PHRASE_MIN_AREA = 5000;
    
    private static final int NOISE_MAX_AREA = 50;
    
    /**
     * * Classify a single contour
     */
    public ContourType classifyContour(CharacterBoundingBox boundingBox) {
        if (boundingBox == null) {
            return ContourType.UNKNOWN;
        }
        
        int width = boundingBox.width;
        int height = boundingBox.height;
        int area = width * height;
        float aspectRatio = (float) width / height;
        
        Log.d(TAG, "Classifying contour: " + width + "x" + height + " (area=" + area + ", ratio=" + String.format("%.2f", aspectRatio) + ")");
        
        // * Check for noise first (very small contours)
        if (area <= NOISE_MAX_AREA) {
            Log.d(TAG, "Classified as NOISE");
            return ContourType.NOISE;
        }
        
        // * Check for characters (small, square-ish contours)
        if (area <= CHARACTER_MAX_AREA && 
            width <= CHARACTER_MAX_WIDTH && height <= CHARACTER_MAX_HEIGHT &&
            aspectRatio >= CHARACTER_ASPECT_RATIO_MIN && aspectRatio <= CHARACTER_ASPECT_RATIO_MAX) {
            Log.d(TAG, "Classified as CHARACTER");
            return ContourType.CHARACTER;
        }
        
        // * Check for phrases (very large contours)
        if (width >= PHRASE_MIN_WIDTH || area >= PHRASE_MIN_AREA) {
            Log.d(TAG, "Classified as PHRASE");
            return ContourType.PHRASE;
        }
        
        // * Check for words (medium-sized, wide contours)
        if (width >= WORD_MIN_WIDTH && width <= WORD_MAX_WIDTH &&
            area >= WORD_MIN_AREA && area <= WORD_MAX_AREA &&
            aspectRatio >= WORD_ASPECT_RATIO_MIN) {
            Log.d(TAG, "Classified as WORD");
            return ContourType.WORD;
        }
        
        // * Default to unknown for ambiguous cases
        Log.d(TAG, "Classified as UNKNOWN (ambiguous)");
        return ContourType.UNKNOWN;
    }
    
    /**
     * * Classify multiple contours and update their types
     */
    public void classifyContours(List<CharacterBoundingBox> boundingBoxes) {
        if (boundingBoxes == null || boundingBoxes.isEmpty()) {
            return;
        }
        
        Log.d(TAG, "Classifying " + boundingBoxes.size() + " contours");
        
        int characterCount = 0, wordCount = 0, phraseCount = 0, noiseCount = 0, unknownCount = 0;
        
        for (CharacterBoundingBox boundingBox : boundingBoxes) {
            ContourType type = classifyContour(boundingBox);
            boundingBox.type = type;
            
            switch (type) {
                case CHARACTER:
                    characterCount++;
                    break;
                case WORD:
                    wordCount++;
                    break;
                case PHRASE:
                    phraseCount++;
                    break;
                case NOISE:
                    noiseCount++;
                    break;
                case UNKNOWN:
                    unknownCount++;
                    break;
            }
        }
        
        Log.d(TAG, "Classification complete: " + characterCount + " chars, " + 
            wordCount + " words, " + phraseCount + " phrases, " + 
            noiseCount + " noise, " + unknownCount + " unknown");
    }
    
    /**
     * * Get the recommended recognition model for a contour type
     */
    public RecognitionModel getRecommendedModel(ContourType type) {
        return type.getRecommendedModel();
    }
    
    /**
     * * Check if a contour should be processed (not noise)
     */
    public boolean shouldProcess(ContourType type) {
        return type.shouldProcess();
    }
    
    /**
     * * Get classification statistics
     */
    public String getClassificationStats(List<CharacterBoundingBox> boundingBoxes) {
        if (boundingBoxes == null || boundingBoxes.isEmpty()) {
            return "No contours to classify";
        }
        
        int characterCount = 0, wordCount = 0, phraseCount = 0, noiseCount = 0, unknownCount = 0;
        
        for (CharacterBoundingBox box : boundingBoxes) {
            switch (box.type) {
                case CHARACTER:
                    characterCount++;
                    break;
                case WORD:
                    wordCount++;
                    break;
                case PHRASE:
                    phraseCount++;
                    break;
                case NOISE:
                    noiseCount++;
                    break;
                case UNKNOWN:
                    unknownCount++;
                    break;
            }
        }
        
        return String.format("Classification: %d chars, %d words, %d phrases, %d noise, %d unknown", 
            characterCount, wordCount, phraseCount, noiseCount, unknownCount);
    }
    
    /**
     * * Get detailed classification breakdown
     */
    public String getDetailedStats(List<CharacterBoundingBox> boundingBoxes) {
        if (boundingBoxes == null || boundingBoxes.isEmpty()) {
            return "No contours";
        }
        
        StringBuilder stats = new StringBuilder();
        stats.append("Contour Classification Details:\n");
        
        for (int i = 0; i < boundingBoxes.size(); i++) {
            CharacterBoundingBox box = boundingBoxes.get(i);
            stats.append(String.format("  %d: %s at (%d,%d) size %dx%d area %d\n", 
                i, box.type.getDescription(), box.x, box.y, box.width, box.height, box.width * box.height));
        }
        
        return stats.toString();
    }
}
