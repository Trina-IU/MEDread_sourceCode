package com.example.med_sample.utils;

import android.content.Context;
import android.util.Log;

/**
 * * TEXT CORRECTION UTILS (LEGACY COMPATIBILITY)
 * ! This is a compatibility wrapper for the new OCR system
 * ? Maintains backward compatibility while using new architecture
 */
public class TextCorrectionUtils {
    private static final String TAG = "TextCorrectionUtils";

    private final Context context;
    private final MedicalVocabularyEnhancer vocabularyEnhancer;
    
    public TextCorrectionUtils(Context context) {
        this.context = context.getApplicationContext();
        this.vocabularyEnhancer = new MedicalVocabularyEnhancer(context);
        Log.d(TAG, "TextCorrectionUtils initialized (compatibility wrapper)");
    }
    
    /**
     * * Correct text using medical vocabulary enhancement
     */
    public String correctText(String text) {
        if (text == null || text.trim().isEmpty()) {
            return text;
        }
        
        Log.d(TAG, "Correcting text with medical vocabulary enhancement");
        return vocabularyEnhancer.enhanceMedicalText(text);
    }
    
    /**
     * * Check if text contains medical terms
     */
    public boolean containsMedicalTerms(String text) {
        return vocabularyEnhancer.containsMedicalTerms(text);
    }
    
    /**
     * * Correct schedule text (compatibility method)
     */
    public static String correctScheduleText(String text) {
        return text; // Mock implementation
    }
    
    /**
     * * Get corrections size
     */
    public int getCorrectionsSize() {
        return vocabularyEnhancer.getCorrectionsSize();
    }
}


