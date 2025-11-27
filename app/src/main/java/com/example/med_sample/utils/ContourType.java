package com.example.med_sample.utils;

/**
 * Enum representing the type of contour detected in the image
 * Used to determine which recognition model to use
 */
public enum ContourType {
    /**
     * * Small contour likely containing a single character
     * Use CharacterRecognitionEngine
     */
    CHARACTER,
    
    /**
     * * Medium contour likely containing a complete word
     * Use WordRecognitionEngine (existing cnn_handwritten_latest_model.tflite)
     */
    WORD,
    
    /**
     * * Large contour likely containing a phrase or multiple words
     * Use WordRecognitionEngine or split into smaller contours
     */
    PHRASE,
    
    /**
     * * Very small contour that might be noise or punctuation
     * Skip recognition or use simple heuristics
     */
    NOISE,
    
    /**
     * * Contour that doesn't fit any category
     * Try both character and word models, pick best result
     */
    UNKNOWN;
    
    /**
     * * Determine contour type based on dimensions
     */
    public static ContourType fromDimensions(int width, int height, int area) {
        // * Very small contours are likely noise
        if (area < 50) {
            return NOISE;
        }
        
        // * Very large contours are likely phrases
        if (area > 5000 || width > 200) {
            return PHRASE;
        }
        
        // * Square-ish contours are likely characters
        float aspectRatio = (float) width / height;
        if (aspectRatio >= 0.7f && aspectRatio <= 1.4f && area < 1000) {
            return CHARACTER;
        }
        
        // * Wide contours are likely words
        if (aspectRatio > 1.5f && width > 50 && width < 200) {
            return WORD;
        }
        
        // * Default to unknown for ambiguous cases
        return UNKNOWN;
    }
    
    /**
     * * Get the recommended recognition model for this contour type
     */
    public RecognitionModel getRecommendedModel() {
        switch (this) {
            case CHARACTER:
                return RecognitionModel.CHARACTER;
            case WORD:
            case PHRASE:
                return RecognitionModel.WORD;
            case NOISE:
                return RecognitionModel.NONE;
            case UNKNOWN:
            default:
                return RecognitionModel.BOTH; // Try both models
        }
    }
    
    /**
     * * Check if this contour type should be processed
     */
    public boolean shouldProcess() {
        return this != NOISE;
    }
    
    /**
     * * Get a human-readable description
     */
    public String getDescription() {
        switch (this) {
            case CHARACTER:
                return "Single character";
            case WORD:
                return "Complete word";
            case PHRASE:
                return "Multiple words/phrase";
            case NOISE:
                return "Noise or punctuation";
            case UNKNOWN:
            default:
                return "Unknown/ambiguous";
        }
    }
}
