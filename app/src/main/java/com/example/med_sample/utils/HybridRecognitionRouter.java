package com.example.med_sample.utils;

import android.graphics.Bitmap;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/**
 * Intelligent router that determines which recognition model to use based on contour characteristics
 * Routes contours to character model, word model, or both based on size and type
 */
public class HybridRecognitionRouter {
    private static final String TAG = "HybridRecognitionRouter";
    
    // * Size thresholds for routing decisions
    private static final int CHARACTER_MAX_WIDTH = 50;
    private static final int CHARACTER_MAX_HEIGHT = 50;
    private static final int WORD_MIN_WIDTH = 50;
    private static final int WORD_MAX_WIDTH = 200;
    private static final int PHRASE_MIN_WIDTH = 200;
    
    // * Confidence thresholds
    private static final float CONFIDENCE_THRESHOLD = 0.6f;
    private static final float HYBRID_CONFIDENCE_DIFF = 0.1f; // Minimum difference to prefer one model
    
    private CharacterRecognitionEngine characterEngine;
    private WordRecognitionEngine wordEngine;
    private ContourClassifier classifier;
    
    public HybridRecognitionRouter(CharacterRecognitionEngine characterEngine, 
                                 WordRecognitionEngine wordEngine,
                                 ContourClassifier classifier) {
        this.characterEngine = characterEngine;
        this.wordEngine = wordEngine;
        this.classifier = classifier;
    }
    
    /**
     * * Route a single contour to appropriate recognition model(s)
     * @param boundingBox Contour to recognize
     * @return Recognition result with text and metadata
     */
    public RecognitionResult routeAndRecognize(CharacterBoundingBox boundingBox) {
        if (boundingBox == null || boundingBox.croppedImage == null) {
            return new RecognitionResult("", 0.0f, RecognitionSource.CHARACTER_ASSEMBLED, "No image");
        }
        
        // * Classify the contour type
        ContourType type = classifier.classifyContour(boundingBox);
        RecognitionModel model = type.getRecommendedModel();
        
        Log.d(TAG, "Routing contour: " + type.getDescription() + " → " + model.getDescription());
        
        switch (model) {
            case CHARACTER:
                return recognizeWithCharacterModel(boundingBox);
                
            case WORD:
                return recognizeWithWordModel(boundingBox);
                
            case BOTH:
                return recognizeWithBothModels(boundingBox);
                
            case NONE:
            default:
                return new RecognitionResult("", 0.0f, RecognitionSource.CHARACTER_ASSEMBLED, "Skipped");
        }
    }
    
    /**
     * * Route multiple contours and recognize them
     * @param boundingBoxes List of contours to recognize
     * @return List of recognition results
     */
    public List<RecognitionResult> routeAndRecognizeAll(List<CharacterBoundingBox> boundingBoxes) {
        List<RecognitionResult> results = new ArrayList<>();
        
        if (boundingBoxes == null || boundingBoxes.isEmpty()) {
            return results;
        }
        
        Log.d(TAG, "Routing " + boundingBoxes.size() + " contours for recognition");
        
        for (CharacterBoundingBox boundingBox : boundingBoxes) {
            RecognitionResult result = routeAndRecognize(boundingBox);
            results.add(result);
            
            // * Update the bounding box with recognition result
            boundingBox.recognizedText = result.text;
            boundingBox.confidence = result.confidence;
            boundingBox.source = result.source;
        }
        
        Log.d(TAG, "Recognition complete: " + results.size() + " results");
        return results;
    }
    
    /**
     * * Recognize using character model only
     */
    private RecognitionResult recognizeWithCharacterModel(CharacterBoundingBox boundingBox) {
        if (characterEngine == null || !characterEngine.isModelLoaded()) {
            return new RecognitionResult("", 0.0f, RecognitionSource.CHARACTER_ASSEMBLED, "Character model not available");
        }
        
        try {
            List<CharacterPrediction> predictions = characterEngine.recognizeCharacter(boundingBox.croppedImage);
            if (predictions.isEmpty()) {
                return new RecognitionResult("", 0.0f, RecognitionSource.CHARACTER_ASSEMBLED, "No predictions");
            }
            
            CharacterPrediction best = predictions.get(0);
            return new RecognitionResult(
                String.valueOf(best.character), 
                best.confidence, 
                RecognitionSource.CHARACTER_ASSEMBLED,
                "Character model"
            );
            
        } catch (Exception e) {
            Log.e(TAG, "Error in character recognition", e);
            return new RecognitionResult("", 0.0f, RecognitionSource.CHARACTER_ASSEMBLED, "Error: " + e.getMessage());
        }
    }
    
    /**
     * * Recognize using word model only
     */
    private RecognitionResult recognizeWithWordModel(CharacterBoundingBox boundingBox) {
        if (wordEngine == null || !wordEngine.isModelLoaded()) {
            return new RecognitionResult("", 0.0f, RecognitionSource.WORD_MODEL, "Word model not available");
        }
        
        try {
            WordRecognitionEngine.WordPrediction prediction = wordEngine.recognizeWordWithConfidence(boundingBox.croppedImage);
            return new RecognitionResult(
                prediction.word,
                prediction.confidence,
                RecognitionSource.WORD_MODEL,
                "Word model"
            );
            
        } catch (Exception e) {
            Log.e(TAG, "Error in word recognition", e);
            return new RecognitionResult("", 0.0f, RecognitionSource.WORD_MODEL, "Error: " + e.getMessage());
        }
    }
    
    /**
     * * Recognize using both models and pick the best result
     */
    private RecognitionResult recognizeWithBothModels(CharacterBoundingBox boundingBox) {
        RecognitionResult characterResult = recognizeWithCharacterModel(boundingBox);
        RecognitionResult wordResult = recognizeWithWordModel(boundingBox);
        
        // * Compare results and pick the best one
        if (characterResult.confidence > wordResult.confidence + HYBRID_CONFIDENCE_DIFF) {
            Log.d(TAG, "Character model preferred: " + characterResult.text + " (conf: " + characterResult.confidence + ")");
            return new RecognitionResult(
                characterResult.text,
                characterResult.confidence,
                RecognitionSource.HYBRID_BEST,
                "Hybrid (character preferred)"
            );
        } else if (wordResult.confidence > characterResult.confidence + HYBRID_CONFIDENCE_DIFF) {
            Log.d(TAG, "Word model preferred: " + wordResult.text + " (conf: " + wordResult.confidence + ")");
            return new RecognitionResult(
                wordResult.text,
                wordResult.confidence,
                RecognitionSource.HYBRID_BEST,
                "Hybrid (word preferred)"
            );
        } else {
            // * Similar confidence - prefer word model for complete words
            Log.d(TAG, "Similar confidence, preferring word model: " + wordResult.text);
            return new RecognitionResult(
                wordResult.text,
                wordResult.confidence,
                RecognitionSource.HYBRID_BEST,
                "Hybrid (word preferred for similar confidence)"
            );
        }
    }
    
    /**
     * * Get routing statistics
     */
    public String getRoutingStats(List<RecognitionResult> results) {
        if (results == null || results.isEmpty()) {
            return "No results to analyze";
        }
        
        int characterCount = 0, wordCount = 0, hybridCount = 0;
        float totalConfidence = 0.0f;
        
        for (RecognitionResult result : results) {
            switch (result.source) {
                case CHARACTER_ASSEMBLED:
                    characterCount++;
                    break;
                case WORD_MODEL:
                    wordCount++;
                    break;
                case HYBRID_BEST:
                    hybridCount++;
                    break;
            }
            totalConfidence += result.confidence;
        }
        
        float avgConfidence = totalConfidence / results.size();
        
        return String.format("Routing stats: %d chars, %d words, %d hybrid, avg conf: %.2f", 
            characterCount, wordCount, hybridCount, avgConfidence);
    }
    
    /**
     * * Data class for recognition results
     */
    public static class RecognitionResult {
        public String text;
        public float confidence;
        public RecognitionSource source;
        public String method;
        
        public RecognitionResult(String text, float confidence, RecognitionSource source, String method) {
            this.text = text;
            this.confidence = confidence;
            this.source = source;
            this.method = method;
        }
        
        public boolean isConfident(float threshold) {
            return confidence >= threshold;
        }
        
        public boolean isEmpty() {
            return text == null || text.trim().isEmpty();
        }
        
        @Override
        public String toString() {
            return String.format("RecognitionResult{text='%s', conf=%.2f, source=%s, method='%s'}", 
                text, confidence, source, method);
        }
    }
}
