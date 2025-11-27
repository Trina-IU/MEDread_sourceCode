package com.example.med_sample.utils;

import android.graphics.Bitmap;
import android.graphics.Rect;
import java.util.List;

/**
 * Data model representing a detected character/word contour with its properties
 * Used in the hybrid OCR pipeline for character-level and word-level recognition
 */
public class CharacterBoundingBox {
    public Rect boundingBox;
    public Bitmap croppedImage;
    public ContourType type; // CHARACTER, WORD, PHRASE
    public List<CharacterPrediction> predictions;
    public float confidence;
    
    // * Position in the original image
    public int x, y, width, height;
    
    // * Spatial relationships for grouping
    public int lineNumber; // Which line this contour belongs to
    public int wordPosition; // Position within the word (if part of a word)
    
    // * Recognition metadata
    public String recognizedText;
    public RecognitionSource source; // CHARACTER_ASSEMBLED, WORD_MODEL
    
    public CharacterBoundingBox(Rect boundingBox, Bitmap croppedImage, ContourType type) {
        this.boundingBox = boundingBox;
        this.croppedImage = croppedImage;
        this.type = type;
        this.x = boundingBox.left;
        this.y = boundingBox.top;
        this.width = boundingBox.width();
        this.height = boundingBox.height();
        this.confidence = 0.0f;
        this.lineNumber = -1;
        this.wordPosition = -1;
    }
    
    /**
     * * Get the center point of the bounding box
     */
    public int getCenterX() {
        return x + width / 2;
    }
    
    public int getCenterY() {
        return y + height / 2;
    }
    
    /**
     * * Calculate distance to another bounding box
     */
    public double distanceTo(CharacterBoundingBox other) {
        int dx = getCenterX() - other.getCenterX();
        int dy = getCenterY() - other.getCenterY();
        return Math.sqrt(dx * dx + dy * dy);
    }
    
    /**
     * * Check if this contour is horizontally aligned with another (same line)
     */
    public boolean isHorizontallyAligned(CharacterBoundingBox other, int threshold) {
        return Math.abs(getCenterY() - other.getCenterY()) <= threshold;
    }
    
    /**
     * * Check if this contour is to the right of another
     */
    public boolean isToTheRightOf(CharacterBoundingBox other) {
        return getCenterX() > other.getCenterX();
    }
    
    /**
     * * Get the best prediction from the list
     */
    public CharacterPrediction getBestPrediction() {
        if (predictions == null || predictions.isEmpty()) {
            return null;
        }
        
        CharacterPrediction best = predictions.get(0);
        for (CharacterPrediction pred : predictions) {
            if (pred.confidence > best.confidence) {
                best = pred;
            }
        }
        return best;
    }
    
    /**
     * * Get the recognized text (either from predictions or direct recognition)
     */
    public String getText() {
        if (recognizedText != null && !recognizedText.isEmpty()) {
            return recognizedText;
        }
        
        CharacterPrediction best = getBestPrediction();
        if (best != null) {
            return String.valueOf(best.character);
        }
        
        return "";
    }
    
    @Override
    public String toString() {
        return String.format("CharacterBoundingBox{type=%s, text='%s', confidence=%.2f, pos=(%d,%d), size=%dx%d}", 
            type, getText(), confidence, x, y, width, height);
    }
}
