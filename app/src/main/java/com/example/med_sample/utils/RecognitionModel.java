package com.example.med_sample.utils;

/**
 * Enum representing the recognition model to use
 * Used by HybridRecognitionRouter to determine which model to apply
 */
public enum RecognitionModel {
    /**
     * * Use character-level recognition model
     * For individual character recognition (EMNIST-based)
     */
    CHARACTER,
    
    /**
     * * Use word-level recognition model  
     * For complete word/phrase recognition (existing cnn_handwritten_latest_model.tflite)
     */
    WORD,
    
    /**
     * * Use both models and pick the best result
     * For ambiguous contours where either could work
     */
    BOTH,
    
    /**
     * * Skip recognition (noise or invalid contour)
     */
    NONE;
    
    /**
     * * Get a human-readable description
     */
    public String getDescription() {
        switch (this) {
            case CHARACTER:
                return "Character-level model";
            case WORD:
                return "Word-level model";
            case BOTH:
                return "Both models (hybrid)";
            case NONE:
                return "No recognition";
            default:
                return "Unknown model";
        }
    }
    
    /**
     * * Check if this model requires character recognition
     */
    public boolean needsCharacterModel() {
        return this == CHARACTER || this == BOTH;
    }
    
    /**
     * * Check if this model requires word recognition
     */
    public boolean needsWordModel() {
        return this == WORD || this == BOTH;
    }
    
    /**
     * * Check if this model requires any recognition
     */
    public boolean needsRecognition() {
        return this != NONE;
    }
}
