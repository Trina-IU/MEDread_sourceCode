package com.example.med_sample.utils;

import android.util.Log;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Enhanced medical information extractor that structures OCR text into
 * medicine name, dosage, frequency, and instructions as per manuscript requirements
 */
public class StructuredMedicalExtractor {
    private static final String TAG = "StructuredMedExtractor";

    public static class MedicationInfo {
        public String medicineName = "";
        public String dosage = "";
        public String frequency = "";
        public String instructions = "";
        public double confidence = 0.0;

        public MedicationInfo() {}

        public MedicationInfo(String name, String dosage, String frequency, String instructions, double confidence) {
            this.medicineName = name;
            this.dosage = dosage;
            this.frequency = frequency;
            this.instructions = instructions;
            this.confidence = confidence;
        }

        @Override
        public String toString() {
            return String.format("Medicine: %s | Dosage: %s | Frequency: %s | Instructions: %s | Confidence: %.2f",
                    medicineName, dosage, frequency, instructions, confidence);
        }

        public boolean isComplete() {
            return !medicineName.isEmpty() && !dosage.isEmpty() && !frequency.isEmpty();
        }
    }

    // Enhanced medication name patterns
    private static final Pattern[] MEDICINE_NAME_PATTERNS = {
        Pattern.compile("(?i)\\b([a-z]+(?:cillin|mycin|prazole|olol|sartan|statin|pine|zole|xetine))\\b"),
        Pattern.compile("(?i)\\b(acetaminophen|ibuprofen|aspirin|tylenol|advil|motrin)\\b"),
        Pattern.compile("(?i)\\b([a-z]{4,}\\s*(?:tablets?|caps?|capsules?|mg|mcg))\\b"),
        Pattern.compile("(?i)^([A-Z][a-z]+(?:[A-Z][a-z]+)*)(?:\\s|$)")
    };

    // Dosage patterns
    private static final Pattern[] DOSAGE_PATTERNS = {
        Pattern.compile("(?i)(\\d+(?:\\.\\d+)?\\s*(?:mg|mcg|g|ml|units?))"),
        Pattern.compile("(?i)(\\d+(?:\\.\\d+)?\\s*(?:milligrams?|micrograms?|grams?|milliliters?))"),
        Pattern.compile("(?i)(\\d+/\\d+\\s*(?:mg|mcg))"), // For combination drugs
        Pattern.compile("(?i)(one|two|three|four|five)\\s*(?:tablet|capsule|pill)s?")
    };

    // Frequency patterns
    private static final Pattern[] FREQUENCY_PATTERNS = {
        Pattern.compile("(?i)\\b(\\d+\\s*times?\\s*(?:a\\s*)?day|daily|twice\\s*daily|three\\s*times\\s*daily)\\b"),
        Pattern.compile("(?i)\\b(every\\s*\\d+\\s*hours?)\\b"),
        Pattern.compile("(?i)\\b(once|twice|thrice)\\s*(?:a\\s*day|daily)?\\b"),
        Pattern.compile("(?i)\\b(bid|tid|qid|qd|q\\d+h)\\b"), // Medical abbreviations
        Pattern.compile("(?i)\\b(morning|evening|night|bedtime|before\\s*meals?|after\\s*meals?)\\b")
    };

    // Instruction patterns
    private static final Pattern[] INSTRUCTION_PATTERNS = {
        Pattern.compile("(?i)\\b(take\\s*with\\s*food|take\\s*on\\s*empty\\s*stomach)\\b"),
        Pattern.compile("(?i)\\b(before\\s*meals?|after\\s*meals?|with\\s*meals?)\\b"),
        Pattern.compile("(?i)\\b(do\\s*not\\s*crush|swallow\\s*whole|chew\\s*thoroughly)\\b"),
        Pattern.compile("(?i)\\b(for\\s*\\d+\\s*days?|continue\\s*until\\s*finished)\\b"),
        Pattern.compile("(?i)\\b(as\\s*needed|prn|when\\s*required)\\b")
    };

    public static List<MedicationInfo> extractStructuredInfo(String ocrText) {
        if (ocrText == null || ocrText.trim().isEmpty()) {
            return new ArrayList<>();
        }

        Log.d(TAG, "Extracting structured info from: " + ocrText);

        List<MedicationInfo> medications = new ArrayList<>();
        String[] lines = ocrText.split("\n");

        MedicationInfo currentMed = new MedicationInfo();
        double totalConfidence = 0.0;
        int extractedFields = 0;

        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty()) continue;

            // Extract medicine name
            if (currentMed.medicineName.isEmpty()) {
                String medicineName = extractMedicineName(line);
                if (!medicineName.isEmpty()) {
                    currentMed.medicineName = medicineName;
                    totalConfidence += 0.9; // High confidence for medicine name
                    extractedFields++;
                    Log.d(TAG, "Extracted medicine name: " + medicineName);
                }
            }

            // Extract dosage
            if (currentMed.dosage.isEmpty()) {
                String dosage = extractDosage(line);
                if (!dosage.isEmpty()) {
                    currentMed.dosage = dosage;
                    totalConfidence += 0.8;
                    extractedFields++;
                    Log.d(TAG, "Extracted dosage: " + dosage);
                }
            }

            // Extract frequency
            if (currentMed.frequency.isEmpty()) {
                String frequency = extractFrequency(line);
                if (!frequency.isEmpty()) {
                    currentMed.frequency = frequency;
                    totalConfidence += 0.7;
                    extractedFields++;
                    Log.d(TAG, "Extracted frequency: " + frequency);
                }
            }

            // Extract instructions
            String instructions = extractInstructions(line);
            if (!instructions.isEmpty()) {
                if (!currentMed.instructions.isEmpty()) {
                    currentMed.instructions += "; " + instructions;
                } else {
                    currentMed.instructions = instructions;
                }
                totalConfidence += 0.5;
                extractedFields++;
                Log.d(TAG, "Extracted instructions: " + instructions);
            }
        }

        // Calculate final confidence
        if (extractedFields > 0) {
            currentMed.confidence = totalConfidence / extractedFields;
            medications.add(currentMed);
            Log.d(TAG, "Final medication info: " + currentMed.toString());
        }

        // If we didn't find structured info, try alternative extraction
        if (medications.isEmpty()) {
            MedicationInfo fallbackMed = performFallbackExtraction(ocrText);
            if (fallbackMed != null) {
                medications.add(fallbackMed);
            }
        }

        return medications;
    }

    private static String extractMedicineName(String text) {
        for (Pattern pattern : MEDICINE_NAME_PATTERNS) {
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                String name = matcher.group(1);
                if (name != null && name.length() > 2) {
                    return name.toLowerCase();
                }
            }
        }
        return "";
    }

    private static String extractDosage(String text) {
        for (Pattern pattern : DOSAGE_PATTERNS) {
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return "";
    }

    private static String extractFrequency(String text) {
        for (Pattern pattern : FREQUENCY_PATTERNS) {
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return "";
    }

    private static String extractInstructions(String text) {
        List<String> instructions = new ArrayList<>();
        for (Pattern pattern : INSTRUCTION_PATTERNS) {
            Matcher matcher = pattern.matcher(text);
            while (matcher.find()) {
                instructions.add(matcher.group(1));
            }
        }
        return String.join(", ", instructions);
    }

    private static MedicationInfo performFallbackExtraction(String text) {
        Log.d(TAG, "Performing fallback extraction");

        // Simple keyword-based extraction as fallback
        MedicationInfo med = new MedicationInfo();
        String lowerText = text.toLowerCase();

        // Look for any medication-like words
        String[] commonMeds = {"acetaminophen", "ibuprofen", "aspirin", "tylenol", "advil",
                              "amoxicillin", "lisinopril", "metformin", "atorvastatin"};

        for (String medName : commonMeds) {
            if (lowerText.contains(medName)) {
                med.medicineName = medName;
                break;
            }
        }

        // Look for any numeric dosage
        Pattern dosagePattern = Pattern.compile("(\\d+\\s*(?:mg|mcg))");
        Matcher matcher = dosagePattern.matcher(text);
        if (matcher.find()) {
            med.dosage = matcher.group(1);
        }

        // Look for frequency indicators
        if (lowerText.contains("daily") || lowerText.contains("day")) {
            med.frequency = "daily";
        } else if (lowerText.contains("twice")) {
            med.frequency = "twice daily";
        }

        med.confidence = 0.3; // Lower confidence for fallback

        return med.medicineName.isEmpty() && med.dosage.isEmpty() ? null : med;
    }

    /**
     * Validates extracted medication information against known medical patterns
     */
    public static boolean validateMedicationInfo(MedicationInfo medInfo) {
        if (medInfo == null) return false;

        // Basic validation rules
        boolean hasValidName = !medInfo.medicineName.isEmpty() &&
                              medInfo.medicineName.length() >= 3;

        boolean hasValidDosage = !medInfo.dosage.isEmpty() &&
                                medInfo.dosage.matches(".*\\d+.*(?:mg|mcg|g|ml).*");

        boolean hasValidFrequency = !medInfo.frequency.isEmpty();

        return hasValidName && hasValidDosage && hasValidFrequency;
    }
}
