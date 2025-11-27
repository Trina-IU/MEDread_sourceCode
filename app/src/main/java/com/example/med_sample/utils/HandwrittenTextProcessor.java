package com.example.med_sample.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

/**
 * * HANDWRITTEN TEXT PROCESSOR (LEGACY COMPATIBILITY)
 * ! This is a compatibility wrapper for the new OCR system
 * ? Maintains backward compatibility while using new architecture
 */
public class HandwrittenTextProcessor {
    private static final String TAG = "HandwrittenTextProcessor";
    
    private final Context context;
    private final DualModelOcrHelper dualModelOcrHelper;
    
    public interface OcrCallback {
        void onSuccess(String text, double confidence);
        void onError(String error);
    }
    
    public HandwrittenTextProcessor(Context context) {
        this.context = context.getApplicationContext();
        this.dualModelOcrHelper = new DualModelOcrHelper(context);
        Log.d(TAG, "HandwrittenTextProcessor initialized (compatibility wrapper)");
    }
    
    /**
     * * Process handwritten image (compatibility method)
     */
    public void processHandwrittenImage(Bitmap bitmap, HandwrittenTextCallback callback) {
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
     * * Handwritten text callback interface
     */
    public interface HandwrittenTextCallback {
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
     * * Extract text using new ensemble system
     */
    public void extractTextFromImage(Bitmap bitmap, OcrCallback callback) {
        if (bitmap == null) {
            callback.onError("Bitmap is null");
            return;
        }
        
        Log.d(TAG, "Using new ensemble system for OCR (HandwrittenText compatibility)");
        dualModelOcrHelper.performOcr(bitmap, new DualModelOcrHelper.OcrCallback() {
            @Override
            public void onSuccess(DualModelOcrHelper.OcrResult result) {
                Log.d(TAG, "OCR success via " + result.modelUsed + ": " + result.confidence);
                callback.onSuccess(result.text, result.confidence);
            }
            
            @Override
            public void onError(String error) {
                Log.e(TAG, "OCR failed: " + error);
                callback.onError(error);
            }
        });
    }
    
    /**
     * * Release resources
     */
    public void release() {
        if (dualModelOcrHelper != null) {
            // Clean up dual model OCR helper if needed
        }
        Log.d(TAG, "HandwrittenTextProcessor resources released");
    }
}


