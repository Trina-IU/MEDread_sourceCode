package com.example.med_sample.utils;

/**
 * Data model representing a character prediction from the CNN model
 * Contains the predicted character, confidence score, and class index
 */
public class CharacterPrediction {
    public char character;
    public float confidence;
    public int classIndex;
    
    // * Additional metadata for debugging and analysis
    public String className; // Human-readable class name (e.g., "A", "5", "a")
    public float[] allProbabilities; // All class probabilities for analysis
    
    public CharacterPrediction(char character, float confidence, int classIndex) {
        this.character = character;
        this.confidence = confidence;
        this.classIndex = classIndex;
        this.className = String.valueOf(character);
    }
    
    public CharacterPrediction(char character, float confidence, int classIndex, String className) {
        this.character = character;
        this.confidence = confidence;
        this.classIndex = classIndex;
        this.className = className;
    }
    
    /**
     * * Check if this prediction is above a confidence threshold
     */
    public boolean isConfident(float threshold) {
        return confidence >= threshold;
    }
    
    /**
     * * Check if this is a digit prediction
     */
    public boolean isDigit() {
        return character >= '0' && character <= '9';
    }
    
    /**
     * * Check if this is a letter prediction
     */
    public boolean isLetter() {
        return (character >= 'A' && character <= 'Z') || 
               (character >= 'a' && character <= 'z');
    }
    
    /**
     * * Check if this is an uppercase letter
     */
    public boolean isUppercase() {
        return character >= 'A' && character <= 'Z';
    }
    
    /**
     * * Check if this is a lowercase letter
     */
    public boolean isLowercase() {
        return character >= 'a' && character <= 'z';
    }
    
    /**
     * * Get a confidence rating as a string
     */
    public String getConfidenceRating() {
        if (confidence >= 0.9f) return "Very High";
        if (confidence >= 0.8f) return "High";
        if (confidence >= 0.7f) return "Medium";
        if (confidence >= 0.6f) return "Low";
        return "Very Low";
    }
    
    @Override
    public String toString() {
        return String.format("CharacterPrediction{char='%c', conf=%.3f, class=%d, rating='%s'}", 
            character, confidence, classIndex, getConfidenceRating());
    }
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        CharacterPrediction that = (CharacterPrediction) obj;
        return character == that.character && 
               classIndex == that.classIndex &&
               Float.compare(that.confidence, confidence) == 0;
    }
    
    @Override
    public int hashCode() {
        int result = character;
        result = 31 * result + Float.hashCode(confidence);
        result = 31 * result + classIndex;
        return result;
    }
}
