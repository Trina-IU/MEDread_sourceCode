package com.example.med_sample.utils;

/**
 * Enum representing the source of word recognition
 * Used to track how a word was recognized in the hybrid pipeline
 */
public enum RecognitionSource {
    /**
     * * Word was assembled from individual character recognitions
     * Used when character-level model was applied
     */
    CHARACTER_ASSEMBLED,
    
    /**
     * * Word was recognized directly by the word-level model
     * Used when word-level model (cnn_handwritten_latest_model.tflite) was applied
     */
    WORD_MODEL,
    
    /**
     * * Word was recognized by trying both models and picking the best result
     * Used for ambiguous contours
     */
    HYBRID_BEST,
    
    /**
     * * Word was corrected by fuzzy matching or vocabulary lookup
     * Used when post-processing improved the recognition
     */
    CORRECTED,
    
    /**
     * * Word was filled in by context or pattern matching
     * Used when missing words were inferred
     */
    INFERRED;
    
    /**
     * * Get a human-readable description
     */
    public String getDescription() {
        switch (this) {
            case CHARACTER_ASSEMBLED:
                return "Assembled from characters";
            case WORD_MODEL:
                return "Direct word recognition";
            case HYBRID_BEST:
                return "Best of both models";
            case CORRECTED:
                return "Corrected by matching";
            case INFERRED:
                return "Inferred from context";
            default:
                return "Unknown source";
        }
    }
    
    /**
     * * Check if this source indicates high confidence
     */
    public boolean isHighConfidence() {
        return this == WORD_MODEL || this == HYBRID_BEST;
    }
    
    /**
     * * Check if this source indicates the result was improved
     */
    public boolean isImproved() {
        return this == CORRECTED || this == INFERRED;
    }
}
