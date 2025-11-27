package com.example.med_sample.utils;

import android.graphics.Rect;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Groups character predictions into words based on spatial proximity
 * Implements line detection and word assembly from individual character recognitions
 */
public class CharacterGrouper {
    private static final String TAG = "CharacterGrouper";
    
    // * Grouping parameters
    private static final int LINE_THRESHOLD = 20; // Y-coordinate difference for same line
    private static final int WORD_GAP_THRESHOLD = 15; // X-coordinate gap for word separation
    private static final int MIN_WORD_LENGTH = 1; // Minimum characters to form a word
    
    /**
     * * Group character predictions into words
     * @param boundingBoxes List of character bounding boxes with predictions
     * @return List of assembled words
     */
    public List<Word> groupCharactersIntoWords(List<CharacterBoundingBox> boundingBoxes) {
        if (boundingBoxes == null || boundingBoxes.isEmpty()) {
            return new ArrayList<>();
        }
        
        Log.d(TAG, "Grouping " + boundingBoxes.size() + " character predictions into words");
        
        // * Filter out non-character predictions
        List<CharacterBoundingBox> characterBoxes = filterCharacterPredictions(boundingBoxes);
        if (characterBoxes.isEmpty()) {
            Log.d(TAG, "No character predictions to group");
            return new ArrayList<>();
        }
        
        // * Sort by position (already sorted by PrescriptionContourDetector)
        sortByPosition(characterBoxes);
        
        // * Group into lines
        List<List<CharacterBoundingBox>> lines = groupIntoLines(characterBoxes);
        Log.d(TAG, "Found " + lines.size() + " lines");
        
        // * Group each line into words
        List<Word> words = new ArrayList<>();
        for (int lineIndex = 0; lineIndex < lines.size(); lineIndex++) {
            List<CharacterBoundingBox> line = lines.get(lineIndex);
            List<Word> lineWords = groupLineIntoWords(line, lineIndex);
            words.addAll(lineWords);
        }
        
        Log.d(TAG, "Grouping complete: " + words.size() + " words assembled");
        return words;
    }
    
    /**
     * * Filter to only character predictions
     */
    private List<CharacterBoundingBox> filterCharacterPredictions(List<CharacterBoundingBox> boundingBoxes) {
        List<CharacterBoundingBox> characters = new ArrayList<>();
        
        for (CharacterBoundingBox box : boundingBoxes) {
            if (box.type == ContourType.CHARACTER && 
                box.predictions != null && !box.predictions.isEmpty() &&
                !box.getText().trim().isEmpty()) {
                characters.add(box);
            }
        }
        
        Log.d(TAG, "Filtered to " + characters.size() + " character predictions");
        return characters;
    }
    
    /**
     * * Sort bounding boxes by position (top-to-bottom, left-to-right)
     */
    private void sortByPosition(List<CharacterBoundingBox> boundingBoxes) {
        Collections.sort(boundingBoxes, new Comparator<CharacterBoundingBox>() {
            @Override
            public int compare(CharacterBoundingBox a, CharacterBoundingBox b) {
                // * First sort by Y coordinate (top to bottom)
                int yCompare = Integer.compare(a.y, b.y);
                if (yCompare != 0) {
                    return yCompare;
                }
                // * Then sort by X coordinate (left to right)
                return Integer.compare(a.x, b.x);
            }
        });
    }
    
    /**
     * * Group character boxes into lines based on Y-coordinate proximity
     */
    private List<List<CharacterBoundingBox>> groupIntoLines(List<CharacterBoundingBox> characterBoxes) {
        List<List<CharacterBoundingBox>> lines = new ArrayList<>();
        
        if (characterBoxes.isEmpty()) {
            return lines;
        }
        
        List<CharacterBoundingBox> currentLine = new ArrayList<>();
        currentLine.add(characterBoxes.get(0));
        
        for (int i = 1; i < characterBoxes.size(); i++) {
            CharacterBoundingBox current = characterBoxes.get(i);
            CharacterBoundingBox previous = characterBoxes.get(i - 1);
            
            // * Check if current box is on the same line as previous
            if (Math.abs(current.getCenterY() - previous.getCenterY()) <= LINE_THRESHOLD) {
                currentLine.add(current);
            } else {
                // * Start a new line
                lines.add(currentLine);
                currentLine = new ArrayList<>();
                currentLine.add(current);
            }
        }
        
        // * Add the last line
        if (!currentLine.isEmpty()) {
            lines.add(currentLine);
        }
        
        return lines;
    }
    
    /**
     * * Group a line of characters into words
     */
    private List<Word> groupLineIntoWords(List<CharacterBoundingBox> line, int lineNumber) {
        List<Word> words = new ArrayList<>();
        
        if (line.isEmpty()) {
            return words;
        }
        
        List<CharacterBoundingBox> currentWord = new ArrayList<>();
        currentWord.add(line.get(0));
        
        for (int i = 1; i < line.size(); i++) {
            CharacterBoundingBox current = line.get(i);
            CharacterBoundingBox previous = line.get(i - 1);
            
            // * Calculate gap between characters
            int gap = current.x - (previous.x + previous.width);
            
            if (gap <= WORD_GAP_THRESHOLD) {
                // * Characters are close enough to be in the same word
                currentWord.add(current);
            } else {
                // * Gap is too large, start a new word
                Word word = createWordFromCharacters(currentWord, lineNumber);
                if (word != null) {
                    words.add(word);
                }
                currentWord = new ArrayList<>();
                currentWord.add(current);
            }
        }
        
        // * Add the last word
        if (!currentWord.isEmpty()) {
            Word word = createWordFromCharacters(currentWord, lineNumber);
            if (word != null) {
                words.add(word);
            }
        }
        
        Log.d(TAG, "Line " + lineNumber + ": " + words.size() + " words");
        return words;
    }
    
    /**
     * * Create a Word object from a list of character bounding boxes
     */
    private Word createWordFromCharacters(List<CharacterBoundingBox> characters, int lineNumber) {
        if (characters == null || characters.isEmpty()) {
            return null;
        }
        
        // * Build text from character predictions
        StringBuilder textBuilder = new StringBuilder();
        float totalConfidence = 0.0f;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        
        for (CharacterBoundingBox charBox : characters) {
            String charText = charBox.getText();
            if (charText != null && !charText.trim().isEmpty()) {
                textBuilder.append(charText);
            }
            totalConfidence += charBox.confidence;
            
            // * Expand bounding box
            minX = Math.min(minX, charBox.x);
            maxX = Math.max(maxX, charBox.x + charBox.width);
            minY = Math.min(minY, charBox.y);
            maxY = Math.max(maxY, charBox.y + charBox.height);
        }
        
        String text = textBuilder.toString().trim();
        if (text.length() < MIN_WORD_LENGTH) {
            Log.d(TAG, "Skipping word with insufficient characters: '" + text + "'");
            return null;
        }
        
        float avgConfidence = totalConfidence / characters.size();
        Rect boundingBox = new Rect(minX, minY, maxX, maxY);
        
        Word word = new Word(text, boundingBox, avgConfidence, RecognitionSource.CHARACTER_ASSEMBLED);
        word.characters = characters;
        word.lineNumber = lineNumber;
        
        Log.d(TAG, "Created word: '" + text + "' (conf: " + String.format("%.2f", avgConfidence) + ")");
        return word;
    }
    
    /**
     * * Get grouping statistics
     */
    public String getGroupingStats(List<Word> words) {
        if (words == null || words.isEmpty()) {
            return "No words to analyze";
        }
        
        int totalCharacters = 0;
        float totalConfidence = 0.0f;
        int maxLine = 0;
        
        for (Word word : words) {
            if (word.characters != null) {
                totalCharacters += word.characters.size();
            }
            totalConfidence += word.confidence;
            maxLine = Math.max(maxLine, word.lineNumber);
        }
        
        float avgConfidence = totalConfidence / words.size();
        
        return String.format("Grouping stats: %d words, %d chars, %d lines, avg conf: %.2f", 
            words.size(), totalCharacters, maxLine + 1, avgConfidence);
    }
    
    /**
     * * Get detailed word information for debugging
     */
    public String getDetailedWordInfo(List<Word> words) {
        if (words == null || words.isEmpty()) {
            return "No words";
        }
        
        StringBuilder info = new StringBuilder();
        info.append("Word Details:\n");
        
        for (int i = 0; i < words.size(); i++) {
            Word word = words.get(i);
            info.append(String.format("  %d: '%s' (conf: %.2f, line: %d, chars: %d)\n", 
                i, word.text, word.confidence, word.lineNumber, 
                word.characters != null ? word.characters.size() : 0));
        }
        
        return info.toString();
    }
}
