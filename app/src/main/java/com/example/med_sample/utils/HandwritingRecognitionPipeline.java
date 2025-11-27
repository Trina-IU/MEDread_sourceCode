package com.example.med_sample.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Main orchestrator for the hybrid handwriting recognition pipeline
 * Combines preprocessing, contour detection, recognition, grouping, and matching
 */
public class HandwritingRecognitionPipeline {
    private static final String TAG = "HandwritingRecognitionPipeline";
    
    // * Pipeline components
    private HandwritingPipelinePreprocessor preprocessor;
    private PrescriptionContourDetector contourDetector;
    private ContourClassifier classifier;
    private CharacterRecognitionEngine characterEngine;
    private WordRecognitionEngine wordEngine;
    private HybridRecognitionRouter router;
    private CharacterGrouper grouper;
    private MedicationMatcher matcher;
    
    // * Performance tracking
    private long startTime;
    private Map<String, Long> stageTimes;
    
    public HandwritingRecognitionPipeline(Context context) {
        initializeComponents(context);
    }
    
    /**
     * * Initialize all pipeline components
     */
    private void initializeComponents(Context context) {
        Log.d(TAG, "Initializing handwriting recognition pipeline components");
        
        // * Initialize preprocessing
        preprocessor = new HandwritingPipelinePreprocessor(context);
        
        // * Initialize contour detection
        contourDetector = new PrescriptionContourDetector();
        
        // * Initialize classification
        classifier = new ContourClassifier();
        
        // * Initialize recognition engines
        characterEngine = new CharacterRecognitionEngine(context);
        wordEngine = new WordRecognitionEngine(context);
        
        // * Initialize router
        router = new HybridRecognitionRouter(characterEngine, wordEngine, classifier);
        
        // * Initialize grouping and matching
        grouper = new CharacterGrouper();
        matcher = new MedicationMatcher(context);
        
        Log.d(TAG, "Pipeline components initialized");
    }
    
    /**
     * * Main recognition method
     * @param image Input image bitmap
     * @param callback Callback for results
     */
    public void recognizePrescription(Bitmap image, Callback callback) {
        if (image == null) {
            callback.onError("Input image is null");
            return;
        }
        
        startTime = System.currentTimeMillis();
        stageTimes = new HashMap<>();
        
        Log.d(TAG, "Starting handwriting recognition pipeline");
        
        try {
            // * Stage 1: Preprocessing
            long stageStart = System.currentTimeMillis();
            Bitmap processedImage = preprocessor.preprocessForHandwriting(image, null);
            stageTimes.put("preprocessing", System.currentTimeMillis() - stageStart);
            
            if (processedImage == null) {
                callback.onError("Preprocessing failed");
                return;
            }
            
            Log.d(TAG, "Stage 1: Preprocessing complete");
            
            // * Stage 2: Contour Detection
            stageStart = System.currentTimeMillis();
            List<CharacterBoundingBox> contours = contourDetector.detectContours(processedImage);
            stageTimes.put("contour_detection", System.currentTimeMillis() - stageStart);
            
            if (contours.isEmpty()) {
                callback.onError("No contours detected");
                return;
            }
            
            Log.d(TAG, "Stage 2: Contour detection complete - " + contours.size() + " contours");
            
            // * Stage 3: Contour Classification
            stageStart = System.currentTimeMillis();
            classifier.classifyContours(contours);
            stageTimes.put("classification", System.currentTimeMillis() - stageStart);
            
            Log.d(TAG, "Stage 3: Classification complete");
            
            // * Stage 4: Recognition
            stageStart = System.currentTimeMillis();
            List<HybridRecognitionRouter.RecognitionResult> recognitionResults = router.routeAndRecognizeAll(contours);
            stageTimes.put("recognition", System.currentTimeMillis() - stageStart);
            
            Log.d(TAG, "Stage 4: Recognition complete - " + recognitionResults.size() + " results");
            
            // * Stage 5: Character Grouping
            stageStart = System.currentTimeMillis();
            List<Word> words = grouper.groupCharactersIntoWords(contours);
            stageTimes.put("grouping", System.currentTimeMillis() - stageStart);
            
            Log.d(TAG, "Stage 5: Grouping complete - " + words.size() + " words");
            
            // * Stage 6: Medication Matching
            stageStart = System.currentTimeMillis();
            List<Word> correctedWords = matcher.matchAndCorrectWords(words);
            stageTimes.put("matching", System.currentTimeMillis() - stageStart);
            
            Log.d(TAG, "Stage 6: Matching complete - " + correctedWords.size() + " corrected words");
            
            // * Stage 7: Final Text Assembly
            stageStart = System.currentTimeMillis();
            String finalText = assembleFinalText(correctedWords);
            stageTimes.put("assembly", System.currentTimeMillis() - stageStart);
            
            long totalTime = System.currentTimeMillis() - startTime;
            Log.d(TAG, "Pipeline complete in " + totalTime + "ms");
            
            // * Create metadata
            Map<String, Object> metadata = createMetadata(contours, words, correctedWords, totalTime);
            
            // * Return success
            callback.onSuccess(finalText, calculateOverallConfidence(correctedWords), metadata);
            
        } catch (Exception e) {
            Log.e(TAG, "Error in handwriting recognition pipeline", e);
            callback.onError("Pipeline error: " + e.getMessage());
        }
    }
    
    /**
     * * Assemble final text from corrected words
     */
    private String assembleFinalText(List<Word> words) {
        if (words == null || words.isEmpty()) {
            return "";
        }
        
        StringBuilder textBuilder = new StringBuilder();
        int currentLine = -1;
        
        for (Word word : words) {
            // * Add line break if new line
            if (word.lineNumber != currentLine) {
                if (currentLine != -1) {
                    textBuilder.append("\n");
                }
                currentLine = word.lineNumber;
            } else {
                // * Add space between words on same line
                textBuilder.append(" ");
            }
            
            textBuilder.append(word.text);
        }
        
        return textBuilder.toString().trim();
    }
    
    /**
     * * Calculate overall confidence from word confidences
     */
    private float calculateOverallConfidence(List<Word> words) {
        if (words == null || words.isEmpty()) {
            return 0.0f;
        }
        
        float totalConfidence = 0.0f;
        for (Word word : words) {
            totalConfidence += word.confidence;
        }
        
        return totalConfidence / words.size();
    }
    
    /**
     * * Create metadata for the recognition result
     */
    private Map<String, Object> metadata = new HashMap<>();
    
    private Map<String, Object> createMetadata(List<CharacterBoundingBox> contours, 
                                            List<Word> words, 
                                            List<Word> correctedWords, 
                                            long totalTime) {
        Map<String, Object> metadata = new HashMap<>();
        
        // * Basic counts
        metadata.put("contourCount", contours.size());
        metadata.put("wordCount", words.size());
        metadata.put("correctedWordCount", correctedWords.size());
        metadata.put("characterCount", countCharacters(contours));
        
        // * Performance metrics
        metadata.put("totalTime", totalTime);
        metadata.put("stageTimes", stageTimes);
        
        // * Recognition sources
        int characterCount = 0, wordCount = 0, hybridCount = 0;
        for (CharacterBoundingBox contour : contours) {
            if (contour.source != null) {
                switch (contour.source) {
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
            }
        }
        metadata.put("characterRecognitions", characterCount);
        metadata.put("wordRecognitions", wordCount);
        metadata.put("hybridRecognitions", hybridCount);
        
        // * Correction statistics
        int correctedCount = 0;
        for (Word word : correctedWords) {
            if (word.isCorrected) {
                correctedCount++;
            }
        }
        metadata.put("correctionsApplied", correctedCount);
        
        // * Method used
        metadata.put("method", "Hybrid Character & Word Recognition");
        
        return metadata;
    }
    
    /**
     * * Count total characters recognized
     */
    private int countCharacters(List<CharacterBoundingBox> contours) {
        int count = 0;
        for (CharacterBoundingBox contour : contours) {
            if (contour.type == ContourType.CHARACTER) {
                count++;
            }
        }
        return count;
    }
    
    /**
     * * Get pipeline statistics
     */
    public String getPipelineStats() {
        if (stageTimes == null || stageTimes.isEmpty()) {
            return "No pipeline data available";
        }
        
        StringBuilder stats = new StringBuilder();
        stats.append("Pipeline Performance:\n");
        
        for (Map.Entry<String, Long> entry : stageTimes.entrySet()) {
            stats.append(String.format("  %s: %dms\n", entry.getKey(), entry.getValue()));
        }
        
        return stats.toString();
    }
    
    /**
     * * Clean up resources
     */
    public void cleanup() {
        if (characterEngine != null) {
            characterEngine.close();
        }
        if (wordEngine != null) {
            wordEngine.close();
        }
        Log.d(TAG, "Pipeline cleanup complete");
    }
    
    /**
     * * Callback interface for recognition results
     */
    public interface Callback {
        void onSuccess(String text, float confidence, Map<String, Object> metadata);
        void onError(String error);
    }
}
