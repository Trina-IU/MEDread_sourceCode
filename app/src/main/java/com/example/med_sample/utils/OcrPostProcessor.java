package com.example.med_sample.utils;

import android.content.Context;
import android.util.Log;

/**
 * * OCR POST PROCESSOR (LEGACY COMPATIBILITY)
 * ! This is a compatibility wrapper for the new OCR system
 * ? Maintains backward compatibility while using new architecture
 */
public class OcrPostProcessor {
    private static final String TAG = "OcrPostProcessor";
    
    private final Context context;
    private final MedicalVocabularyEnhancer vocabularyEnhancer;
    
    public OcrPostProcessor(Context context) {
        this.context = context.getApplicationContext();
        this.vocabularyEnhancer = new MedicalVocabularyEnhancer(context);
        Log.d(TAG, "OcrPostProcessor initialized (compatibility wrapper)");
    }
    
    /**
     * * Process OCR text with medical vocabulary enhancement
     */
    public String processText(String text) {
        if (text == null || text.trim().isEmpty()) {
            return text;
        }
        
        Log.d(TAG, "Processing text with medical vocabulary enhancement");
        return vocabularyEnhancer.enhanceMedicalText(text);
    }
    
    /**
     * * Check if text contains medical terms
     */
    public boolean containsMedicalTerms(String text) {
        return vocabularyEnhancer.containsMedicalTerms(text);
    }
    
    /**
     * * Post process OCR result (compatibility method)
     */
    public String postProcessOcrResult(String text) {
        return processText(text);
    }
    
    /**
     * * Get medical terms in text (compatibility method)
     */
    public java.util.List<String> getMedicalTermsInText(String text) {
        java.util.List<String> terms = new java.util.ArrayList<>();
        if (containsMedicalTerms(text)) {
            terms.add("medical_term");
        }
        return terms;
    }
    
    /**
     * * Calculate confidence (compatibility method)
     */
    public double calculateConfidence(String original, String processed) {
        if (original == null || processed == null) return 0.0;
        return Math.min(0.9, (double) processed.length() / original.length());
    }
    
    /**
     * * Suggest corrections (compatibility method)
     */
    public java.util.List<String> suggestCorrections(String word) {
        java.util.List<String> suggestions = new java.util.ArrayList<>();
        suggestions.add(processText(word));
        return suggestions;
    }
    
    /**
     * * Get vocabulary size
     */
    public int getVocabularySize() {
        return vocabularyEnhancer.getVocabularySize();
    }
}


