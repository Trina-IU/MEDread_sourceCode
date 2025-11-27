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
 * Word-level recognition engine using existing cnn_handwritten_latest_model.tflite
 * Recognizes complete words/phrases with 36 medical classes
 * Renamed from CnnHandwritingOcr.java for clarity in hybrid pipeline
 */
public class WordRecognitionEngine {
    private static final String TAG = "WordRecognitionEngine";
    private static final String MODEL_PATH = "cnn_handwritten_latest_model.tflite";
    private static final String LABELS_PATH = "labels.txt";
    
    // * Model parameters (verified from existing model)
    private static final int INPUT_SIZE = 28;
    private static final int NUM_CLASSES = 47; // From labels.txt
    
    private Interpreter interpreter;
    private List<String> labels;
    private Context context;
    private boolean modelLoaded = false;
    
    public WordRecognitionEngine(Context context) {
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
            Log.d(TAG, "Word recognition model loaded successfully");
            
        } catch (IllegalArgumentException e) {
            Log.e(TAG, "Word model not compatible with this TFLite version: " + e.getMessage());
            Log.w(TAG, "Word recognition will not be available");
            modelLoaded = false;
            interpreter = null;
        } catch (IOException e) {
            Log.e(TAG, "Error loading word model", e);
            modelLoaded = false;
            interpreter = null;
        }
    }
    
    /**
     * * Load word labels from assets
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
            Log.d(TAG, "Loaded " + labels.size() + " word labels");
        } catch (IOException e) {
            Log.w(TAG, "No word labels file found, using class indices");
        }
    }
    
    /**
     * * Check if the model is loaded and ready
     */
    public boolean isModelLoaded() {
        return modelLoaded && interpreter != null;
    }
    
    /**
     * * Recognize a complete word/phrase from a 28x28 bitmap
     * @param bitmap 28x28 grayscale bitmap
     * @return Recognized word/phrase or empty string if not found
     */
    public String recognizeWord(Bitmap bitmap) {
        if (!modelLoaded || interpreter == null) {
            Log.w(TAG, "Word model not loaded, returning empty");
            return "";
        }
        
        if (bitmap == null) {
            Log.e(TAG, "Bitmap is null");
            return "";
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
            float[][] output = new float[1][getOutputSize()];
            
            // * Run inference
            interpreter.run(input, output);
            
            // * Process output to get best prediction
            String recognizedWord = processOutput(output[0]);
            
            Log.d(TAG, "Word recognition complete: " + recognizedWord);
            return recognizedWord;
            
        } catch (Exception e) {
            Log.e(TAG, "Error during word recognition", e);
            return "";
        }
    }
    
    /**
     * * Recognize word with confidence score
     * @param bitmap 28x28 grayscale bitmap
     * @return WordPrediction with text and confidence
     */
    public WordPrediction recognizeWordWithConfidence(Bitmap bitmap) {
        if (!modelLoaded || interpreter == null) {
            return new WordPrediction("", 0.0f, -1);
        }
        
        if (bitmap == null) {
            return new WordPrediction("", 0.0f, -1);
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
                    float gray = ((pixel >> 16) & 0xFF) * 0.299f + 
                                ((pixel >> 8) & 0xFF) * 0.587f + 
                                (pixel & 0xFF) * 0.114f;
                    input[0][y][x][0] = gray / 255.0f;
                }
            }
            
            // * Prepare output buffer
            float[][] output = new float[1][getOutputSize()];
            
            // * Run inference
            interpreter.run(input, output);
            
            // * Find best prediction with confidence
            int maxIndex = 0;
            float maxConfidence = output[0][0];
            for (int i = 1; i < output[0].length; i++) {
                if (output[0][i] > maxConfidence) {
                    maxConfidence = output[0][i];
                    maxIndex = i;
                }
            }
            
            String word = getWordFromIndex(maxIndex);
            return new WordPrediction(word, maxConfidence, maxIndex);
            
        } catch (Exception e) {
            Log.e(TAG, "Error during word recognition with confidence", e);
            return new WordPrediction("", 0.0f, -1);
        }
    }
    
    /**
     * * Get the output size of the model
     */
    private int getOutputSize() {
        if (interpreter == null) return 0;
        return interpreter.getOutputTensor(0).shape()[1];
    }
    
    /**
     * * Process model output to extract text
     */
    private String processOutput(float[] output) {
        if (output == null || output.length == 0) {
            return "";
        }
        
        // * Find the class with highest probability
        int maxIndex = 0;
        float maxValue = output[0];
        for (int i = 1; i < output.length; i++) {
            if (output[i] > maxValue) {
                maxValue = output[i];
                maxIndex = i;
            }
        }
        
        return getWordFromIndex(maxIndex);
    }
    
    /**
     * * Get word from class index
     */
    private String getWordFromIndex(int index) {
        if (index < 0 || index >= labels.size()) {
            return "Unknown";
        }
        return labels.get(index);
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
        
        return String.format("Word Model: %dx%d input, %d classes, %d labels", 
            INPUT_SIZE, INPUT_SIZE, NUM_CLASSES, labels.size());
    }
    
    /**
     * * Data class for word prediction with confidence
     */
    public static class WordPrediction {
        public String word;
        public float confidence;
        public int classIndex;
        
        public WordPrediction(String word, float confidence, int classIndex) {
            this.word = word;
            this.confidence = confidence;
            this.classIndex = classIndex;
        }
        
        public boolean isConfident(float threshold) {
            return confidence >= threshold;
        }
        
        @Override
        public String toString() {
            return String.format("WordPrediction{word='%s', conf=%.3f, class=%d}", 
                word, confidence, classIndex);
        }
    }
}
