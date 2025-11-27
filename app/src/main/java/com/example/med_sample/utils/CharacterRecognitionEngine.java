package com.example.med_sample.utils;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.util.Log;

import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;

/**
 * Character recognition engine using EMNIST-based CNN model
 * Recognizes individual 28x28 characters with 47 classes (0-9, A-Z, a-z subset)
 */
public class CharacterRecognitionEngine {
    private static final String TAG = "CharacterRecognitionEngine";
    private static final String MODEL_PATH = "medread_character_recognition.tflite";
    private static final String LABELS_PATH = "character_labels.txt";
    
    // * Model parameters
    private static final int INPUT_SIZE = 28;
    private static final int NUM_CLASSES = 47;
    private static final int TOP_K = 3; // Return top 3 predictions
    
    private Interpreter interpreter;
    private List<String> labels;
    private Context context;
    private boolean modelLoaded = false;
    
    public CharacterRecognitionEngine(Context context) {
        this.context = context;
        loadModel();
        loadLabels();
    }
    
    /**
     * * Load the TFLite model from assets
     */
    private void loadModel() {
        try {
            AssetFileDescriptor fileDescriptor = context.getAssets().openFd(MODEL_PATH);
            FileInputStream inputStream = new FileInputStream(fileDescriptor.getFileDescriptor());
            FileChannel fileChannel = inputStream.getChannel();
            long startOffset = fileDescriptor.getStartOffset();
            long declaredLength = fileDescriptor.getDeclaredLength();
            MappedByteBuffer modelBuffer = fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength);
            
            interpreter = new Interpreter(modelBuffer);
            modelLoaded = true;
            Log.d(TAG, "Character recognition model loaded successfully");
            
        } catch (IllegalArgumentException e) {
            Log.e(TAG, "Character model not compatible with this TFLite version: " + e.getMessage());
            Log.w(TAG, "Character recognition will not be available");
            modelLoaded = false;
            interpreter = null;
        } catch (IOException e) {
            Log.e(TAG, "Error loading character model", e);
            modelLoaded = false;
            interpreter = null;
        }
    }
    
    /**
     * * Load character labels from assets
     */
    private void loadLabels() {
        labels = new ArrayList<>();
        try {
            String labelContent = new String(context.getAssets().open(LABELS_PATH).readAllBytes());
            String[] labelArray = labelContent.split("\n");
            for (String label : labelArray) {
                if (!label.trim().isEmpty()) {
                    labels.add(label.trim());
                }
            }
            Log.d(TAG, "Loaded " + labels.size() + " character labels");
        } catch (IOException e) {
            Log.w(TAG, "No character labels file found, using class indices");
            // * Create default labels for 47 classes
            createDefaultLabels();
        }
    }
    
    /**
     * * Create default labels for EMNIST 47 classes
     */
    private void createDefaultLabels() {
        labels.clear();
        // * 0-9 (10 classes)
        for (int i = 0; i < 10; i++) {
            labels.add(String.valueOf(i));
        }
        // * A-Z (26 classes)
        for (char c = 'A'; c <= 'Z'; c++) {
            labels.add(String.valueOf(c));
        }
        // * a, b, d, e, f, g, h, n, q, r, t (11 classes)
        char[] lowercase = {'a', 'b', 'd', 'e', 'f', 'g', 'h', 'n', 'q', 'r', 't'};
        for (char c : lowercase) {
            labels.add(String.valueOf(c));
        }
        Log.d(TAG, "Created default labels for 47 classes");
    }
    
    /**
     * * Check if the model is loaded and ready
     */
    public boolean isModelLoaded() {
        return modelLoaded && interpreter != null;
    }
    
    /**
     * * Recognize a single character from a 28x28 bitmap
     * @param bitmap 28x28 grayscale bitmap
     * @return List of top-k character predictions
     */
    public List<CharacterPrediction> recognizeCharacter(Bitmap bitmap) {
        if (!modelLoaded || interpreter == null) {
            Log.w(TAG, "Character model not loaded, returning empty predictions");
            return new ArrayList<>();
        }
        
        if (bitmap == null) {
            Log.e(TAG, "Bitmap is null");
            return new ArrayList<>();
        }
        
        try {
            // * Ensure bitmap is 28x28
            Bitmap processedBitmap = bitmap;
            if (bitmap.getWidth() != INPUT_SIZE || bitmap.getHeight() != INPUT_SIZE) {
                processedBitmap = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true);
            }
            
            // * Convert to grayscale and normalize to [0,1]
            float[][][][] input = new float[1][INPUT_SIZE][INPUT_SIZE][1];
            for (int y = 0; y < INPUT_SIZE; y++) {
                for (int x = 0; x < INPUT_SIZE; x++) {
                    int pixel = processedBitmap.getPixel(x, y);
                    // * Convert to grayscale using standard weights
                    float gray = ((pixel >> 16) & 0xFF) * 0.299f + 
                                ((pixel >> 8) & 0xFF) * 0.587f + 
                                (pixel & 0xFF) * 0.114f;
                    // * Normalize to [0,1]
                    input[0][y][x][0] = gray / 255.0f;
                }
            }
            
            // * Prepare output buffer
            float[][] output = new float[1][NUM_CLASSES];
            
            // * Run inference
            interpreter.run(input, output);
            
            // * Process output to get top-k predictions
            List<CharacterPrediction> predictions = processOutput(output[0]);
            
            Log.d(TAG, "Character recognition complete, found " + predictions.size() + " predictions");
            return predictions;
            
        } catch (Exception e) {
            Log.e(TAG, "Error during character recognition", e);
            return new ArrayList<>();
        }
    }
    
    /**
     * * Process model output to get top-k predictions
     */
    private List<CharacterPrediction> processOutput(float[] output) {
        List<CharacterPrediction> predictions = new ArrayList<>();
        
        if (output == null || output.length == 0) {
            return predictions;
        }
        
        // * Create list of (index, probability) pairs
        List<PredictionPair> pairs = new ArrayList<>();
        for (int i = 0; i < output.length; i++) {
            pairs.add(new PredictionPair(i, output[i]));
        }
        
        // * Sort by probability (descending)
        pairs.sort((a, b) -> Float.compare(b.probability, a.probability));
        
        // * Get top-k predictions
        int k = Math.min(TOP_K, pairs.size());
        for (int i = 0; i < k; i++) {
            PredictionPair pair = pairs.get(i);
            char character = getCharacterFromIndex(pair.index);
            String className = getClassNameFromIndex(pair.index);
            
            CharacterPrediction prediction = new CharacterPrediction(
                character, pair.probability, pair.index, className);
            predictions.add(prediction);
        }
        
        return predictions;
    }
    
    /**
     * * Get character from class index
     */
    private char getCharacterFromIndex(int index) {
        if (index < 0 || index >= labels.size()) {
            return '?'; // Unknown character
        }
        String label = labels.get(index);
        return label.length() > 0 ? label.charAt(0) : '?';
    }
    
    /**
     * * Get class name from index
     */
    private String getClassNameFromIndex(int index) {
        if (index < 0 || index >= labels.size()) {
            return "Unknown";
        }
        return labels.get(index);
    }
    
    /**
     * * Helper class for sorting predictions
     */
    private static class PredictionPair {
        int index;
        float probability;
        
        PredictionPair(int index, float probability) {
            this.index = index;
            this.probability = probability;
        }
    }
    
    /**
     * * Clean up resources
     */
    public void close() {
        if (interpreter != null) {
            interpreter.close();
            interpreter = null;
        }
        modelLoaded = false;
    }
    
    /**
     * * Get model information
     */
    public String getModelInfo() {
        if (!modelLoaded) {
            return "Model not loaded";
        }
        
        return String.format("Character Model: %dx%d input, %d classes, %d labels", 
            INPUT_SIZE, INPUT_SIZE, NUM_CLASSES, labels.size());
    }
}
