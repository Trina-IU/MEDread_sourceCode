package com.example.med_sample.utils;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.util.Log;
import android.widget.Toast;
import android.os.Handler;
import android.os.Looper;

import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.DataType;
import org.tensorflow.lite.Tensor;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;

/**
 * Dedicated CNN OCR helper for handwritten text recognition using cnn_handwritten_V2_model.tflite
 * Processes 300x300 grayscale images and returns recognized text
 */
public class CnnHandwritingOcr {
    private static final String TAG = "CnnHandwritingOcr";
    private static final String MODEL_PATH = "cnn_handwritten_latest_model.tflite";
    private static final String FALLBACK_MODEL_PATH = "crnn_handwriting_model.tflite";
    private static final String LABELS_PATH = "character_labels.txt";
    
    private Interpreter interpreter;
    private List<String> labels;
    private Context context;
    private boolean modelLoaded = false;
    private Bitmap lastProcessedBitmap = null;
    private String loadError = null;
    
    public CnnHandwritingOcr(Context context) {
        this.context = context;
        loadModel();
        loadLabels();
    }
    
    /**
     * Load the TFLite model from assets with enhanced compatibility and fallback
     */
    private void loadModel() {
        // Try primary model first
        if (tryLoadModel(MODEL_PATH)) {
            Log.d(TAG, "Primary CNN model loaded successfully: " + MODEL_PATH);
            return;
        }
        
        // Try fallback model if primary fails
        Log.w(TAG, "Primary model failed, trying fallback: " + FALLBACK_MODEL_PATH);
        if (tryLoadModel(FALLBACK_MODEL_PATH)) {
            Log.d(TAG, "Fallback CNN model loaded successfully: " + FALLBACK_MODEL_PATH);
            return;
        }
        
        // Both models failed
        Log.e(TAG, "Both primary and fallback models failed to load");
        modelLoaded = false;
        interpreter = null;
    }
    
    /**
     * Try to load a specific model file
     */
    private boolean tryLoadModel(String modelPath) {
        try {
            AssetFileDescriptor fileDescriptor = context.getAssets().openFd(modelPath);
            FileInputStream inputStream = new FileInputStream(fileDescriptor.getFileDescriptor());
            FileChannel fileChannel = inputStream.getChannel();
            long startOffset = fileDescriptor.getStartOffset();
            long declaredLength = fileDescriptor.getDeclaredLength();
            MappedByteBuffer modelBuffer = fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength);
            
            // * Enhanced TFLite options for better compatibility
            Interpreter.Options options = new Interpreter.Options();
            options.setNumThreads(2); // * Reduced from 4 to 2 for stability
            options.setUseNNAPI(false); // * Disable NNAPI for compatibility
            options.setUseXNNPACK(false); // * Disable XNNPACK for compatibility
            
            interpreter = new Interpreter(modelBuffer, options);
            modelLoaded = true;
            loadError = null;
            return true;
        } catch (IllegalArgumentException e) {
            Log.w(TAG, "Model " + modelPath + " not compatible: " + e.getMessage());
            loadError = "IllegalArgumentException: " + e.getMessage();
            return false;
        } catch (IOException e) {
            Log.w(TAG, "Error loading model " + modelPath + ": " + e.getMessage());
            loadError = "IOException: " + e.getMessage();
            return false;
        } catch (Exception e) {
            Log.w(TAG, "Unexpected error loading model " + modelPath + ": " + e.getMessage());
            loadError = "Unexpected error: " + e.getMessage();
            return false;
        }
    }
    
    /**
     * Load labels from assets if available
     */
    private void loadLabels() {
        labels = new ArrayList<>();
        java.io.BufferedReader reader = null;
        try {
            reader = new java.io.BufferedReader(new java.io.InputStreamReader(context.getAssets().open(LABELS_PATH)));
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    labels.add(line.trim());
                }
            }
            Log.d(TAG, "Loaded " + labels.size() + " labels");
        } catch (IOException e) {
            Log.w(TAG, "No labels file found, using class indices");
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (IOException ignored) {}
            }
        }
    }
    
    /**
     * Check if the CNN model is loaded and ready for inference
     * @return true if model is loaded, false otherwise
     */
    public boolean isModelLoaded() {
        return modelLoaded && interpreter != null;
    }
    
    /**
     * Process a 300x300 bitmap and return recognized text
     * @param bitmap 300x300 grayscale bitmap
     * @return recognized text or empty string if no text found
     */
    public String recognizeText(Bitmap bitmap) {
        if (!modelLoaded || interpreter == null) {
            Log.w(TAG, "CNN model not loaded");
            return "[CNN DEBUG]\nModel: " + MODEL_PATH + 
                   "\nStatus: NOT LOADED" +
                   "\nInterpreter: " + (interpreter == null ? "null" : "exists") +
                   "\nLoad Error: " + (loadError != null ? loadError : "unknown");
        }
        
        if (bitmap == null) {
            Log.e(TAG, "Bitmap is null");
            return "";
        }
        
        try {
            // Ensure bitmap is 300x300
            Bitmap processedBitmap = bitmap;
            if (bitmap.getWidth() != 300 || bitmap.getHeight() != 300) {
                processedBitmap = Bitmap.createScaledBitmap(bitmap, 300, 300, true);
            }

            // Inspect input tensor
            Tensor inTensor = interpreter.getInputTensor(0);
            int[] inShape = inTensor.shape();
            DataType inType = inTensor.dataType();
            Log.d(TAG, "Input tensor shape=" + java.util.Arrays.toString(inShape) + ", type=" + inType);

            int batch = inShape.length > 0 ? inShape[0] : 1;
            int height = inShape.length > 1 ? inShape[1] : 300;
            int width = inShape.length > 2 ? inShape[2] : 300;
            int channels = inShape.length > 3 ? inShape[3] : 1;

            // Build input buffer according to tensor type
            Object inputBuffer;
            if (inType == DataType.UINT8) {
                // Quantized path: use bytes 0..255
                byte[] bytes = new byte[batch * height * width * channels];
                int idx = 0;
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        int pixel = processedBitmap.getPixel(x, y);
                        int r = (pixel >> 16) & 0xFF;
                        int g = (pixel >> 8) & 0xFF;
                        int b = (pixel) & 0xFF;
                        if (channels == 1) {
                            int gray = (int)(r * 0.299f + g * 0.587f + b * 0.114f);
                            bytes[idx++] = (byte)(gray & 0xFF);
                        } else {
                            bytes[idx++] = (byte)(r & 0xFF);
                            bytes[idx++] = (byte)(g & 0xFF);
                            bytes[idx++] = (byte)(b & 0xFF);
                        }
                    }
                }
                inputBuffer = java.nio.ByteBuffer.wrap(bytes);
            } else {
                // Float path: normalize to [0,1]
                ByteBuffer fb = ByteBuffer.allocateDirect(batch * height * width * channels * 4);
                fb.order(ByteOrder.nativeOrder());
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        int pixel = processedBitmap.getPixel(x, y);
                        float r = ((pixel >> 16) & 0xFF) / 255.0f;
                        float g = ((pixel >> 8) & 0xFF) / 255.0f;
                        float b = (pixel & 0xFF) / 255.0f;
                        if (channels == 1) {
                            float gray = r * 0.299f + g * 0.587f + b * 0.114f;
                            fb.putFloat(gray);
                        } else {
                            fb.putFloat(r);
                            fb.putFloat(g);
                            fb.putFloat(b);
                        }
                    }
                }
                inputBuffer = fb;
            }

            // Prepare output buffer based on output tensor
            Tensor outTensor = interpreter.getOutputTensor(0);
            int[] outShape = outTensor.shape();
            DataType outType = outTensor.dataType();
            Log.d(TAG, "Output tensor shape=" + java.util.Arrays.toString(outShape) + ", type=" + outType);
            int outSize = 1;
            for (int v : outShape) outSize *= v;

            float[] outFloats = new float[outSize];
            if (outType == DataType.UINT8) {
                byte[] outBytes = new byte[outSize];
                interpreter.run(inputBuffer, outBytes);
                for (int i = 0; i < outSize; i++) {
                    outFloats[i] = (outBytes[i] & 0xFF) / 255.0f;
                }
            } else {
                float[] tmp = new float[outSize];
                interpreter.run(inputBuffer, tmp);
                System.arraycopy(tmp, 0, outFloats, 0, outSize);
            }

            // If output is a sequence [T, C] or [1, T, C], do greedy (CTC-like) decoding
            String recognizedText;
            if (outShape.length == 3 || (outShape.length == 2 && outShape[0] > 1)) {
                recognizedText = decodeSequence(outFloats, outShape);
            } else {
                // Log top-5 scores for debugging (classification case)
                logTopK(outFloats, 5);
                recognizedText = processOutput(outFloats);
            }
            
            // Save processed bitmap for debugging
            lastProcessedBitmap = processedBitmap;

            // If result is empty, return detailed diagnostic info instead of empty string
            if (recognizedText == null || recognizedText.trim().isEmpty()) {
                String diagnostics = String.format(
                    "[CNN DEBUG]\nModel: %s\nInput: %s %s\nOutput: %s %s\nBitmap: %dx%d\nResult: EMPTY",
                    MODEL_PATH,
                    java.util.Arrays.toString(inShape), inType,
                    java.util.Arrays.toString(outShape), outType,
                    processedBitmap.getWidth(), processedBitmap.getHeight()
                );
                Log.w(TAG, diagnostics);
                showToast("CNN returned empty - check text field for details");
                return diagnostics; // Return diagnostics instead of empty string
            }

            Log.d(TAG, "CNN recognized: " + recognizedText);
            return recognizedText;
            
        } catch (Exception e) {
            Log.e(TAG, "Error during CNN inference", e);
            showToast("CNN error: " + e.getMessage());
            // Return diagnostic info instead of empty string
            return String.format(
                "[CNN DEBUG]\nModel: %s\nError: %s\nStack: %s",
                MODEL_PATH,
                e.getMessage(),
                e.getClass().getSimpleName()
            );
        }
    }
    
    /**
     * Get the output size of the model
     */
    private int getOutputSize() {
        if (interpreter == null) return 0;
        return interpreter.getOutputTensor(0).shape()[1];
    }
    
    /**
     * Process model output to extract text
     */
    private String processOutput(float[] output) {
        if (output == null || output.length == 0) {
            return "";
        }
        
        // Find the class with highest probability
        int maxIndex = 0;
        float maxValue = output[0];
        for (int i = 1; i < output.length; i++) {
            if (output[i] > maxValue) {
                maxValue = output[i];
                maxIndex = i;
            }
        }
        
        // If we have labels, use them; otherwise return class index
        if (labels != null && maxIndex < labels.size()) {
            return labels.get(maxIndex);
        } else {
            return String.valueOf(maxIndex);
        }
    }

    private void logTopK(float[] scores, int k) {
        if (scores == null || scores.length == 0) return;
        int n = Math.min(k, scores.length);
        int[] idx = new int[n];
        float[] val = new float[n];
        for (int i = 0; i < scores.length; i++) {
            float s = scores[i];
            int pos = -1;
            for (int j = 0; j < n; j++) {
                if (pos == -1 || s > val[j]) { pos = j; break; }
            }
            if (pos != -1) {
                for (int j = n - 1; j > pos; j--) { val[j] = val[j-1]; idx[j] = idx[j-1]; }
                val[pos] = s; idx[pos] = i;
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Top ").append(n).append(": ");
        for (int i = 0; i < n; i++) {
            String label = (labels != null && idx[i] < labels.size()) ? labels.get(idx[i]) : String.valueOf(idx[i]);
            sb.append("[").append(label).append("=" ).append(val[i]).append("] ");
        }
        Log.d(TAG, sb.toString());
    }

    // Greedy decoder for sequence outputs [T, C] or [1, T, C]
    private String decodeSequence(float[] flat, int[] shape) {
        int timeSteps;
        int numClasses;
        if (shape.length == 3) { // [1, T, C] or [B, T, C]
            timeSteps = shape[1];
            numClasses = shape[2];
        } else if (shape.length == 2) { // [T, C]
            timeSteps = shape[0];
            numClasses = shape[1];
        } else {
            // Fallback
            return processOutput(flat);
        }

        // Assume CTC-style: last class is blank if labels suggest so
        int blankIndex = (labels != null && labels.size() + 1 == numClasses) ? (numClasses - 1) : (numClasses - 1);

        StringBuilder sb = new StringBuilder();
        int prevClass = -1;
        for (int t = 0; t < timeSteps; t++) {
            int offset = t * numClasses;
            int argMax = 0;
            float maxVal = flat[offset];
            for (int c = 1; c < numClasses; c++) {
                float v = flat[offset + c];
                if (v > maxVal) { maxVal = v; argMax = c; }
            }
            // Collapse repeats and remove blanks
            if (argMax != blankIndex && argMax != prevClass) {
                if (labels != null && argMax < labels.size()) {
                    sb.append(labels.get(argMax));
                } else {
                    // If labels missing, append index as placeholder
                    sb.append((char) ('a' + (argMax % 26)));
                }
            }
            prevClass = argMax;
        }

        String result = sb.toString();
        Log.d(TAG, "Greedy decoded sequence: '" + result + "'");
        return result;
    }
    
    /**
     * Get the last processed bitmap for debugging
     */
    public Bitmap getLastProcessedBitmap() {
        return lastProcessedBitmap;
    }
    
    /**
     * Show toast message on UI thread
     */
    private void showToast(String message) {
        new Handler(Looper.getMainLooper()).post(() -> {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show();
        });
    }
    
    /**
     * Clean up resources
     */
    public void close() {
        if (interpreter != null) {
            interpreter.close();
            interpreter = null;
        }
    }
}
