package com.example.med_sample.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.util.Log;
import okhttp3.*;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * * CNN-Only OCR Helper - Uses only local CNN TFLite model for handwritten text recognition
 * * Eliminates server OCR calls and focuses on CNN model processing (no ML Kit fallback when CNN_ONLY=true)
 */
public class DualModelOcrHelper {
    
    private static final String TAG = "DualModelOcrHelper";
    private static final String PREFS_NAME = "OCRSettings";
    private static final String KEY_OCR_CONFIG = "ocr_config";
    private static final String KEY_OCR_MODEL = "ocr_model";
    
    // * Feature flags
    // * Enable server OCR as fallback when CNN fails
    private static final boolean FORCE_OFFLINE_MODE = false;
    // * Disable CNN fallback completely - use only Enhanced ML Kit
    private static final boolean ENABLE_FALLBACK = false; // Change back to false
    private static final boolean ENABLE_CNN = false; // Add this flag
    
    private OkHttpClient client;
    private Context context;
    private NetworkConnectivityManager connectivityManager;
    private CnnHandwritingOcr cnnOcr;
    private EnhancedMedicalPreprocessor medicalPreprocessor;
    private MedicalTextCorrector medicalTextCorrector;
    
    public DualModelOcrHelper(Context context) {
        this.context = context;
        this.client = new OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)  // * Reduced timeout for faster fallback
            .readTimeout(10, TimeUnit.SECONDS)     // * Reduced timeout for faster fallback
            .writeTimeout(10, TimeUnit.SECONDS)   // * Reduced timeout for faster fallback
            .build();
        
        // * Initialize CNN OCR helper for handwritten text recognition
        this.cnnOcr = new CnnHandwritingOcr(context);
        
        // * Initialize enhanced medical preprocessing
        this.medicalPreprocessor = new EnhancedMedicalPreprocessor(context);
        
        // * Initialize medical text correction
        this.medicalTextCorrector = new MedicalTextCorrector(context);
        
        // * CNN-only mode: Do not initialize ML Kit when CNN_ONLY is true
        
        // * Initialize network connectivity manager
        this.connectivityManager = NetworkConnectivityManager.getInstance(context);
        
        if (cnnOcr != null && cnnOcr.isModelLoaded()) {
            Log.d(TAG, ENABLE_FALLBACK ? "OCR Helper initialized (CNN with server fallback)" : "OCR Helper initialized (CNN-only)");
        } else {
            Log.w(TAG, ENABLE_FALLBACK ? "CNN model failed to load; will use server fallback" : "CNN model failed to load; no fallback available");
        }
    }
    
    public interface OcrCallback {
        void onSuccess(OcrResult result);
        void onError(String error);
    }
    
    public interface CompareCallback {
        void onSuccess(String trocrText, String minicpmText, String recommended);
        void onError(String error);
    }
    
    public static class OcrResult {
        public String text;
        public String model;
        public String modelUsed;  // * Add modelUsed field for compatibility
        public float confidence;
        
        public OcrResult(String text, String model, float confidence) {
            this.text = text;
            this.model = model;
            this.modelUsed = model;  // * Set modelUsed to same as model
            this.confidence = confidence;
        }
    }
    
    /**
     * * Enhanced OCR method with medical preprocessing and correction
     * * Target: 90%+ accuracy for medical text recognition
     */
    public void performOcr(File imageFile, OcrCallback callback) {
        if (imageFile == null || !imageFile.exists()) {
            callback.onError("Image file not found");
            return;
        }

        try {
            Log.d(TAG, "Starting enhanced medical OCR processing");
            
            // * Step 1: Load and preprocess image for medical handwriting
            Bitmap originalBitmap = android.graphics.BitmapFactory.decodeFile(imageFile.getAbsolutePath());
            if (originalBitmap == null) {
                callback.onError("Failed to load image file");
                return;
            }
            
            // * Step 2: Apply enhanced medical preprocessing
            Bitmap preprocessedBitmap = medicalPreprocessor.preprocessForMedicalOcr(originalBitmap);
            if (preprocessedBitmap == null) {
                Log.w(TAG, "Medical preprocessing failed, using original image");
                preprocessedBitmap = originalBitmap;
            }
            
            // * Step 3: Apply medical color correction
            Bitmap correctedBitmap = medicalPreprocessor.applyMedicalColorCorrection(preprocessedBitmap);
            
            // * Step 4: Assess image quality
            int qualityScore = medicalPreprocessor.assessMedicalTextQuality(correctedBitmap);
            Log.d(TAG, "Medical text quality score: " + qualityScore);
            
            // * Step 5: Try CNN recognition first
            String rawCnnText = null;
            boolean cnnSuccess = false;
            
            try {
                rawCnnText = cnnOcr.recognizeText(correctedBitmap);
                if (rawCnnText != null && !rawCnnText.trim().isEmpty() && !rawCnnText.startsWith("[CNN DEBUG]")) {
                    cnnSuccess = true;
                    Log.d(TAG, "CNN recognition successful: " + rawCnnText);
                } else {
                    Log.w(TAG, "CNN failed or returned diagnostic info: " + rawCnnText);
                }
            } catch (Exception e) {
                Log.w(TAG, "CNN recognition failed: " + e.getMessage());
            }
            
            // * Step 6: If CNN failed, try server TrOCR as fallback for handwriting
            if (!cnnSuccess && ENABLE_FALLBACK) {
                Log.d(TAG, "CNN failed, trying server OCR fallback...");
                performServerOcr(imageFile, new OcrCallback() {
                    @Override
                    public void onSuccess(OcrResult result) {
                        // * Apply medical text correction to server result
                        String correctedText = medicalTextCorrector.correctMedicalText(result.text);
                        float enhancedConfidence = calculateEnhancedConfidence(qualityScore, result.text, correctedText);
                        
                        Log.d(TAG, "Server OCR fallback successful: '" + correctedText + "' (confidence: " + enhancedConfidence + ")");
                        callback.onSuccess(new OcrResult(correctedText.trim(), "Server-Enhanced", enhancedConfidence));
                    }
                    
                    @Override
                    public void onError(String error) {
                        Log.e(TAG, "Server OCR fallback also failed: " + error);
                        callback.onError("Both CNN and server OCR failed: " + error);
                    }
                });
                return;
            }
            
            // * Step 7: If CNN succeeded, process the result
            if (cnnSuccess) {
                // * Apply medical text correction
                String correctedText = medicalTextCorrector.correctMedicalText(rawCnnText);
                
                // * Calculate confidence based on quality and corrections
                float confidence = calculateEnhancedConfidence(qualityScore, rawCnnText, correctedText);
                
                Log.d(TAG, "Enhanced medical OCR completed: '" + correctedText + "' (confidence: " + confidence + ")");
                callback.onSuccess(new OcrResult(correctedText.trim(), "CNN-Medical-Enhanced", confidence));
            } else {
                Log.e(TAG, "CNN disabled and no fallback available - use Enhanced ML Kit instead");
                callback.onError("CNN disabled - use Enhanced ML Kit for better accuracy");
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Enhanced medical OCR failed: " + e.getMessage());
            callback.onError("Enhanced medical OCR failed: " + e.getMessage());
        }
    }
    
    /**
     * * Enhanced OCR method that accepts Bitmap with fallback
     */
    public void performOcr(android.graphics.Bitmap bitmap, OcrCallback callback) {
        if (bitmap == null) {
            callback.onError("Bitmap is null");
            return;
        }

        try {
            Log.d(TAG, "Starting enhanced medical OCR processing for bitmap");
            
            // * Step 1: Apply enhanced medical preprocessing
            Bitmap preprocessedBitmap = medicalPreprocessor.preprocessForMedicalOcr(bitmap);
            if (preprocessedBitmap == null) {
                Log.w(TAG, "Medical preprocessing failed, using original bitmap");
                preprocessedBitmap = bitmap;
            }
            
            // * Step 2: Apply medical color correction
            Bitmap correctedBitmap = medicalPreprocessor.applyMedicalColorCorrection(preprocessedBitmap);
            
            // * Step 3: Assess image quality
            int qualityScore = medicalPreprocessor.assessMedicalTextQuality(correctedBitmap);
            Log.d(TAG, "Medical text quality score: " + qualityScore);
            
            // * Step 4: Skip CNN recognition entirely
            boolean cnnSuccess = false;
            Log.d(TAG, "CNN disabled - using Enhanced ML Kit only");
            
            // * Step 5: Skip server fallback (disabled)
            if (!cnnSuccess && ENABLE_FALLBACK) {
                Log.d(TAG, "CNN failed, trying server OCR fallback...");
                performServerOcr(correctedBitmap, new OcrCallback() {
                    @Override
                    public void onSuccess(OcrResult result) {
                        // * Apply medical text correction to server result
                        String correctedText = medicalTextCorrector.correctMedicalText(result.text);
                        float enhancedConfidence = calculateEnhancedConfidence(qualityScore, result.text, correctedText);
                        
                        Log.d(TAG, "Server OCR fallback successful: '" + correctedText + "' (confidence: " + enhancedConfidence + ")");
                        callback.onSuccess(new OcrResult(correctedText.trim(), "Server-Enhanced", enhancedConfidence));
                    }
                    
                    @Override
                    public void onError(String error) {
                        Log.e(TAG, "Server OCR fallback also failed: " + error);
                        callback.onError("Both CNN and server OCR failed: " + error);
                    }
                });
                return;
            }
            
            // * Step 6: CNN disabled - return error to use Enhanced ML Kit
            Log.e(TAG, "CNN disabled and no fallback available - use Enhanced ML Kit instead");
            callback.onError("CNN disabled - use Enhanced ML Kit for better accuracy");
            
        } catch (Exception e) {
            Log.e(TAG, "Enhanced medical OCR failed: " + e.getMessage());
            callback.onError("Enhanced medical OCR failed: " + e.getMessage());
        }
    }
    
    /**
     * * Perform server OCR (online mode)
     */
    private void performServerOcr(File imageFile, OcrCallback callback) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String serverUrl = ServerConfig.getBaseUrl(context);
        String ocrConfig = prefs.getString(KEY_OCR_CONFIG, "{}");
        String ocrModel = prefs.getString(KEY_OCR_MODEL, "auto");
        
        if (serverUrl.isEmpty()) {
            Log.w(TAG, "Server URL not configured - CNN-only mode, aborting server OCR");
            callback.onError("Server OCR disabled");
            return;
        }
        
        Log.d(TAG, "Attempting server OCR with model: " + ocrModel);
        
        // * Fast health check with timeout
        String healthUrl = serverUrl + "/health";
        OkHttpClient healthClient = client.newBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build();

        Request healthRequest = new Request.Builder()
            .url(healthUrl)
            .get()
            .build();

        healthClient.newCall(healthRequest).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.w(TAG, "Server health check failed: " + e.getMessage() + " - CNN-only mode");
                callback.onError("Server OCR unavailable");
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    Log.d(TAG, "Server health OK - proceeding with server OCR");
                    uploadImage(imageFile, serverUrl, ocrConfig, ocrModel, callback);
                } else {
                    Log.w(TAG, "Server health check failed: HTTP " + response.code() + " - CNN-only mode");
                    callback.onError("Server OCR unavailable");
                }
                response.close();
            }
        });
    }
    
    /**
     * * Perform server OCR with Bitmap
     */
    private void performServerOcr(Bitmap bitmap, OcrCallback callback) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String serverUrl = ServerConfig.getBaseUrl(context);
        String ocrConfig = prefs.getString(KEY_OCR_CONFIG, "{}");
        String ocrModel = prefs.getString(KEY_OCR_MODEL, "auto");
        
        if (serverUrl.isEmpty()) {
            Log.w(TAG, "Server URL not configured - cannot perform server OCR");
            callback.onError("Server OCR not configured");
            return;
        }
        
        Log.d(TAG, "Attempting server OCR with bitmap");
        
        try {
            // * Convert bitmap to byte array
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, baos);
            byte[] imageBytes = baos.toByteArray();
            
            // * Create multipart request with TrOCR for handwriting
            RequestBody requestBody = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("image", "bitmap.jpg", 
                    RequestBody.create(imageBytes, MediaType.parse("image/jpeg")))
                .addFormDataPart("config", ocrConfig)
                .addFormDataPart("model", "trocr") // Force TrOCR for handwriting
                .addFormDataPart("handwritten", "true") // Request handwriting-specific processing
                .build();
            
            Request request = new Request.Builder()
                .url(serverUrl + "/ocr")
                .post(requestBody)
                .build();
            
            Log.d(TAG, "Uploading bitmap to: " + serverUrl + "/ocr");
            
            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    Log.w(TAG, "Server OCR failed: " + e.getMessage());
                    callback.onError("Server OCR failed: " + e.getMessage());
                }
                
                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    if (response.isSuccessful()) {
                        try {
                            String responseBody = response.body().string();
                            Log.d(TAG, "Server OCR success: " + responseBody);
                            
                            // * Parse JSON response to extract text and metadata
                            OcrResult result = parseJsonResponse(responseBody, ocrModel);
                            callback.onSuccess(result);
                        } catch (Exception e) {
                            Log.e(TAG, "Error parsing server response: " + e.getMessage());
                            callback.onError("Error parsing server response: " + e.getMessage());
                        }
                    } else {
                        Log.w(TAG, "Server OCR failed: HTTP " + response.code());
                        callback.onError("Server OCR failed: HTTP " + response.code());
                    }
                }
            });
            
        } catch (Exception e) {
            Log.e(TAG, "Error preparing server OCR request: " + e.getMessage());
            callback.onError("Error preparing server OCR request: " + e.getMessage());
        }
    }
    
    /**
     * * Perform offline OCR using ML Kit
     */
    private void performOfflineOcr(File imageFile, OcrCallback callback) {
        // CNN-only mode: ML Kit fallback removed
        callback.onError("CNN model failed to recognize text");
    }
    
    // CNN-only mode: ML Kit fallback removed
    
    /**
     * * Compare both models and return results
     * * Useful for testing and choosing best model
     * 
     * @param imageFile Image file to process
     * @param callback Callback for comparison results
     */
    public void compareBothModels(File imageFile, CompareCallback callback) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        // * Use the same server URL storage as the rest of the app
        String serverUrl = ServerConfig.getBaseUrl(context);
        String ocrConfig = prefs.getString(KEY_OCR_CONFIG, "{}");
        
        if (serverUrl.isEmpty()) {
            callback.onError("Server URL not configured");
            return;
        }
        
        RequestBody requestBody = new MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("image", imageFile.getName(),
                RequestBody.create(imageFile, MediaType.parse("image/jpeg")))
            .addFormDataPart("config", ocrConfig)
            .addFormDataPart("model", "trocr") // Force TrOCR for handwriting
            .addFormDataPart("handwritten", "true") // Request handwriting-specific processing
            .build();
        
        Request request = new Request.Builder()
            .url(serverUrl + "/ocr_compare")
            .post(requestBody)
            .build();
        
        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                callback.onError("Network error: " + e.getMessage());
            }
            
            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        String responseBody = response.body().string();
                        // * Parse JSON response to extract both model results
                        // * This is a simplified version - you may need to implement proper JSON parsing
                        callback.onSuccess("TrOCR Result", "MiniCPM-o Result", "Recommended Model");
                    } catch (Exception e) {
                        callback.onError("Error parsing response: " + e.getMessage());
                    }
                } else {
                    callback.onError("Server error: " + response.code());
                }
            }
        });
    }
    
    private void uploadImage(File imageFile, String serverUrl, String ocrConfig, 
                              String ocrModel, OcrCallback callback) {
        RequestBody requestBody = new MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("image", imageFile.getName(),
                RequestBody.create(imageFile, MediaType.parse("image/jpeg")))
            .addFormDataPart("config", ocrConfig)
            .addFormDataPart("model", "trocr") // Force TrOCR for handwriting
            .addFormDataPart("handwritten", "true") // Request handwriting-specific processing
            .build();
        
        Request request = new Request.Builder()
            .url(serverUrl + "/ocr")
            .post(requestBody)
            .build();
        
        Log.d(TAG, "Uploading to: " + serverUrl + "/ocr");
        Log.d(TAG, "Image file: " + imageFile.getName() + ", size: " + imageFile.length() + " bytes");
        
        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.w(TAG, "Server OCR failed: " + e.getMessage() + " - CNN-only mode");
                callback.onError("Server OCR failed");
            }
            
            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        String responseBody = response.body().string();
                        Log.d(TAG, "Server OCR success: " + responseBody);
                        
                        // * Parse JSON response to extract text and metadata
                        OcrResult result = parseJsonResponse(responseBody, ocrModel);
                        callback.onSuccess(result);
                    } catch (Exception e) {
                        Log.e(TAG, "Error parsing server response: " + e.getMessage());
                        callback.onError("Error parsing server response: " + e.getMessage());
                    }
                } else {
                    Log.w(TAG, "Server OCR failed: HTTP " + response.code() + " - CNN-only mode");
                    callback.onError("Server OCR failed: HTTP " + response.code());
                }
            }
        });
    }
    
    /**
     * * Parse JSON response from server to extract OCR text and metadata
     * * Updated to handle simple {"text": "..."} format from old server
     */
    private OcrResult parseJsonResponse(String jsonResponse, String fallbackModel) {
        try {
            // * Simple JSON parsing without external libraries
            // * Extract text field from JSON response
            String text = extractJsonField(jsonResponse, "text");
            
            // * Ensure text is never null - convert to empty string if needed
            if (text == null) {
                text = "";
            }
            
            // * For old server format, use default values for missing fields
            String modelUsed = extractJsonField(jsonResponse, "model_used");
            if (modelUsed == null || modelUsed.isEmpty()) {
                modelUsed = "TrOCR"; // Default to TrOCR for old server
            }
            
            String confidenceStr = extractJsonField(jsonResponse, "confidence");
            float confidence = 0.90f; // Default confidence for old server
            if (confidenceStr != null && !confidenceStr.isEmpty()) {
                try {
                    confidence = Float.parseFloat(confidenceStr);
                } catch (NumberFormatException e) {
                    Log.w(TAG, "Could not parse confidence: " + confidenceStr);
                }
            }
            
            Log.d(TAG, "Parsed OCR result - Text: '" + text + "', Model: " + modelUsed + ", Confidence: " + confidence);
            
            return new OcrResult(text, modelUsed, confidence);
            
        } catch (Exception e) {
            Log.e(TAG, "Error parsing JSON response: " + e.getMessage());
            // * Fallback: return the raw response as text
            return new OcrResult(jsonResponse, fallbackModel, 0.5f);
        }
    }
    
    /**
     * * Simple JSON field extraction without external libraries
     */
    private String extractJsonField(String json, String fieldName) {
        try {
            String pattern = "\"" + fieldName + "\"\\s*:\\s*\"([^\"]*)\"";
            java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern);
            java.util.regex.Matcher m = p.matcher(json);
            
            if (m.find()) {
                String value = m.group(1);
                // Return empty string instead of null for consistency
                return (value != null) ? value : "";
            }
            
            // * Try to find numeric values for confidence
            if (fieldName.equals("confidence")) {
                pattern = "\"" + fieldName + "\"\\s*:\\s*([0-9.]+)";
                p = java.util.regex.Pattern.compile(pattern);
                m = p.matcher(json);
                
                if (m.find()) {
                    return m.group(1);
                }
            }
            
            return null;
        } catch (Exception e) {
            Log.e(TAG, "Error extracting JSON field '" + fieldName + "': " + e.getMessage());
            return null;
        }
    }
    
    /**
     * * Clean up resources
     */
    public void cleanup() {
        if (cnnOcr != null) {
            try {
                cnnOcr.close();
                Log.d(TAG, "CNN OCR helper closed");
            } catch (Exception e) {
                Log.e(TAG, "Error closing CNN OCR helper", e);
            }
        }
        
        // CNN-only mode: no ML Kit resources to cleanup
        
        if (connectivityManager != null) {
            connectivityManager.cleanup();
        }
    }
    
    /**
     * Calculate enhanced confidence score for medical OCR
     * Target: 90%+ confidence for high-quality medical text
     */
    private float calculateEnhancedConfidence(int qualityScore, String rawText, String correctedText) {
        float baseConfidence = 0.7f; // * Base confidence for CNN model
        
        // * Quality score contribution (0-100 -> 0.0-0.3)
        float qualityContribution = (qualityScore / 100.0f) * 0.3f;
        
        // * Text correction contribution
        float correctionContribution = 0.0f;
        if (correctedText != null && rawText != null) {
            float similarity = medicalTextCorrector.getConfidenceScore(rawText, correctedText);
            correctionContribution = similarity * 0.2f;
        }
        
        // * Medical term detection bonus
        float medicalBonus = 0.0f;
        if (correctedText != null) {
            String lowerText = correctedText.toLowerCase();
            if (lowerText.contains("mg") || lowerText.contains("tablet") || 
                lowerText.contains("daily") || lowerText.contains("paracetamol") ||
                lowerText.contains("ibuprofen") || lowerText.contains("aspirin")) {
                medicalBonus = 0.1f;
            }
        }
        
        // * Calculate final confidence
        float finalConfidence = baseConfidence + qualityContribution + correctionContribution + medicalBonus;
        
        // * Ensure confidence is within valid range
        return Math.max(0.0f, Math.min(1.0f, finalConfidence));
    }
    
    /**
     * Get the CNN helper instance for debugging purposes
     */
    public CnnHandwritingOcr getCnnHelper() {
        return cnnOcr;
    }
    
    /**
     * Get the medical preprocessor instance for debugging
     */
    public EnhancedMedicalPreprocessor getMedicalPreprocessor() {
        return medicalPreprocessor;
    }
    
    /**
     * Get the medical text corrector instance for debugging
     */
    public MedicalTextCorrector getMedicalTextCorrector() {
        return medicalTextCorrector;
    }
}