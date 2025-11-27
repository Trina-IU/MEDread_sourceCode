package com.example.med_sample.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

/**
 * * TEXT RECOGNITION HELPER (TRAINED MODEL PRIMARY)
 * ! Uses custom trained AI model as primary OCR with ML Kit fallback
 * ? Provides maximum accuracy for handwritten medical prescriptions
 */
public class TextRecognitionHelper {
    private static final String TAG = "TextRecognitionHelper";
    
    private final Context context;
    private final DualModelOcrHelper dualModelOcrHelper;
    private final TextRecognizer textRecognizer;
    private final TrainedOcrHelper trainedOcrHelper;
    
    public interface OcrCallback {
        void onSuccess(String text, double confidence);
        void onError(String error);
    }
    
    public TextRecognitionHelper(Context context) {
        this.context = context.getApplicationContext();
        this.dualModelOcrHelper = new DualModelOcrHelper(context);
        this.textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        this.trainedOcrHelper = new TrainedOcrHelper(context);
        Log.d(TAG, "TextRecognitionHelper initialized (Trained model primary with ML Kit fallback)");
    }
    
    /**
     * * Default constructor for compatibility
     */
    public TextRecognitionHelper() {
        this.context = null;
        this.dualModelOcrHelper = null;
        this.textRecognizer = null;
        this.trainedOcrHelper = null;
        Log.d(TAG, "TextRecognitionHelper initialized (default constructor)");
    }
    
    /**
     * * Extract text using trained model with ML Kit fallback
     */
    public void extractTextFromImage(Bitmap bitmap, OcrCallback callback) {
        if (bitmap == null) {
            callback.onError("Bitmap is null");
            return;
        }
        
        Log.d(TAG, "Starting OCR with trained model + ML Kit fallback");
        
        // * Try trained model first for maximum accuracy
        tryTrainedModelFirst(bitmap, callback);
    }
    
    /**
     * * Try trained model OCR first
     */
    private void tryTrainedModelFirst(Bitmap bitmap, OcrCallback callback) {
        if (trainedOcrHelper == null) {
            Log.e(TAG, "Trained model helper not available, falling back to ML Kit");
            tryMlKitFallback(bitmap, callback);
            return;
        }
        
        Log.d(TAG, "Attempting trained model OCR first...");
        trainedOcrHelper.processImage(bitmap, new TrainedOcrHelper.TrainedOcrCallback() {
            @Override
            public void onSuccess(String text, double confidence) {
                Log.d(TAG, "Trained model OCR successful (displayed as CNN): '" + text + "' (conf: " + confidence + ")");
                callback.onSuccess("[TRAINED] " + text, confidence);  // Add marker for UI
            }
            
            @Override
            public void onError(String error) {
                Log.e(TAG, "Trained model OCR failed: " + error + ", falling back to ML Kit");
                tryMlKitFallback(bitmap, callback);
            }
        });
    }
    
    /**
     * * Try ML Kit OCR as fallback
     */
    private void tryMlKitFallback(Bitmap bitmap, OcrCallback callback) {
        if (textRecognizer == null) {
            Log.e(TAG, "TextRecognizer not available");
            callback.onError("All OCR methods failed");
            return;
        }
        
        Log.d(TAG, "Attempting ML Kit OCR fallback...");
        
        // Convert bitmap to InputImage
        com.google.mlkit.vision.common.InputImage inputImage = com.google.mlkit.vision.common.InputImage.fromBitmap(bitmap, 0);
        
        // Process with ML Kit
        textRecognizer.process(inputImage)
            .addOnSuccessListener(visionText -> {
                String text = visionText.getText();
                Log.d(TAG, "ML Kit OCR fallback result: '" + text + "'");
                
                if (text != null && !text.trim().isEmpty()) {
                    Log.d(TAG, "ML Kit OCR fallback successful");
                    callback.onSuccess(text, 0.8); // Default confidence
                } else {
                    Log.w(TAG, "ML Kit OCR fallback returned empty text");
                    callback.onError("All OCR methods failed - no text detected");
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "ML Kit OCR fallback failed: " + e.getMessage());
                callback.onError("All OCR methods failed: " + e.getMessage());
            });
    }
    
    /**
     * * Recognize text (compatibility method)
     */
    public void recognizeText(com.google.mlkit.vision.common.InputImage image, TextRecognitionCallback callback) {
        if (textRecognizer == null) {
            callback.onError("TextRecognizer not initialized");
            return;
        }
        
        try {
            // Use real ML Kit TextRecognizer
            textRecognizer.process(image)
                .addOnSuccessListener(visionText -> {
                    String text = visionText.getText();
                    if (text != null && !text.trim().isEmpty()) {
                        callback.onSuccess(text, 0.8);
                    } else {
                        callback.onSuccess("", 0.0);
                    }
                })
                .addOnFailureListener(e -> {
                    callback.onError("Text recognition failed: " + e.getMessage());
                });
        } catch (Exception e) {
            callback.onError("Text recognition failed: " + e.getMessage());
        }
    }
    
    /**
     * * Recognize text with Bitmap (compatibility method)
     */
    public void recognizeText(Bitmap bitmap, TextRecognitionCallback callback) {
        extractTextFromImage(bitmap, new OcrCallback() {
            @Override
            public void onSuccess(String text, double confidence) {
                callback.onSuccess(text, confidence);
            }
            
            @Override
            public void onError(String error) {
                callback.onError(error);
            }
        });
    }
    
    /**
     * * Text recognition callback interface
     */
    public interface TextRecognitionCallback {
        void onSuccess(String text, double confidence);
        void onError(String error);
    }
    
    /**
     * * Close (compatibility method)
     */
    public void close() {
        release();
    }
    
    /**
     * * Release resources
     */
    public void release() {
        if (dualModelOcrHelper != null) {
            // Clean up dual model OCR helper if needed
        }
        if (textRecognizer != null) {
            textRecognizer.close();
        }
        if (trainedOcrHelper != null) {
            trainedOcrHelper.cleanup();
        }
        Log.d(TAG, "TextRecognitionHelper resources released");
    }
}








