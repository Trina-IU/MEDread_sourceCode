package com.example.med_sample.utils;

import android.graphics.Rect;
import java.util.List;

/**
 * Data model representing an assembled word from character recognition
 * Contains the word text, position, confidence, and source information
 */
public class Word {
    public String text;
    public Rect boundingBox;
    public float confidence;
    public RecognitionSource source; // CHARACTER_ASSEMBLED, WORD_MODEL
    public List<CharacterBoundingBox> characters; // if from character model
    
    // * Position and layout information
    public int lineNumber;
    public int wordIndex; // Position within the line
    public int startX, endX, centerY;
    
    // * Recognition metadata
    public String originalText; // Before correction/matching
    public boolean isCorrected; // Whether this word was corrected by matching
    public String correctionMethod; // How it was corrected (exact, fuzzy, pattern)
    
    public Word(String text, Rect boundingBox, float confidence, RecognitionSource source) {
        this.text = text;
        this.boundingBox = boundingBox;
        this.confidence = confidence;
        this.source = source;
        this.originalText = text;
        this.isCorrected = false;
        this.startX = boundingBox.left;
        this.endX = boundingBox.right;
        this.centerY = boundingBox.centerY();
    }
    
    /**
     * * Create a word from assembled characters
     */
    public static Word fromCharacters(List<CharacterBoundingBox> characters) {
        if (characters == null || characters.isEmpty()) {
            return null;
        }
        
        // * Build text from character predictions
        StringBuilder textBuilder = new StringBuilder();
        float totalConfidence = 0.0f;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        
        for (CharacterBoundingBox charBox : characters) {
            textBuilder.append(charBox.getText());
            totalConfidence += charBox.confidence;
            
            // * Expand bounding box
            minX = Math.min(minX, charBox.x);
            maxX = Math.max(maxX, charBox.x + charBox.width);
            minY = Math.min(minY, charBox.y);
            maxY = Math.max(maxY, charBox.y + charBox.height);
        }
        
        String text = textBuilder.toString();
        float avgConfidence = totalConfidence / characters.size();
        Rect boundingBox = new Rect(minX, minY, maxX, maxY);
        
        Word word = new Word(text, boundingBox, avgConfidence, RecognitionSource.CHARACTER_ASSEMBLED);
        word.characters = characters;
        return word;
    }
    
    /**
     * * Get the length of the word
     */
    public int getLength() {
        return text != null ? text.length() : 0;
    }
    
    /**
     * * Check if this word is empty or whitespace
     */
    public boolean isEmpty() {
        return text == null || text.trim().isEmpty();
    }
    
    /**
     * * Check if this word contains only digits
     */
    public boolean isNumeric() {
        if (text == null || text.isEmpty()) return false;
        return text.matches("\\d+");
    }
    
    /**
     * * Check if this word contains only letters
     */
    public boolean isAlphabetic() {
        if (text == null || text.isEmpty()) return false;
        return text.matches("[a-zA-Z]+");
    }
    
    /**
     * * Check if this word is a medical term (contains common medical patterns)
     */
    public boolean isMedicalTerm() {
        if (text == null) return false;
        String lowerText = text.toLowerCase();
        return lowerText.contains("mg") || lowerText.contains("ml") || 
               lowerText.contains("tablet") || lowerText.contains("capsule") ||
               lowerText.contains("syrup") || lowerText.contains("daily") ||
               lowerText.contains("twice") || lowerText.contains("morning") ||
               lowerText.contains("evening") || lowerText.contains("night");
    }
    
    /**
     * * Check if this word is a dosage instruction
     */
    public boolean isDosageInstruction() {
        if (text == null) return false;
        String lowerText = text.toLowerCase();
        return lowerText.contains("x") || lowerText.contains("times") ||
               lowerText.contains("daily") || lowerText.contains("twice") ||
               lowerText.contains("thrice") || lowerText.contains("once");
    }
    
    /**
     * * Get the confidence rating as a string
     */
    public String getConfidenceRating() {
        if (confidence >= 0.9f) return "Very High";
        if (confidence >= 0.8f) return "High";
        if (confidence >= 0.7f) return "Medium";
        if (confidence >= 0.6f) return "Low";
        return "Very Low";
    }
    
    /**
     * * Mark this word as corrected with the given method
     */
    public void markAsCorrected(String originalText, String correctionMethod) {
        this.originalText = originalText;
        this.isCorrected = true;
        this.correctionMethod = correctionMethod;
    }
    
    /**
     * * Get a summary of the correction (if any)
     */
    public String getCorrectionSummary() {
        if (!isCorrected) return "No correction";
        return String.format("'%s' → '%s' (%s)", originalText, text, correctionMethod);
    }
    
    @Override
    public String toString() {
        return String.format("Word{text='%s', conf=%.2f, source=%s, pos=(%d,%d), size=%dx%d, corrected=%s}", 
            text, confidence, source, startX, centerY, boundingBox.width(), boundingBox.height(), isCorrected);
    }
}
