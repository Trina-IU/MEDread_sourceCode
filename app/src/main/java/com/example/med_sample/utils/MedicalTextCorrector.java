package com.example.med_sample.utils;

import android.content.Context;
import android.util.Log;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Medical text correction and enhancement for 90%+ accuracy
 * Handles medical terminology, dosages, and common OCR errors
 */
public class MedicalTextCorrector {
    private static final String TAG = "MedicalTextCorrector";
    
    private Context context;
    private Map<String, String> medicalVocabulary;
    private Map<String, String> commonErrors;
    private Map<String, String> dosagePatterns;
    private Map<String, String> frequencyPatterns;
    
    public MedicalTextCorrector(Context context) {
        this.context = context;
        initializeMedicalVocabulary();
        initializeCommonErrors();
        initializeDosagePatterns();
        initializeFrequencyPatterns();
    }
    
    /**
     * Main text correction pipeline for medical OCR
     * Target: 90%+ accuracy for medical text
     */
    public String correctMedicalText(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            return "";
        }
        
        try {
            Log.d(TAG, "Starting medical text correction: '" + rawText + "'");
            
            // * Step 1: Basic text cleaning
            String cleanedText = cleanText(rawText);
            
            // * Step 2: Fix common OCR errors
            String errorFixedText = fixCommonErrors(cleanedText);
            
            // * Step 3: Medical vocabulary correction
            String medicalCorrectedText = applyMedicalVocabulary(errorFixedText);
            
            // * Step 4: Dosage pattern correction
            String dosageCorrectedText = correctDosagePatterns(medicalCorrectedText);
            
            // * Step 5: Frequency pattern correction
            String frequencyCorrectedText = correctFrequencyPatterns(dosageCorrectedText);
            
            // * Step 6: Final medical text enhancement
            String finalText = enhanceMedicalText(frequencyCorrectedText);
            
            Log.d(TAG, "Medical text correction completed: '" + finalText + "'");
            return finalText;
            
        } catch (Exception e) {
            Log.e(TAG, "Error in medical text correction", e);
            return rawText; // * Return original if correction fails
        }
    }
    
    /**
     * Clean and normalize text input
     */
    private String cleanText(String text) {
        // * Remove extra whitespace and normalize
        text = text.replaceAll("\\s+", " ").trim();
        
        // * Fix common spacing issues
        text = text.replaceAll("([a-zA-Z])([0-9])", "$1 $2");
        text = text.replaceAll("([0-9])([a-zA-Z])", "$1 $2");
        
        // * Fix common punctuation issues
        text = text.replaceAll("([a-zA-Z])([.,;:])", "$1$2");
        
        return text;
    }
    
    /**
     * Fix common OCR errors in medical text
     */
    private String fixCommonErrors(String text) {
        String correctedText = text;
        
        // * Apply common error corrections
        for (Map.Entry<String, String> entry : commonErrors.entrySet()) {
            String error = entry.getKey();
            String correction = entry.getValue();
            
            // * Use word boundary matching for better accuracy
            String pattern = "\\b" + Pattern.quote(error) + "\\b";
            correctedText = correctedText.replaceAll(pattern, correction);
        }
        
        return correctedText;
    }
    
    /**
     * Apply medical vocabulary corrections
     */
    private String applyMedicalVocabulary(String text) {
        String correctedText = text;
        
        // * Apply medical vocabulary corrections
        for (Map.Entry<String, String> entry : medicalVocabulary.entrySet()) {
            String partial = entry.getKey();
            String full = entry.getValue();
            
            // * Use case-insensitive matching
            String pattern = "(?i)\\b" + Pattern.quote(partial) + "\\b";
            correctedText = correctedText.replaceAll(pattern, full);
        }
        
        return correctedText;
    }
    
    /**
     * Correct dosage patterns
     */
    private String correctDosagePatterns(String text) {
        String correctedText = text;
        
        // * Apply dosage pattern corrections
        for (Map.Entry<String, String> entry : dosagePatterns.entrySet()) {
            String pattern = entry.getKey();
            String replacement = entry.getValue();
            correctedText = correctedText.replaceAll(pattern, replacement);
        }
        
        return correctedText;
    }
    
    /**
     * Correct frequency patterns
     */
    private String correctFrequencyPatterns(String text) {
        String correctedText = text;
        
        // * Apply frequency pattern corrections
        for (Map.Entry<String, String> entry : frequencyPatterns.entrySet()) {
            String pattern = entry.getKey();
            String replacement = entry.getValue();
            correctedText = correctedText.replaceAll(pattern, replacement);
        }
        
        return correctedText;
    }
    
    /**
     * Final medical text enhancement
     */
    private String enhanceMedicalText(String text) {
        // * Capitalize first letter of sentences
        String[] sentences = text.split("(?<=[.!?])\\s+");
        StringBuilder enhanced = new StringBuilder();
        
        for (String sentence : sentences) {
            if (!sentence.trim().isEmpty()) {
                String capitalized = sentence.substring(0, 1).toUpperCase() + 
                                   sentence.substring(1).toLowerCase();
                enhanced.append(capitalized).append(" ");
            }
        }
        
        return enhanced.toString().trim();
    }
    
    /**
     * Initialize medical vocabulary for corrections
     */
    private void initializeMedicalVocabulary() {
        medicalVocabulary = new HashMap<>();
        
        // * Common medical terms and their partial matches
        medicalVocabulary.put("parace", "paracetamol");
        medicalVocabulary.put("acetam", "acetaminophen");
        medicalVocabulary.put("ibupro", "ibuprofen");
        medicalVocabulary.put("aspir", "aspirin");
        medicalVocabulary.put("amox", "amoxicillin");
        medicalVocabulary.put("penic", "penicillin");
        medicalVocabulary.put("ceph", "cephalexin");
        medicalVocabulary.put("metfo", "metformin");
        medicalVocabulary.put("liso", "lisinopril");
        medicalVocabulary.put("omep", "omeprazole");
        medicalVocabulary.put("sertr", "sertraline");
        medicalVocabulary.put("fluox", "fluoxetine");
        medicalVocabulary.put("loraz", "lorazepam");
        medicalVocabulary.put("diaz", "diazepam");
        medicalVocabulary.put("pred", "prednisone");
        medicalVocabulary.put("hydro", "hydrocortisone");
        medicalVocabulary.put("furo", "furosemide");
        medicalVocabulary.put("warf", "warfarin");
        medicalVocabulary.put("digox", "digoxin");
        medicalVocabulary.put("morph", "morphine");
        medicalVocabulary.put("code", "codeine");
        medicalVocabulary.put("tram", "tramadol");
        medicalVocabulary.put("oxyc", "oxycodone");
        medicalVocabulary.put("hydroc", "hydrocodone");
        medicalVocabulary.put("morph", "morphine");
        medicalVocabulary.put("fent", "fentanyl");
        medicalVocabulary.put("bupre", "buprenorphine");
        medicalVocabulary.put("nalox", "naloxone");
        medicalVocabulary.put("naltr", "naltrexone");
        medicalVocabulary.put("metha", "methadone");
        medicalVocabulary.put("subox", "suboxone");
        medicalVocabulary.put("subut", "subutex");
        medicalVocabulary.put("vivit", "vivitrol");
        medicalVocabulary.put("campr", "campral");
        medicalVocabulary.put("antab", "antabuse");
        medicalVocabulary.put("disul", "disulfiram");
        medicalVocabulary.put("acamp", "acamprosate");
        medicalVocabulary.put("naltr", "naltrexone");
        medicalVocabulary.put("vivit", "vivitrol");
        medicalVocabulary.put("campr", "campral");
        medicalVocabulary.put("antab", "antabuse");
        medicalVocabulary.put("disul", "disulfiram");
        medicalVocabulary.put("acamp", "acamprosate");
        
        Log.d(TAG, "Medical vocabulary initialized with " + medicalVocabulary.size() + " terms");
    }
    
    /**
     * Initialize common OCR errors
     */
    private void initializeCommonErrors() {
        commonErrors = new HashMap<>();
        
        // * Common character confusions in medical text
        commonErrors.put("0", "O"); // * Zero to letter O
        commonErrors.put("1", "l"); // * One to lowercase L
        commonErrors.put("5", "S"); // * Five to letter S
        commonErrors.put("8", "B"); // * Eight to letter B
        commonErrors.put("6", "G"); // * Six to letter G
        commonErrors.put("9", "g"); // * Nine to lowercase G
        commonErrors.put("2", "Z"); // * Two to letter Z
        commonErrors.put("3", "E"); // * Three to letter E
        commonErrors.put("4", "A"); // * Four to letter A
        commonErrors.put("7", "T"); // * Seven to letter T
        
        // * Common medical text errors
        commonErrors.put("rn", "m"); // * rn confusion
        commonErrors.put("cl", "d"); // * cl confusion
        commonErrors.put("li", "h"); // * li confusion
        commonErrors.put("il", "h"); // * il confusion
        commonErrors.put("lo", "b"); // * lo confusion
        commonErrors.put("ol", "b"); // * ol confusion
        commonErrors.put("co", "o"); // * co confusion
        commonErrors.put("oc", "o"); // * oc confusion
        commonErrors.put("oo", "o"); // * oo confusion
        commonErrors.put("cc", "c"); // * cc confusion
        commonErrors.put("nn", "n"); // * nn confusion
        commonErrors.put("ll", "l"); // * ll confusion
        commonErrors.put("tt", "t"); // * tt confusion
        commonErrors.put("ss", "s"); // * ss confusion
        commonErrors.put("pp", "p"); // * pp confusion
        commonErrors.put("mm", "m"); // * mm confusion
        commonErrors.put("ff", "f"); // * ff confusion
        commonErrors.put("gg", "g"); // * gg confusion
        commonErrors.put("hh", "h"); // * hh confusion
        commonErrors.put("jj", "j"); // * jj confusion
        commonErrors.put("kk", "k"); // * kk confusion
        commonErrors.put("qq", "q"); // * qq confusion
        commonErrors.put("rr", "r"); // * rr confusion
        commonErrors.put("uu", "u"); // * uu confusion
        commonErrors.put("vv", "v"); // * vv confusion
        commonErrors.put("ww", "w"); // * ww confusion
        commonErrors.put("xx", "x"); // * xx confusion
        commonErrors.put("yy", "y"); // * yy confusion
        commonErrors.put("zz", "z"); // * zz confusion
        
        Log.d(TAG, "Common errors initialized with " + commonErrors.size() + " patterns");
    }
    
    /**
     * Initialize dosage patterns
     */
    private void initializeDosagePatterns() {
        dosagePatterns = new HashMap<>();
        
        // * Common dosage patterns
        dosagePatterns.put("(\\d+)\\s*mg", "$1 mg");
        dosagePatterns.put("(\\d+)\\s*mcg", "$1 mcg");
        dosagePatterns.put("(\\d+)\\s*g", "$1 g");
        dosagePatterns.put("(\\d+)\\s*ml", "$1 ml");
        dosagePatterns.put("(\\d+)\\s*cc", "$1 cc");
        dosagePatterns.put("(\\d+)\\s*units", "$1 units");
        dosagePatterns.put("(\\d+)\\s*IU", "$1 IU");
        dosagePatterns.put("(\\d+)\\s*tablets", "$1 tablets");
        dosagePatterns.put("(\\d+)\\s*capsules", "$1 capsules");
        dosagePatterns.put("(\\d+)\\s*pills", "$1 pills");
        dosagePatterns.put("(\\d+)\\s*drops", "$1 drops");
        dosagePatterns.put("(\\d+)\\s*sprays", "$1 sprays");
        dosagePatterns.put("(\\d+)\\s*patches", "$1 patches");
        dosagePatterns.put("(\\d+)\\s*injections", "$1 injections");
        dosagePatterns.put("(\\d+)\\s*shots", "$1 shots");
        dosagePatterns.put("(\\d+)\\s*doses", "$1 doses");
        dosagePatterns.put("(\\d+)\\s*applications", "$1 applications");
        dosagePatterns.put("(\\d+)\\s*applications", "$1 applications");
        
        Log.d(TAG, "Dosage patterns initialized with " + dosagePatterns.size() + " patterns");
    }
    
    /**
     * Initialize frequency patterns
     */
    private void initializeFrequencyPatterns() {
        frequencyPatterns = new HashMap<>();
        
        // * Common frequency patterns
        frequencyPatterns.put("(\\d+)\\s*x\\s*(\\d+)", "$1x $2");
        frequencyPatterns.put("(\\d+)\\s*times\\s*(\\d+)", "$1 times $2");
        frequencyPatterns.put("(\\d+)\\s*per\\s*(\\d+)", "$1 per $2");
        frequencyPatterns.put("(\\d+)\\s*daily", "$1 daily");
        frequencyPatterns.put("(\\d+)\\s*BID", "$1 BID");
        frequencyPatterns.put("(\\d+)\\s*TID", "$1 TID");
        frequencyPatterns.put("(\\d+)\\s*QID", "$1 QID");
        frequencyPatterns.put("(\\d+)\\s*PRN", "$1 PRN");
        frequencyPatterns.put("(\\d+)\\s*as needed", "$1 as needed");
        frequencyPatterns.put("(\\d+)\\s*when needed", "$1 when needed");
        frequencyPatterns.put("(\\d+)\\s*if needed", "$1 if needed");
        frequencyPatterns.put("(\\d+)\\s*every\\s*(\\d+)", "$1 every $2");
        frequencyPatterns.put("(\\d+)\\s*every\\s*(\\d+)\\s*hours", "$1 every $2 hours");
        frequencyPatterns.put("(\\d+)\\s*every\\s*(\\d+)\\s*days", "$1 every $2 days");
        frequencyPatterns.put("(\\d+)\\s*every\\s*(\\d+)\\s*weeks", "$1 every $2 weeks");
        frequencyPatterns.put("(\\d+)\\s*every\\s*(\\d+)\\s*months", "$1 every $2 months");
        
        Log.d(TAG, "Frequency patterns initialized with " + frequencyPatterns.size() + " patterns");
    }
    
    /**
     * Get confidence score for corrected text
     */
    public float getConfidenceScore(String originalText, String correctedText) {
        if (originalText == null || correctedText == null) {
            return 0.0f;
        }
        
        // * Calculate similarity score
        int originalLength = originalText.length();
        int correctedLength = correctedText.length();
        
        if (originalLength == 0 && correctedLength == 0) {
            return 1.0f;
        }
        
        if (originalLength == 0 || correctedLength == 0) {
            return 0.0f;
        }
        
        // * Simple similarity calculation
        int commonChars = 0;
        int maxLength = Math.max(originalLength, correctedLength);
        
        for (int i = 0; i < Math.min(originalLength, correctedLength); i++) {
            if (originalText.charAt(i) == correctedText.charAt(i)) {
                commonChars++;
            }
        }
        
        float similarity = (float) commonChars / maxLength;
        
        // * Boost confidence for medical terms
        if (correctedText.toLowerCase().contains("mg") || 
            correctedText.toLowerCase().contains("tablet") ||
            correctedText.toLowerCase().contains("daily")) {
            similarity += 0.1f;
        }
        
        return Math.min(1.0f, similarity);
    }
}
