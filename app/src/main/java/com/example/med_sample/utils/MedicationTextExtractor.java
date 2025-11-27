package com.example.med_sample.utils;

import android.content.Context;
import android.util.Log;

import com.example.med_sample.data.database.MedicationDao;
import com.example.med_sample.data.model.Medication;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MedicationTextExtractor {
    private static final String TAG = "MedTextExtractor";
    private Context context;

    public MedicationTextExtractor(Context context) {
        this.context = context;
    }

    public void processMedicationText(String text, MedicationExtractionListener listener) {
        // Extract potential medication names
        List<String> potentialMedications = extractMedicationNames(text);

        // Extract dosage information
        Map<String, String> dosageInfo = extractDosageInfo(text);

        // Extract frequency information
        Map<String, String> frequencyInfo = extractFrequencyInfo(text);

        // Validate and process each potential medication
        validateMedications(potentialMedications, dosageInfo, frequencyInfo, listener);
    }

    private List<String> extractMedicationNames(String text) {
        List<String> names = new ArrayList<>();

        // Common medication name patterns
        Pattern medPattern = Pattern.compile("\\b[A-Z][a-z]{2,}(\\s[A-Z][a-z]{2,})?\\b");
        Matcher matcher = medPattern.matcher(text);

        while (matcher.find()) {
            String potential = matcher.group();
            if (!isCommonWord(potential)) {
                names.add(potential);
            }
        }

        // Also check for capitalized words that could be medication names
        Pattern capPattern = Pattern.compile("\\b[A-Z]{3,}\\b");
        matcher = capPattern.matcher(text);

        while (matcher.find()) {
            names.add(matcher.group());
        }

        return names;
    }

    private boolean isCommonWord(String word) {
        String[] commonWords = {"Take", "With", "Daily", "Dose", "Tablet", "Capsule", "Medicine"};
        for (String common : commonWords) {
            if (word.equalsIgnoreCase(common)) {
                return true;
            }
        }
        return false;
    }

    private Map<String, String> extractDosageInfo(String text) {
        Map<String, String> dosageMap = new HashMap<>();

        // Look for common dosage patterns like 10mg, 5mL, etc.
        Pattern dosagePattern = Pattern.compile(
                "\\b(\\d+(\\.\\d+)?\\s*(mg|ml|mcg|g))\\b",
                Pattern.CASE_INSENSITIVE);
        Matcher matcher = dosagePattern.matcher(text);

        while (matcher.find()) {
            // Get surrounding text to associate with medication name
            String surroundingText = getSurroundingText(text, matcher.start(), 50);
            String dosage = matcher.group();

            // Look for medication name in surrounding text
            for (String medName : extractMedicationNames(surroundingText)) {
                dosageMap.put(medName.toLowerCase(), dosage);
            }
        }

        return dosageMap;
    }

    private Map<String, String> extractFrequencyInfo(String text) {
        Map<String, String> frequencyMap = new HashMap<>();

        // Common frequency patterns
        String[] frequencyPatterns = {
                "\\b(once|twice|three times|\\d+ times)\\s+daily\\b",
                "\\bevery\\s+\\d+\\s+hours\\b",
                "\\b(morning|evening|night|bedtime)\\b",
                "\\b(daily|weekly|monthly)\\b",
                "\\bwith meals\\b"
        };

        for (String patternStr : frequencyPatterns) {
            Pattern pattern = Pattern.compile(patternStr, Pattern.CASE_INSENSITIVE);
            Matcher matcher = pattern.matcher(text);

            while (matcher.find()) {
                // Get surrounding text to associate with medication name
                String surroundingText = getSurroundingText(text, matcher.start(), 50);
                String frequency = matcher.group();

                // Look for medication name in surrounding text
                for (String medName : extractMedicationNames(surroundingText)) {
                    frequencyMap.put(medName.toLowerCase(), frequency);
                }
            }
        }

        return frequencyMap;
    }

    private String getSurroundingText(String text, int position, int range) {
        int start = Math.max(0, position - range);
        int end = Math.min(text.length(), position + range);
        return text.substring(start, end);
    }

    private void validateMedications(List<String> potentialMeds,
                                     Map<String, String> dosageInfo,
                                     Map<String, String> frequencyInfo,
                                     MedicationExtractionListener listener) {
        List<MedicationInfo> results = new ArrayList<>();

        if (potentialMeds.isEmpty()) {
            listener.onMedicationsExtracted(results);
            return;
        }

        // For each potential medication, try to validate and extract info
        for (String medName : potentialMeds) {
            String dosage = findBestMatch(medName, dosageInfo);
            String frequency = findBestMatch(medName, frequencyInfo);

            // Create medication info object with extracted data
            MedicationInfo info = new MedicationInfo(
                    capitalizeFirstLetter(medName),
                    dosage,
                    frequency
            );

            results.add(info);
        }

        listener.onMedicationsExtracted(results);
    }

    private String findBestMatch(String medName, Map<String, String> infoMap) {
        // Try exact match first
        if (infoMap.containsKey(medName.toLowerCase())) {
            return infoMap.get(medName.toLowerCase());
        }

        // Try partial matches
        for (String key : infoMap.keySet()) {
            if (key.toLowerCase().contains(medName.toLowerCase()) ||
                    medName.toLowerCase().contains(key.toLowerCase())) {
                return infoMap.get(key);
            }
        }

        return medName.contains("dosage") ? "Unknown dosage" : "Unknown frequency";
    }

    private String capitalizeFirstLetter(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return text.substring(0, 1).toUpperCase() + text.substring(1).toLowerCase();
    }

    /**
     * Extract structured medication information from OCR text
     * Enhanced method for manuscript requirements
     */
    public MedicationInfo extractMedicationInfo(String ocrText) {
        if (ocrText == null || ocrText.trim().isEmpty()) {
            return new MedicationInfo("", "", "", "");
        }

        String text = ocrText.toLowerCase().trim();

        // Extract medicine name (first significant word that could be a medication)
        String medicineName = extractMedicineName(text);

        // Extract dosage information
        String dosage = extractDosageString(text);

        // Extract frequency information
        String frequency = extractFrequencyString(text);

        // Extract instructions
        String instructions = extractInstructions(text);

        MedicationInfo info = new MedicationInfo(medicineName, dosage, frequency, instructions);

        // Extract additional structured information
        info.setMedicineForm(extractMedicineForm(text));
        info.setStrength(extractStrength(text));
        info.setUnit(extractUnit(text));
        info.setRequiresFood(checkFoodRequirement(text));
        info.setTimeOfDay(extractTimeOfDay(text));

        return info;
    }

    private String extractMedicineName(String text) {
        // Look for medication name patterns - typically at the beginning or after common prefixes
        Pattern medNamePattern = Pattern.compile("(?:^|\\s)(\\b[A-Za-z]{3,}(?:cillin|mycin|pril|sartan|olol|azole|ide|ine|ate|one)\\b)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = medNamePattern.matcher(text);

        if (matcher.find()) {
            return matcher.group(1).trim();
        }

        // Fallback: look for capitalized words that could be medications
        Pattern capitalizedPattern = Pattern.compile("\\b[A-Z][a-z]{2,}\\b");
        matcher = capitalizedPattern.matcher(text);

        while (matcher.find()) {
            String word = matcher.group();
            if (!isCommonWord(word.toLowerCase())) {
                return word;
            }
        }

        return "";
    }

    private String extractDosageString(String text) {
        // Look for dosage patterns: number + unit
        Pattern dosagePattern = Pattern.compile("(\\d+(?:\\.\\d+)?\\s*(?:mg|g|ml|mcg|units?|iu|cc))\\b", Pattern.CASE_INSENSITIVE);
        Matcher matcher = dosagePattern.matcher(text);

        if (matcher.find()) {
            return matcher.group(1);
        }

        // Look for tablet/capsule counts
        Pattern tabletPattern = Pattern.compile("(\\d+\\s*(?:tablet|tab|capsule|cap|pill)s?)\\b", Pattern.CASE_INSENSITIVE);
        matcher = tabletPattern.matcher(text);

        if (matcher.find()) {
            return matcher.group(1);
        }

        return "";
    }

    private String extractFrequencyString(String text) {
        // Look for frequency patterns
        Pattern frequencyPattern = Pattern.compile("(\\d+\\s*(?:times?|x)\\s*(?:per\\s*)?(?:day|daily|week|weekly|month|monthly)|(?:once|twice|three times)\\s*(?:per\\s*)?(?:day|daily|week|weekly)|(?:every\\s*\\d+\\s*hours?)|(?:morning|evening|night|bedtime)|(?:with meals|after meals|before meals))", Pattern.CASE_INSENSITIVE);
        Matcher matcher = frequencyPattern.matcher(text);

        if (matcher.find()) {
            return matcher.group(1);
        }

        // * Look for abbreviated patterns - include all medical abbreviations (OD, BD, BID, TID, QID, QD, HS, PRN)
        Pattern abbrevPattern = Pattern.compile("\\b(od|o\\.d|bd|b\\.d|bid|b\\.i\\.d|tid|t\\.i\\.d|qid|q\\.i\\.d|qd|q\\.d|hs|h\\.s|prn|p\\.r\\.n|q\\d+h|as needed)\\b", Pattern.CASE_INSENSITIVE);
        matcher = abbrevPattern.matcher(text);

        if (matcher.find()) {
            return expandAbbreviation(matcher.group(1));
        }

        return "";
    }

    private String extractInstructions(String text) {
        // Look for instruction patterns
        Pattern instructionPattern = Pattern.compile("(?:take|use|apply|insert)\\s+(.*?)(?:\\.|$|\\n)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = instructionPattern.matcher(text);

        StringBuilder instructions = new StringBuilder();
        while (matcher.find()) {
            if (instructions.length() > 0) {
                instructions.append("; ");
            }
            instructions.append(matcher.group(1).trim());
        }

        // Look for additional instruction keywords
        if (text.contains("with food")) instructions.append("; take with food");
        if (text.contains("without food") || text.contains("empty stomach")) instructions.append("; take on empty stomach");
        if (text.contains("as needed") || text.contains("prn")) instructions.append("; as needed");
        if (text.contains("for pain")) instructions.append("; for pain");
        if (text.contains("for infection")) instructions.append("; for infection");

        return instructions.toString();
    }

    private String extractMedicineForm(String text) {
        Pattern formPattern = Pattern.compile("\\b(tablet|capsule|liquid|syrup|suspension|injection|cream|ointment|drops|patch)s?\\b", Pattern.CASE_INSENSITIVE);
        Matcher matcher = formPattern.matcher(text);

        if (matcher.find()) {
            return matcher.group(1).toLowerCase();
        }

        return "";
    }

    private String extractStrength(String text) {
        Pattern strengthPattern = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:mg|g|ml|mcg|units?|iu)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = strengthPattern.matcher(text);

        if (matcher.find()) {
            return matcher.group(1);
        }

        return "";
    }

    private String extractUnit(String text) {
        Pattern unitPattern = Pattern.compile("\\d+(?:\\.\\d+)?\\s*(mg|g|ml|mcg|units?|iu)\\b", Pattern.CASE_INSENSITIVE);
        Matcher matcher = unitPattern.matcher(text);

        if (matcher.find()) {
            return matcher.group(1).toLowerCase();
        }

        return "";
    }

    private boolean checkFoodRequirement(String text) {
        return text.contains("with food") || text.contains("with meals");
    }

    private String extractTimeOfDay(String text) {
        Pattern timePattern = Pattern.compile("\\b(morning|evening|night|bedtime|noon)\\b", Pattern.CASE_INSENSITIVE);
        Matcher matcher = timePattern.matcher(text);

        if (matcher.find()) {
            return matcher.group(1).toLowerCase();
        }

        return "";
    }

    // * Use centralized MedicalAbbreviations utility for consistent abbreviation expansion
    private String expandAbbreviation(String abbrev) {
        String expanded = MedicalAbbreviations.expandAbbreviation(abbrev);
        // If expansion didn't change the input, return original (not found in abbreviations)
        if (expanded.equals(abbrev)) {
            return abbrev;
        }
        return expanded;
    }

    /**
     * Class to hold extracted medication information
     * Enhanced for structured extraction as per manuscript requirements
     */
    public static class MedicationInfo {
        private String name;
        private String extractedDosage;
        private String extractedFrequency;
        private String instructions;
        private String genericName;
        private String standardDosage;
        private String medicineForm; // tablet, capsule, liquid, etc.
        private String strength; // extracted strength value
        private String unit; // mg, ml, etc.
        private boolean requiresFood; // take with/without food
        private String timeOfDay; // morning, evening, etc.

        public MedicationInfo(String name, String extractedDosage, String extractedFrequency) {
            this.name = name;
            this.extractedDosage = extractedDosage;
            this.extractedFrequency = extractedFrequency;
            this.instructions = "";
            this.genericName = "";
            this.standardDosage = "";
            this.medicineForm = "";
            this.strength = "";
            this.unit = "";
            this.requiresFood = false;
            this.timeOfDay = "";
        }

        // Enhanced constructor for structured extraction
        public MedicationInfo(String name, String dosage, String frequency, String instructions) {
            this(name, dosage, frequency);
            this.instructions = instructions != null ? instructions : "";
        }

        // Getters
        public String getName() { return name; }
        public String getMedicineName() { return name; } // Alias for AccuracyEvaluator compatibility
        public String getExtractedDosage() { return extractedDosage; }
        public String getDosage() { return extractedDosage; } // Alias for AccuracyEvaluator compatibility
        public String getExtractedFrequency() { return extractedFrequency; }
        public String getFrequency() { return extractedFrequency; } // Alias for AccuracyEvaluator compatibility
        public String getInstructions() { return instructions; }
        public String getGenericName() { return genericName; }
        public String getStandardDosage() { return standardDosage; }
        public String getMedicineForm() { return medicineForm; }
        public String getStrength() { return strength; }
        public String getUnit() { return unit; }
        public boolean isRequiresFood() { return requiresFood; }
        public String getTimeOfDay() { return timeOfDay; }

        // Setters
        public void setName(String name) { this.name = name; }
        public void setExtractedDosage(String extractedDosage) { this.extractedDosage = extractedDosage; }
        public void setExtractedFrequency(String extractedFrequency) { this.extractedFrequency = extractedFrequency; }
        public void setInstructions(String instructions) { this.instructions = instructions; }
        public void setGenericName(String genericName) { this.genericName = genericName; }
        public void setStandardDosage(String standardDosage) { this.standardDosage = standardDosage; }
        public void setMedicineForm(String medicineForm) { this.medicineForm = medicineForm; }
        public void setStrength(String strength) { this.strength = strength; }
        public void setUnit(String unit) { this.unit = unit; }
        public void setRequiresFood(boolean requiresFood) { this.requiresFood = requiresFood; }
        public void setTimeOfDay(String timeOfDay) { this.timeOfDay = timeOfDay; }

        @Override
        public String toString() {
            return "Medicine: " + name +
                    "\nGeneric Name: " + genericName +
                    "\nDosage: " + extractedDosage +
                    "\nStandard Dosage: " + standardDosage +
                    "\nFrequency: " + extractedFrequency;
        }
    }

    /**
     * Listener for medication extraction results
     */
    public interface MedicationExtractionListener {
        void onMedicationsExtracted(List<MedicationInfo> medications);
    }
}