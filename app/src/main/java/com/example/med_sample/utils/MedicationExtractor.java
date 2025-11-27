package com.example.med_sample.utils;

import android.util.Log;

import com.example.med_sample.ml.VocabularyManager;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * * MEDICATION EXTRACTOR
 * ! Extracts medications with context from full prescription text
 * ? Handles multi-line medication parsing, dosage detection, and instruction parsing
 */
public class MedicationExtractor {
    
    private static final String TAG = "MedicationExtractor";
    
    // Common medications for matching
    private static final String[] COMMON_MEDICATIONS = {
        "amoxicillin", "azithromycin", "cefuroxime", "ciprofloxacin", "clindamycin",
        "coamoxiclav", "augmentin", "doxycycline", "erythromycin", "metronidazole",
        "vancomycin", "cephalexin", "clarithromycin", "levofloxacin", "trimethoprim",
        "sulfamethoxazole", "ampicillin", "tetracycline", "penicillin",
        "amlodipine", "atenolol", "candesartan", "enalapril", "losartan",
        "metoprolol", "nifedipine", "telmisartan", "valsartan", "verapamil",
        "bisoprolol", "perindopril", "irbesartan", "metformin", "glibenclamide",
        "glimepiride", "pioglitazone", "sitagliptin", "gliclazide", "insulin",
        "paracetamol", "ibuprofen", "mefenamic", "aspirin", "diclofenac",
        "naproxen", "celecoxib", "tramadol", "cetirizine", "loratadine",
        "diphenhydramine", "chlorpheniramine", "fexofenadine", "salbutamol",
        "albuterol", "budesonide", "montelukast", "salmeterol", "simvastatin",
        "atorvastatin", "rosuvastatin", "fenofibrate", "omeprazole", "ranitidine",
        "famotidine", "lansoprazole", "esomeprazole", "loperamide", "domperidone",
        "ondansetron", "hyoscine", "metoclopramide", "ambroxol", "carbocisteine",
        "bromhexine", "guaifenesin", "furosemide", "spironolactone",
        "hydrochlorothiazide", "digoxin", "isosorbide", "fluoxetine", "sertraline",
        "amitriptyline", "escitalopram", "duloxetine", "warfarin", "rivaroxaban",
        "apixaban", "clopidogrel", "carbamazepine", "valproic", "phenytoin",
        "levetiracetam", "risperidone", "olanzapine", "quetiapine", "haloperidol",
        "fluconazole", "ketoconazole", "clotrimazole", "miconazole", "acyclovir",
        "oseltamivir", "lamivudine", "favipiravir", "prednisone", "prednisolone",
        "hydrocortisone", "dexamethasone", "betamethasone", "methylprednisolone",
        "levothyroxine", "methimazole", "propylthiouracil", "ascorbic", "biogesic",
        "bioflu", "neozep", "decolgen", "kremil", "diatabs", "tempra", "cefalexin",
        "ascof", "lagundi", "solmux", "tuseran", "robitussin"
    };
    
    public static class MedicationEntry {
        public String medicationName;
        public String dosage;
        public String frequency;
        public String instructions;
        public int confidence;
        
        public MedicationEntry() {
            medicationName = "";
            dosage = "";
            frequency = "";
            instructions = "";
            confidence = 0;
        }
        
        @Override
        public String toString() {
            return "MedicationEntry{" +
                    "name='" + medicationName + '\'' +
                    ", dosage='" + dosage + '\'' +
                    ", frequency='" + frequency + '\'' +
                    ", instructions='" + instructions + '\'' +
                    ", confidence=" + confidence +
                    '}';
        }
    }
    
    private VocabularyManager vocabularyManager;
    
    public MedicationExtractor(VocabularyManager vocabularyManager) {
        this.vocabularyManager = vocabularyManager;
    }
    
    /**
     * * Extract medications from full prescription text
     * ! Main entry point for medication extraction
     */
    public List<MedicationEntry> extractMedications(String fullPrescriptionText) {
        Log.d(TAG, "=== EXTRACTING MEDICATIONS FROM PRESCRIPTION TEXT ===");
        Log.d(TAG, "Input text: '" + fullPrescriptionText + "'");
        
        if (fullPrescriptionText == null || fullPrescriptionText.trim().isEmpty()) {
            Log.w(TAG, "Empty prescription text provided");
            return new ArrayList<>();
        }
        
        List<MedicationEntry> medications = new ArrayList<>();
        
        try {
            // 1. Split into lines and clean
            String[] lines = fullPrescriptionText.split("\\n");
            List<String> cleanedLines = new ArrayList<>();
            
            for (String line : lines) {
                String cleaned = line.trim();
                if (!cleaned.isEmpty()) {
                    cleanedLines.add(cleaned);
                }
            }
            
            Log.d(TAG, "Found " + cleanedLines.size() + " non-empty lines");
            
            // 2. Identify medication lines vs dosage/instruction lines
            MedicationEntry currentMed = null;
            
            for (int i = 0; i < cleanedLines.size(); i++) {
                String line = cleanedLines.get(i);
                Log.d(TAG, "Processing line " + (i + 1) + ": '" + line + "'");
                
                if (isMedicationLine(line)) {
                    // Start new medication entry
                    if (currentMed != null) {
                        medications.add(currentMed);
                        Log.d(TAG, "Completed medication: " + currentMed.toString());
                    }
                    
                    currentMed = new MedicationEntry();
                    currentMed.medicationName = extractMedicationName(line);
                    currentMed.confidence = calculateConfidence(line, currentMed.medicationName);
                    
                    Log.d(TAG, "Started new medication: " + currentMed.medicationName);
                    
                } else if (isDosageLine(line) && currentMed != null) {
                    currentMed.dosage = extractDosage(line);
                    Log.d(TAG, "Added dosage: " + currentMed.dosage);
                    
                } else if (isInstructionLine(line) && currentMed != null) {
                    currentMed.instructions = line;
                    Log.d(TAG, "Added instructions: " + currentMed.instructions);
                    
                } else if (isFrequencyLine(line) && currentMed != null) {
                    currentMed.frequency = line;
                    Log.d(TAG, "Added frequency: " + currentMed.frequency);
                }
            }
            
            // Add the last medication if exists
            if (currentMed != null) {
                medications.add(currentMed);
                Log.d(TAG, "Completed final medication: " + currentMed.toString());
            }
            
            Log.d(TAG, "Extracted " + medications.size() + " medications total");
            return medications;
            
        } catch (Exception e) {
            Log.e(TAG, "Error extracting medications", e);
            return new ArrayList<>();
        }
    }
    
    /**
     * * Check if line contains a medication name
     * ! Uses fuzzy matching against COMMON_MEDICATIONS
     */
    private boolean isMedicationLine(String line) {
        if (line == null || line.trim().isEmpty()) {
            return false;
        }
        
        String cleanLine = line.toLowerCase().replaceAll("[^a-z\\s]", "");
        
        // Check against common medications
        for (String medication : COMMON_MEDICATIONS) {
            if (similarity(cleanLine, medication) > 0.60) {
                Log.d(TAG, "Medication match found: '" + line + "' → '" + medication + "' (similarity: " + String.format("%.2f", similarity(cleanLine, medication)) + ")");
                return true;
            }
        }
        
        // Check against learned corrections
        if (vocabularyManager != null) {
            String corrected = vocabularyManager.applyVocabularyCorrections(line);
            if (!corrected.equals(line)) {
                Log.d(TAG, "Learned correction match: '" + line + "' → '" + corrected + "'");
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * * Extract medication name from line
     * ! Finds the best matching medication name
     */
    private String extractMedicationName(String line) {
        String cleanLine = line.toLowerCase().replaceAll("[^a-z\\s]", "");
        String bestMatch = null;
        double bestSimilarity = 0.0;
        
        // Check against common medications
        for (String medication : COMMON_MEDICATIONS) {
            double sim = similarity(cleanLine, medication);
            if (sim > bestSimilarity && sim > 0.60) {
                bestSimilarity = sim;
                bestMatch = medication;
            }
        }
        
        // Check against learned corrections
        if (vocabularyManager != null) {
            String corrected = vocabularyManager.applyVocabularyCorrections(line);
            if (!corrected.equals(line)) {
                double sim = similarity(cleanLine, corrected.toLowerCase());
                if (sim > bestSimilarity) {
                    bestMatch = corrected;
                }
            }
        }
        
        return bestMatch != null ? bestMatch : line;
    }
    
    /**
     * * Check if line contains dosage info
     * ! Looks for patterns like "500mg", "1 tablet", "5ml", etc.
     */
    private boolean isDosageLine(String line) {
        if (line == null || line.trim().isEmpty()) {
            return false;
        }
        
        // Common dosage patterns
        String[] dosagePatterns = {
            "\\d+\\s*(mg|ml|g|mcg|microgram)",
            "\\d+\\s*(tablet|tab|capsule|cap)",
            "\\d+\\s*(ml|milliliter)",
            "\\d+\\s*(drops|dps)",
            "\\d+\\s*(units|iu)"
        };
        
        for (String pattern : dosagePatterns) {
            if (Pattern.compile(pattern, Pattern.CASE_INSENSITIVE).matcher(line).find()) {
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * * Extract dosage from line
     * ! Extracts the dosage information
     */
    private String extractDosage(String line) {
        return line.trim();
    }
    
    /**
     * * Check if line contains frequency info
     * ! Looks for patterns like "2x daily", "once daily", "3 times"
     */
    private boolean isFrequencyLine(String line) {
        if (line == null || line.trim().isEmpty()) {
            return false;
        }
        
        String[] frequencyPatterns = {
            "\\d+\\s*x\\s*daily",
            "\\d+\\s*times\\s*daily",
            "once\\s*daily",
            "twice\\s*daily",
            "thrice\\s*daily",
            "every\\s*\\d+\\s*hours",
            "as\\s*needed",
            "prn"
        };
        
        for (String pattern : frequencyPatterns) {
            if (Pattern.compile(pattern, Pattern.CASE_INSENSITIVE).matcher(line).find()) {
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * * Check if line contains instructions
     * ! Looks for instruction patterns
     */
    private boolean isInstructionLine(String line) {
        if (line == null || line.trim().isEmpty()) {
            return false;
        }
        
        String[] instructionPatterns = {
            "take\\s*after\\s*meals",
            "take\\s*before\\s*meals",
            "take\\s*with\\s*food",
            "take\\s*on\\s*empty\\s*stomach",
            "before\\s*bedtime",
            "in\\s*the\\s*morning",
            "at\\s*night",
            "with\\s*water",
            "avoid\\s*alcohol"
        };
        
        for (String pattern : instructionPatterns) {
            if (Pattern.compile(pattern, Pattern.CASE_INSENSITIVE).matcher(line).find()) {
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * * Calculate confidence score for medication match
     * ! Higher confidence for exact matches, lower for fuzzy matches
     */
    private int calculateConfidence(String originalLine, String matchedMedication) {
        if (originalLine.equalsIgnoreCase(matchedMedication)) {
            return 100; // Exact match
        }
        
        double similarity = similarity(originalLine.toLowerCase(), matchedMedication.toLowerCase());
        return (int) (similarity * 100);
    }
    
    /**
     * * Calculate similarity between two strings
     * ! Uses Levenshtein distance for similarity calculation
     */
    private double similarity(String s1, String s2) {
        if (s1 == null || s2 == null) {
            return 0.0;
        }
        if (s1.equals(s2)) {
            return 1.0;
        }
        
        int maxLength = Math.max(s1.length(), s2.length());
        if (maxLength == 0) {
            return 1.0;
        }
        
        int distance = levenshteinDistance(s1, s2);
        return (maxLength - distance) / (double) maxLength;
    }
    
    /**
     * * Calculate Levenshtein distance between two strings
     */
    private int levenshteinDistance(String s1, String s2) {
        int[][] dp = new int[s1.length() + 1][s2.length() + 1];
        
        for (int i = 0; i <= s1.length(); i++) {
            dp[i][0] = i;
        }
        for (int j = 0; j <= s2.length(); j++) {
            dp[0][j] = j;
        }
        
        for (int i = 1; i <= s1.length(); i++) {
            for (int j = 1; j <= s2.length(); j++) {
                int cost = (s1.charAt(i - 1) == s2.charAt(j - 1)) ? 0 : 1;
                dp[i][j] = Math.min(
                    Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                );
            }
        }
        
        return dp[s1.length()][s2.length()];
    }
}




