package com.example.med_sample.utils;

import android.content.Context;
import android.util.Log;
import com.example.med_sample.data.PhilippineMedicationDatabase;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pediatric Validator for dosage validation and priority matching of pediatric medications
 * Features:
 * - Age-appropriate dosage validation
 * - Pediatric medication prioritization
 * - Dosage range checking
 * - Safety warnings for pediatric medications
 */
public class PediatricValidator {
    private static final String TAG = "PediatricValidator";
    
    private final Context context;
    private final PhilippineMedicationDatabase medicationDatabase;
    
    // Age group patterns
    private static final Pattern AGE_PATTERN = Pattern.compile("(\\d+)\\s*(month|mo|year|yr|y\\.o\\.|years?)\\s*(?:old)?", Pattern.CASE_INSENSITIVE);
    
    // Dosage patterns
    private static final Pattern DOSAGE_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(mg|mcg|ml|g|tablet|capsule|drop|tsp|tbsp|cc|iu|unit)", Pattern.CASE_INSENSITIVE);
    
    public PediatricValidator(Context context) {
        this.context = context;
        this.medicationDatabase = PhilippineMedicationDatabase.getInstance(context);
    }
    
    /**
     * Validate pediatric dosage with age-specific checking
     */
    public PediatricValidationResult validatePediatricDosage(String medicationName, String dosage, String ageText) {
        Log.d(TAG, "Validating pediatric dosage: " + medicationName + " - " + dosage + " for age: " + ageText);
        
        PediatricValidationResult result = new PediatricValidationResult();
        result.medicationName = medicationName;
        result.dosage = dosage;
        result.ageText = ageText;
        
        // Check if medication is pediatric
        if (!medicationDatabase.isPediatricMedication(medicationName)) {
            result.valid = false;
            result.warnings.add("Medication is not marked as pediatric-safe");
            return result;
        }
        
        // Parse age
        String ageGroup = parseAgeGroup(ageText);
        if (ageGroup == null) {
            result.warnings.add("Could not determine age group from: " + ageText);
            ageGroup = "unknown";
        }
        result.ageGroup = ageGroup;
        
        // Parse dosage
        DosageInfo dosageInfo = parseDosage(dosage);
        if (dosageInfo == null) {
            result.valid = false;
            result.warnings.add("Could not parse dosage: " + dosage);
            return result;
        }
        result.dosageInfo = dosageInfo;
        
        // Get medication info
        PhilippineMedicationDatabase.MedicationInfo medication = medicationDatabase.findMedicationByName(medicationName);
        if (medication == null) {
            result.valid = false;
            result.warnings.add("Medication not found in database");
            return result;
        }
        
        // Check age-specific dosing
        if (medication.ageGroups != null && medication.ageGroups.containsKey(ageGroup)) {
            String recommendedDosage = medication.ageGroups.get(ageGroup);
            result.recommendedDosage = recommendedDosage;
            result.valid = true;
            
            // Compare with recommended dosage
            if (!isDosageWithinRange(dosageInfo, recommendedDosage)) {
                result.warnings.add("Dosage may be outside recommended range for age group");
            }
        } else {
            result.warnings.add("No specific dosing information available for age group: " + ageGroup);
            result.valid = true; // Still valid, just no specific guidance
        }
        
        // Check maximum daily dose
        if (medication.maxDailyDose != null && !medication.maxDailyDose.isEmpty()) {
            result.maxDailyDose = medication.maxDailyDose;
            
            // Basic safety check for high dosages
            if (dosageInfo.value > 1000 && (dosageInfo.unit.equals("mg") || dosageInfo.unit.equals("mcg"))) {
                result.warnings.add("High dosage detected - verify with healthcare provider");
            }
        }
        
        // Set priority boost for pediatric medications
        result.priorityBoost = medicationDatabase.getPediatricPriorityBoost(medicationName);
        
        Log.d(TAG, "Pediatric validation result: " + result.valid + " - " + result.warnings);
        return result;
    }
    
    /**
     * Parse age group from age text
     */
    private String parseAgeGroup(String ageText) {
        if (ageText == null || ageText.trim().isEmpty()) {
            return null;
        }
        
        Matcher matcher = AGE_PATTERN.matcher(ageText);
        if (matcher.find()) {
            int age = Integer.parseInt(matcher.group(1));
            String unit = matcher.group(2).toLowerCase();
            
            // Convert to months for consistent comparison
            int ageInMonths;
            if (unit.startsWith("month") || unit.equals("mo")) {
                ageInMonths = age;
            } else if (unit.startsWith("year") || unit.equals("yr") || unit.equals("y.o.")) {
                ageInMonths = age * 12;
            } else {
                ageInMonths = age; // Assume months if unclear
            }
            
            // Map to age groups
            if (ageInMonths <= 6) {
                return "0-6mo";
            } else if (ageInMonths <= 12) {
                return "6-12mo";
            } else if (ageInMonths <= 24) {
                return "1-2yr";
            } else if (ageInMonths <= 72) {
                return "2-6yr";
            } else if (ageInMonths <= 144) {
                return "6-12yr";
            } else {
                return "12+yr";
            }
        }
        
        return null;
    }
    
    /**
     * Parse dosage information from dosage text
     */
    private DosageInfo parseDosage(String dosage) {
        if (dosage == null || dosage.trim().isEmpty()) {
            return null;
        }
        
        Matcher matcher = DOSAGE_PATTERN.matcher(dosage);
        if (matcher.find()) {
            DosageInfo info = new DosageInfo();
            info.value = Double.parseDouble(matcher.group(1));
            info.unit = matcher.group(2).toLowerCase();
            return info;
        }
        
        return null;
    }
    
    /**
     * Check if dosage is within recommended range
     */
    private boolean isDosageWithinRange(DosageInfo dosage, String recommendedDosage) {
        // Simple range checking - can be enhanced with more sophisticated parsing
        if (recommendedDosage == null || recommendedDosage.isEmpty()) {
            return true;
        }
        
        // Extract numeric value from recommended dosage
        Matcher matcher = DOSAGE_PATTERN.matcher(recommendedDosage);
        if (matcher.find()) {
            double recommendedValue = Double.parseDouble(matcher.group(1));
            String recommendedUnit = matcher.group(2).toLowerCase();
            
            // Check if units match
            if (!dosage.unit.equals(recommendedUnit)) {
                return false;
            }
            
            // Allow 20% variance
            double variance = Math.abs(dosage.value - recommendedValue) / recommendedValue;
            return variance <= 0.2;
        }
        
        return true;
    }
    
    /**
     * Get pediatric medication suggestions
     */
    public List<PhilippineMedicationDatabase.MedicationInfo> getPediatricMedicationSuggestions(String partialName) {
        return medicationDatabase.getMedicationSuggestions(partialName, 10);
    }
    
    /**
     * Check if medication is safe for pediatric use
     */
    public boolean isPediatricSafe(String medicationName) {
        return medicationDatabase.isPediatricMedication(medicationName);
    }
    
    /**
     * Get priority boost for pediatric medications
     */
    public double getPediatricPriorityBoost(String medicationName) {
        return medicationDatabase.getPediatricPriorityBoost(medicationName);
    }
    
    /**
     * Pediatric validation result
     */
    public static class PediatricValidationResult {
        public String medicationName;
        public String dosage;
        public String ageText;
        public String ageGroup;
        public DosageInfo dosageInfo;
        public boolean valid;
        public List<String> warnings;
        public String recommendedDosage;
        public String maxDailyDose;
        public double priorityBoost;
        
        public PediatricValidationResult() {
            this.warnings = new ArrayList<>();
            this.valid = false;
            this.priorityBoost = 1.0;
        }
    }
    
    /**
     * Dosage information
     */
    public static class DosageInfo {
        public double value;
        public String unit;
        
        @Override
        public String toString() {
            return value + unit;
        }
    }
}












