package com.example.med_sample.utils;

import android.content.Context;
import android.util.Log;

/**
 * * MEDICAL VOCABULARY ENHANCER
 * ! Enhances OCR results with medical terminology
 * ? Provides medical text correction and enhancement
 */
public class MedicalVocabularyEnhancer {
    private static final String TAG = "MedicalVocabularyEnhancer";
    
    private final Context context;
    
    public MedicalVocabularyEnhancer(Context context) {
        this.context = context.getApplicationContext();
    }
    
    /**
     * * Enhance medical text with vocabulary corrections
     */
    public String enhanceMedicalText(String text) {
        if (text == null || text.trim().isEmpty()) {
            return text;
        }
        
        try {
            Log.d(TAG, "Enhancing medical text: " + text);
            
            // Apply medical text corrections
            String enhanced = applyMedicalCorrections(text);
            
            Log.d(TAG, "Enhanced medical text: " + enhanced);
            return enhanced;
            
        } catch (Exception e) {
            Log.e(TAG, "Error enhancing medical text", e);
            return text;
        }
    }
    
    /**
     * * Apply medical text corrections
     */
    private String applyMedicalCorrections(String text) {
        // Common OCR error corrections for medical text
        String corrected = text
            .replaceAll("(?i)\\b0\\b", "O")  // Zero to O in medical context
            .replaceAll("(?i)\\b1\\b", "I")  // One to I in medical context
            .replaceAll("(?i)\\b5\\b", "S")  // Five to S in medical context
            .replaceAll("(?i)\\b8\\b", "B")  // Eight to B in medical context
            .replaceAll("(?i)\\bmq\\b", "mg") // Common OCR error
            .replaceAll("(?i)\\bml\\b", "ml") // Ensure proper case
            .replaceAll("(?i)\\btablet\\b", "tablet") // Ensure proper case
            .replaceAll("(?i)\\bcapsule\\b", "capsule") // Ensure proper case
            .replaceAll("(?i)\\bdaily\\b", "daily") // Ensure proper case
            .replaceAll("(?i)\\btwice\\b", "twice") // Ensure proper case
            .replaceAll("(?i)\\bthrice\\b", "thrice"); // Ensure proper case
        
        return corrected;
    }
    
    /**
     * * Check if text contains medical terms
     */
    public boolean containsMedicalTerms(String text) {
        if (text == null || text.trim().isEmpty()) {
            return false;
        }
        
        String lowerText = text.toLowerCase();
        String[] medicalTerms = {
            "mg", "ml", "mcg", "tablet", "capsule", "daily", "twice", "thrice",
            "paracetamol", "amoxicillin", "ibuprofen", "cetirizine", "losartan",
            "fever", "pain", "inflammation", "infection", "hypertension"
        };
        
        for (String term : medicalTerms) {
            if (lowerText.contains(term.toLowerCase())) {
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * * Get vocabulary size
     */
    public int getVocabularySize() {
        return 19; // Number of medical terms in our vocabulary
    }
    
    /**
     * * Get corrections size
     */
    public int getCorrectionsSize() {
        return 11; // Number of correction rules
    }
}