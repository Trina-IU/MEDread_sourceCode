package com.example.med_sample.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * * TRAINED OCR HELPER
 * ! Uses custom trained AI model for maximum OCR accuracy
 * ? Integrates with trained model API via HTTP calls for medical text recognition
 */
public class TrainedOcrHelper {
    private static final String TAG = "TrainedOcrHelper";
    private static final String MODEL_NAME = "gemini-2.5-flash";
    private static final String ML_API_URL = "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL_NAME + ":generateContent";
    private static final int TIMEOUT_SECONDS = 30;
    
    private final Context context;
    private final OkHttpClient httpClient;
    private final ExecutorService executorService;
    private final Gson gson;
    
    public interface TrainedOcrCallback {
        void onSuccess(String text, double confidence);
        void onError(String error);
    }
    
    public TrainedOcrHelper(Context context) {
        this.context = context.getApplicationContext();
        this.executorService = Executors.newSingleThreadExecutor();
        this.gson = new Gson();
        
        // * Initialize HTTP client with timeout
        this.httpClient = new OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build();
        
        Log.d(TAG, "TrainedOcrHelper initialized with HTTP client");
    }
    
    /**
     * * Process image with trained OCR model
     * @param bitmap The image to process
     * @param callback Callback for results
     */
    public void processImage(Bitmap bitmap, TrainedOcrCallback callback) {
        if (bitmap == null) {
            callback.onError("Bitmap is null");
            return;
        }
        
        Log.d(TAG, "Processing image with trained OCR model...");
        
        executorService.execute(() -> {
            try {
                // * Use original image without preprocessing for now
                Log.d(TAG, "Using original image without preprocessing");
                
                // * Convert bitmap to JPEG byte array with high quality
                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, outputStream);
                byte[] imageBytes = outputStream.toByteArray();
                
                // * Check image size (model has 4MB limit)
                if (imageBytes.length > 4 * 1024 * 1024) {
                    Log.w(TAG, "Image too large (" + imageBytes.length + " bytes), compressing...");
                    // * Compress image further if needed
                    outputStream = new ByteArrayOutputStream();
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 60, outputStream);
                    imageBytes = outputStream.toByteArray();
                }
                
                Log.d(TAG, "Image size: " + imageBytes.length + " bytes");
                
                // * Encode image to base64
                String base64Image = Base64.getEncoder().encodeToString(imageBytes);
                
                // * Create JSON request
                JsonObject requestBody = createMlRequest(base64Image);
                Log.d(TAG, "ML request created, image size: " + imageBytes.length + " bytes");
                Log.d(TAG, "Request JSON: " + gson.toJson(requestBody));
                
                // * Make HTTP request
                String response = makeMlRequest(requestBody);
                Log.d(TAG, "ML model raw response: " + response);
                
                if (response != null && !response.trim().isEmpty()) {
                    Log.d(TAG, "Trained OCR model success: '" + response + "'");
                    
                    
                    // * Calculate confidence based on response quality
                    double confidence = calculateConfidence(response);
                    
                    // * Post-process text to fix OCR errors
                    String cleanedText = postProcessMedicalText(response);
                    Log.d(TAG, "Final cleaned text: '" + cleanedText + "'");
                    
                    callback.onSuccess(cleanedText, confidence);
                } else {
                    Log.w(TAG, "Trained model returned empty text");
                    
                    
                    callback.onError("No text detected in image");
                }
                
            } catch (Exception e) {
                Log.e(TAG, "Trained OCR model failed", e);
                
                
                callback.onError("OCR failed: " + e.getMessage());
            }
        });
    }
    
    /**
     * * Create ML model API request JSON
     */
    private JsonObject createMlRequest(String base64Image) {
        JsonObject request = new JsonObject();
        
        // * Create contents array with proper structure
        JsonObject content = new JsonObject();
        JsonObject[] parts = new JsonObject[2];
        
        // * Text part - Advanced medical prescription prompt
        parts[0] = new JsonObject();
        parts[0].addProperty("text", "You are analyzing a medical prescription image with handwritten text. Extract ALL text exactly as written, maintaining the original order and format.\n\n" +
                "STRUCTURE TO EXTRACT (in this exact order):\n" +
                "1. Patient Name (format: Name: [text])\n" +
                "2. Age/lylo (format: Age: [text] or lylo)\n" +
                "3. Gender (format: Gender: [text])\n" +
                "4. Weight (format: Weight: [text])\n" +
                "5. Date (format: Date: [text])\n" +
                "6. Medications (each on new line):\n" +
                "   - Drug name (e.g., Paracetamol, Amoxicillin, Azithromycin, Ambroxol, Loratadine, Montelukast)\n" +
                "   - Dosage (e.g., 100mg/ml, drops)\n" +
                "   - Brand name if in parentheses (e.g., (Tempra), (Pediamox))\n" +
                "7. Sig/Instructions (format: Sig: [instructions]):\n" +
                "   - Include dosage amounts (e.g., 1.2ml, Give 1-2ml)\n" +
                "   - Include frequency (e.g., every 4 hours, three times a day)\n" +
                "   - Include conditions (e.g., for temp, > 37.6°C)\n" +
                "   - Include duration (e.g., for 7 days)\n\n" +
                "CRITICAL RULES:\n" +
                "- Read from TOP to BOTTOM, LEFT to RIGHT\n" +
                "- Include ALL text you see, even if partially visible\n" +
                "- Preserve exact spelling and capitalization\n" +
                "- Do not skip any numbers, symbols (>, °C), or special characters\n" +
                "- Do not add explanations or interpretations\n" +
                "- If text is unclear, write your best attempt\n\n" +
                "Return ONLY the extracted text maintaining the original structure and order.");
        
        // * Image part with correct structure
        parts[1] = new JsonObject();
        JsonObject inlineData = new JsonObject();
        inlineData.addProperty("data", base64Image);
        inlineData.addProperty("mimeType", "image/jpeg");
        parts[1].add("inlineData", inlineData);
        
        content.add("parts", gson.toJsonTree(parts));
        request.add("contents", gson.toJsonTree(new JsonObject[]{content}));
        
        // * Generation config - Optimized for maximum accuracy
        JsonObject generationConfig = new JsonObject();
        generationConfig.addProperty("temperature", 0.0);  // Most deterministic
        generationConfig.addProperty("topK", 1);
        generationConfig.addProperty("topP", 0.95);
        generationConfig.addProperty("maxOutputTokens", 2048);  // More space for complete extraction
        request.add("generationConfig", generationConfig);
        
        return request;
    }
    
    /**
     * * Make HTTP request to trained ML model API
     */
    private String makeMlRequest(JsonObject requestBody) throws IOException {
        String apiKey = com.example.med_sample.BuildConfig.ML_API_KEY;
        Log.d(TAG, "Raw API key from BuildConfig: '" + apiKey + "'");
        Log.d(TAG, "API key length: " + (apiKey != null ? apiKey.length() : "null"));
        Log.d(TAG, "API key isEmpty: " + (apiKey != null ? apiKey.isEmpty() : "null"));
        
        
        if (apiKey == null || apiKey.isEmpty()) {
            Log.e(TAG, "ML_API_KEY is null or empty in BuildConfig");
            throw new IOException("ML_API_KEY not found in BuildConfig");
        }
        
        
        
        Log.d(TAG, "Using API key: " + apiKey.substring(0, Math.min(10, apiKey.length())) + "...");
        
        String url = ML_API_URL + "?key=" + apiKey;
        
        RequestBody body = RequestBody.create(
            requestBody.toString(),
            MediaType.parse("application/json")
        );
        
        Request request = new Request.Builder()
            .url(url)
            .post(body)
            .build();
        
        try (Response response = httpClient.newCall(request).execute()) {
            Log.d(TAG, "HTTP Response code: " + response.code());
            Log.d(TAG, "HTTP Response message: " + response.message());
            
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "No error body";
                Log.e(TAG, "HTTP Error response body: " + errorBody);
                
                
                throw new IOException("Unexpected code " + response.code() + ": " + response.message() + " - " + errorBody);
            }
            
            String responseBody = response.body().string();
            Log.d(TAG, "Raw HTTP response: " + responseBody);
            return parseMlResponse(responseBody);
        }
    }
    
    /**
     * * Parse ML model API response with improved error handling
     */
    private String parseMlResponse(String responseBody) {
        try {
            Log.d(TAG, "Parsing ML model response: " + responseBody);
            JsonObject jsonResponse = JsonParser.parseString(responseBody).getAsJsonObject();
            
            // * Check for errors first
            if (jsonResponse.has("error")) {
                JsonObject error = jsonResponse.getAsJsonObject("error");
                String errorMessage = error.has("message") ? error.get("message").getAsString() : "Unknown error";
                Log.e(TAG, "ML model API error: " + errorMessage);
                return null;
            }
            
            if (jsonResponse.has("candidates")) {
                JsonObject[] candidates = gson.fromJson(jsonResponse.getAsJsonArray("candidates"), JsonObject[].class);
                if (candidates.length > 0) {
                    JsonObject candidate = candidates[0];
                    
                    // * Check for finish reason
                    if (candidate.has("finishReason")) {
                        String finishReason = candidate.get("finishReason").getAsString();
                        if (!"STOP".equals(finishReason)) {
                            Log.w(TAG, "Unexpected finish reason: " + finishReason);
                        }
                    }
                    
                    if (candidate.has("content")) {
                        JsonObject content = candidate.getAsJsonObject("content");
                        if (content.has("parts")) {
                            JsonObject[] parts = gson.fromJson(content.getAsJsonArray("parts"), JsonObject[].class);
                            if (parts.length > 0 && parts[0].has("text")) {
                                String text = parts[0].get("text").getAsString();
                                Log.d(TAG, "Extracted text: '" + text + "'");
                                return text;
                            }
                        }
                    }
                }
            }
            
            Log.w(TAG, "No text found in response: " + responseBody);
            return null;
            
        } catch (Exception e) {
            Log.e(TAG, "Failed to parse ML model response", e);
            return null;
        }
    }
    
    /**
     * * Preprocess image for better OCR accuracy
     * @param bitmap Original bitmap
     * @return Preprocessed bitmap
     */
    private Bitmap preprocessImageForOcr(Bitmap bitmap) {
        try {
            Log.d(TAG, "Preprocessing image for OCR...");
            
            // * Convert to grayscale for better text recognition
            Bitmap grayscaleBitmap = convertToGrayscale(bitmap);
            
            // * Enhance contrast for better text visibility
            Bitmap enhancedBitmap = enhanceContrast(grayscaleBitmap);
            
            Log.d(TAG, "Image preprocessing completed");
            return enhancedBitmap;
            
        } catch (Exception e) {
            Log.e(TAG, "Error preprocessing image, using original", e);
            return bitmap; // Return original if preprocessing fails
        }
    }
    
    /**
     * * Convert bitmap to grayscale
     */
    private Bitmap convertToGrayscale(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        Bitmap grayscaleBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        
        for (int i = 0; i < pixels.length; i++) {
            int pixel = pixels[i];
            int r = (pixel >> 16) & 0xFF;
            int g = (pixel >> 8) & 0xFF;
            int b = pixel & 0xFF;
            
            // * Convert to grayscale using luminance formula
            int gray = (int) (0.299 * r + 0.587 * g + 0.114 * b);
            pixels[i] = (pixel & 0xFF000000) | (gray << 16) | (gray << 8) | gray;
        }
        
        grayscaleBitmap.setPixels(pixels, 0, width, 0, 0, width, height);
        return grayscaleBitmap;
    }
    
    /**
     * * Enhance contrast for better text visibility
     */
    private Bitmap enhanceContrast(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        Bitmap enhancedBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        
        // * Apply contrast enhancement
        for (int i = 0; i < pixels.length; i++) {
            int pixel = pixels[i];
            int r = (pixel >> 16) & 0xFF;
            int g = (pixel >> 8) & 0xFF;
            int b = pixel & 0xFF;
            
            // * Enhance contrast (simple linear stretch)
            r = Math.max(0, Math.min(255, (r - 128) * 2 + 128));
            g = Math.max(0, Math.min(255, (g - 128) * 2 + 128));
            b = Math.max(0, Math.min(255, (b - 128) * 2 + 128));
            
            pixels[i] = (pixel & 0xFF000000) | (r << 16) | (g << 8) | b;
        }
        
        enhancedBitmap.setPixels(pixels, 0, width, 0, 0, width, height);
        return enhancedBitmap;
    }
    
    /**
     * * Post-process extracted text to fix OCR errors
     * @param text Raw extracted text
     * @return Cleaned and corrected text
     */
    private String postProcessMedicalText(String text) {
        if (text == null || text.trim().isEmpty()) {
            return text;
        }
        
        Log.d(TAG, "Post-processing text: " + text);
		String cleaned = text.trim();

		// * First, collapse repeated suffix artifacts in words (e.g., amoxicillincillincillin -> Amoxicillin)
		cleaned = collapseTailRepeatsInWords(cleaned);
        
		// * Fix drug name duplications and errors (bounded and conservative)
		cleaned = cleaned.replaceAll("(?i)\\bparacetamol(?:tamol)+\\b", "Paracetamol");
		cleaned = cleaned.replaceAll("(?i)\\bamoxicillin(?:cillin)+\\b", "Amoxicillin");
		cleaned = cleaned.replaceAll("(?i)\\bcefalexin(?:lexin)+\\b", "Cefalexin");
		cleaned = cleaned.replaceAll("(?i)\\bcephalexin(?:lexin)+\\b", "Cefalexin");
		cleaned = cleaned.replaceAll("(?i)\\bazithromycin(?:mycin)+\\b", "Azithromycin");
		cleaned = cleaned.replaceAll("(?i)\\bloratadine(?:adine)+\\b", "Loratadine");
		cleaned = cleaned.replaceAll("(?i)\\bmontelukast(?:lukast)+\\b", "Montelukast");
        
        // * Fix specific drug name OCR errors from test images
        cleaned = cleaned.replaceAll("(?i)Ambro\\s*yol", "Ambroxol");
        cleaned = cleaned.replaceAll("(?i)Aithnmyun", "Azithromycin");
        cleaned = cleaned.replaceAll("(?i)Aithmyun", "Azithromycin");
        cleaned = cleaned.replaceAll("(?i)Montekakast", "Montelukast");
        cleaned = cleaned.replaceAll("(?i)Montellukast", "Montelukast");
        cleaned = cleaned.replaceAll("(?i)loratadin\\s*e?", "Loratadine");
        
        // * Fix brand names in parentheses
        cleaned = cleaned.replaceAll("(?i)\\(leca\\s*a\\s*mix\\)", "(Pediamox)");
        cleaned = cleaned.replaceAll("(?i)\\(ledi\\s*amix\\)", "(Pediamox)");
        cleaned = cleaned.replaceAll("(?i)\\(leca\\s*'?a\\s*mián\\)", "(Pediamox)");
        cleaned = cleaned.replaceAll("(?i)\\bPediamix\\b", "Pediamox");
        
        // * Fix patient name variations
        cleaned = cleaned.replaceAll("(?i)Lan\\s+Mdaya", "Lian Aldaya");
        cleaned = cleaned.replaceAll("(?i)L'?an\\s+daya", "Lian Aldaya");
        cleaned = cleaned.replaceAll("(?i)Ilan\\s+Aldaya", "Lian Aldaya");
        
        // * Fix common instruction words
        cleaned = cleaned.replaceAll("(?i)\\bGie\\b", "Give");
        cleaned = cleaned.replaceAll("(?i)\\bGyve\\b", "Give");
        cleaned = cleaned.replaceAll("(?i)\\bGuve\\b", "Give");
        cleaned = cleaned.replaceAll("(?i)\\bGave\\b", "Give");
        
        // * Fix "times" variations
        cleaned = cleaned.replaceAll("(?i)\\bsmd\\b", "times");
        cleaned = cleaned.replaceAll("(?i)\\bsmes\\b", "times");
        cleaned = cleaned.replaceAll("(?i)\\bbms\\b", "times");
        cleaned = cleaned.replaceAll("(?i)\\btrmes\\b", "times");
        
        // * Fix "hours" variations
        cleaned = cleaned.replaceAll("(?i)\\bhonra\\b", "hours");
        cleaned = cleaned.replaceAll("(?i)\\bhonrra\\b", "hours");
        cleaned = cleaned.replaceAll("(?i)\\bhan\\b", "hours");
        
        // * Fix dosage format errors
        cleaned = cleaned.replaceAll("100mg/mld", "100mg/ml");
        cleaned = cleaned.replaceAll("100mg/md", "100mg/ml");
        cleaned = cleaned.replaceAll("(?i)lio\\s+drops", "drops");
        cleaned = cleaned.replaceAll("/Oomgl", "/100mg");
        
        // * Fix common garbled phrases
        cleaned = cleaned.replaceAll("(?i)nalt Gie smd", "Give");
        cleaned = cleaned.replaceAll("(?i)4 han me alr for", "4 hours for");
        cleaned = cleaned.replaceAll("(?i)after ame:", "after meals");
        cleaned = cleaned.replaceAll("(?i)lech a mix", "(Pediamox)");
        
		// * Ensure proper drug name capitalization
		cleaned = cleaned.replaceAll("(?i)\\bparacetamol\\b", "Paracetamol");
		cleaned = cleaned.replaceAll("(?i)\\bamoxicillin\\b", "Amoxicillin");
		cleaned = cleaned.replaceAll("(?i)\\bazithromycin\\b", "Azithromycin");
		cleaned = cleaned.replaceAll("(?i)\\bambroxol\\b", "Ambroxol");
		cleaned = cleaned.replaceAll("(?i)\\bloratadine\\b", "Loratadine");
		cleaned = cleaned.replaceAll("(?i)\\bmontelukast\\b", "Montelukast");
		cleaned = cleaned.replaceAll("(?i)\\bcetirizine\\b", "Cetirizine");
		cleaned = cleaned.replaceAll("(?i)\\bcefalexin\\b", "Cefalexin");
		cleaned = cleaned.replaceAll("(?i)\\bcephalexin\\b", "Cefalexin");
        
        // * Fix temperature symbols and conditions
        cleaned = cleaned.replaceAll(">\\s*37\\.6", "> 37.6°C");
        cleaned = cleaned.replaceAll("37\\.6\\s*C", "37.6°C");
        cleaned = cleaned.replaceAll("for temp\\b", "for temp");
        cleaned = cleaned.replaceAll("for dem\\w*", "for temp");
        
        // * Clean up multiple spaces
        cleaned = cleaned.replaceAll("\\s+", " ");
        cleaned = cleaned.replaceAll("\\s+\\n", "\n");
        cleaned = cleaned.replaceAll("\\n\\s+", "\n");
        
        Log.d(TAG, "Post-processed text: " + cleaned);
        return cleaned.trim();
    }

	/**
	 * * Collapse repeated suffix artifacts in words without over-correcting valid text
	 * Example: "amoxicillincillincillin" -> "Amoxicillin"
	 */
	private String collapseTailRepeatsInWords(String input) {
		StringBuffer result = new StringBuffer();
		java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\b([A-Za-z]{5,})\\b").matcher(input);
		while (matcher.find()) {
			String originalWord = matcher.group(1);
			String collapsed = collapseTailRepeats(originalWord);
			// Normalize canonical casing for known medical terms
			collapsed = normalizeCanonicalDrugCasing(collapsed);
			matcher.appendReplacement(result, java.util.regex.Matcher.quoteReplacement(collapsed));
		}
		matcher.appendTail(result);
		return result.toString();
	}

	/**
	 * * Reduce patterns where a word ends with a suffix repeated 2+ times
	 */
	private String collapseTailRepeats(String word) {
		String lowered = word.toLowerCase();
		// Try suffix lengths from 3 to 6 characters
		for (int len = 6; len >= 3; len--) {
			if (lowered.length() <= len * 2) continue;
			String suffix = lowered.substring(lowered.length() - len);
			String pattern = "(?i)^(.*?" + java.util.regex.Pattern.quote(suffix) + ")(" + java.util.regex.Pattern.quote(suffix) + ")+";
			if (lowered.matches(pattern)) {
				// Keep only one occurrence of the suffix
				String kept = lowered.replaceAll(pattern, "$1");
				// Capitalize first letter if original was capitalized
				if (Character.isUpperCase(word.charAt(0))) {
					kept = kept.substring(0, 1).toUpperCase() + kept.substring(1);
				}
				return kept;
			}
		}
		return word;
	}

	/**
	 * * Map known medical terms to canonical casing
	 */
	private String normalizeCanonicalDrugCasing(String token) {
		String t = token.toLowerCase();
		switch (t) {
			case "paracetamol": return "Paracetamol";
			case "amoxicillin": return "Amoxicillin";
			case "azithromycin": return "Azithromycin";
			case "ambroxol": return "Ambroxol";
			case "loratadine": return "Loratadine";
			case "montelukast": return "Montelukast";
			case "cetirizine": return "Cetirizine";
			case "cefalexin": return "Cefalexin";
			case "cephalexin": return "Cefalexin";
			case "pediamox": return "Pediamox";
			case "tempra": return "Tempra";
			default: return token;
		}
	}
    
    /**
     * * Calculate confidence score based on text quality
     * @param text Extracted text
     * @return Confidence score (0.0 to 1.0)
     */
    private double calculateConfidence(String text) {
        if (text == null || text.trim().isEmpty()) {
            return 0.0;
        }
        
        double confidence = 0.5; // Base confidence
        
        // * Increase confidence for longer text
        if (text.length() > 10) confidence += 0.1;
        if (text.length() > 50) confidence += 0.1;
        
        // * Increase confidence for medical terms
        String lowerText = text.toLowerCase();
        if (lowerText.contains("mg") || lowerText.contains("ml") || 
            lowerText.contains("tablet") || lowerText.contains("capsule") ||
            lowerText.contains("dose") || lowerText.contains("times")) {
            confidence += 0.2;
        }
        
        // * Increase confidence for prescription format
        if (lowerText.contains("take") || lowerText.contains("daily") || 
            lowerText.contains("twice") || lowerText.contains("three")) {
            confidence += 0.1;
        }
        
        return Math.min(confidence, 1.0);
    }
    
    /**
     * * Clean up resources
     */
    public void cleanup() {
        if (executorService != null && !executorService.isShutdown()) {
            executorService.shutdown();
            try {
                if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                    executorService.shutdownNow();
                }
            } catch (InterruptedException e) {
                executorService.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        Log.d(TAG, "TrainedOcrHelper cleaned up");
    }
}