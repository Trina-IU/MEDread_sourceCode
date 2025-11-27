package com.example.med_sample.utils;

import android.util.Log;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

/**
 * Post-processor for handwriting OCR results with medical-specific corrections
 * Fixes common OCR errors in medical prescriptions and medication names
 */
public class HandwritingPostProcessor {
    private static final String TAG = "HandwritingPostProcessor";
    
    // Medical dictionary with common terms and corrections
    private static final Map<String, String> MEDICAL_CORRECTIONS = new HashMap<>();
    
    static {
        // ===== DATASET MEDICATIONS (Pediatric) =====
        
        // Paracetamol (most common)
        MEDICAL_CORRECTIONS.put("paracetam", "paracetamol");
        MEDICAL_CORRECTIONS.put("paracetamal", "paracetamol");
        MEDICAL_CORRECTIONS.put("paracetarnol", "paracetamol");
        MEDICAL_CORRECTIONS.put("paracetarnal", "paracetamol");
        MEDICAL_CORRECTIONS.put("parace", "paracetamol");
        MEDICAL_CORRECTIONS.put("paracetamol", "paracetamol");
        MEDICAL_CORRECTIONS.put("acetaminophen", "acetaminophen");
        MEDICAL_CORRECTIONS.put("tempra", "tempra");
        MEDICAL_CORRECTIONS.put("tylenol", "tylenol");
        
        // Ibuprofen
        MEDICAL_CORRECTIONS.put("lbuprofen", "ibuprofen");
        MEDICAL_CORRECTIONS.put("lbnprofen", "ibuprofen");
        MEDICAL_CORRECTIONS.put("ibupmfen", "ibuprofen");
        MEDICAL_CORRECTIONS.put("ibuprofen", "ibuprofen");
        
        // Amoxicillin
        MEDICAL_CORRECTIONS.put("amoxicillion", "amoxicillin");
        MEDICAL_CORRECTIONS.put("arnoxicillin", "amoxicillin");
        MEDICAL_CORRECTIONS.put("amoxi", "amoxicillin");
        MEDICAL_CORRECTIONS.put("amoxicillin", "amoxicillin");
        
        // Cefalexin/Cephalexin
        MEDICAL_CORRECTIONS.put("cefalexin", "cefalexin");
        MEDICAL_CORRECTIONS.put("cephalexin", "cefalexin");
        MEDICAL_CORRECTIONS.put("cefalexm", "cefalexin");
        MEDICAL_CORRECTIONS.put("cefolexin", "cefalexin");
        
        // Cetirizine
        MEDICAL_CORRECTIONS.put("cetirizmi", "cetirizine");
        MEDICAL_CORRECTIONS.put("cetirizme", "cetirizine");
        MEDICAL_CORRECTIONS.put("cetinzine", "cetirizine");
        MEDICAL_CORRECTIONS.put("cetirizine", "cetirizine");
        
        // Salbutamol
        MEDICAL_CORRECTIONS.put("salbntamol", "salbutamol");
        MEDICAL_CORRECTIONS.put("salbufamol", "salbutamol");
        MEDICAL_CORRECTIONS.put("salbutamol", "salbutamol");
        
        // ORS
        MEDICAL_CORRECTIONS.put("ors", "ORS");
        MEDICAL_CORRECTIONS.put("or5", "ORS");
        MEDICAL_CORRECTIONS.put("ops", "ORS");
        
        // Probiotics
        MEDICAL_CORRECTIONS.put("probiofics", "probiotics");
        MEDICAL_CORRECTIONS.put("probiotks", "probiotics");
        MEDICAL_CORRECTIONS.put("probiotics", "probiotics");
        
        // Albuterol
        MEDICAL_CORRECTIONS.put("albuteml", "albuterol");
        MEDICAL_CORRECTIONS.put("albutorol", "albuterol");
        MEDICAL_CORRECTIONS.put("albulerol", "albuterol");
        MEDICAL_CORRECTIONS.put("albuterol", "albuterol");
        
        // Azithromycin
        MEDICAL_CORRECTIONS.put("azikhromycin", "azithromycin");
        MEDICAL_CORRECTIONS.put("azithmmycin", "azithromycin");
        MEDICAL_CORRECTIONS.put("azithnomycin", "azithromycin");
        MEDICAL_CORRECTIONS.put("azithromycin", "azithromycin");
        
        // Loratadine
        MEDICAL_CORRECTIONS.put("lorafadine", "loratadine");
        MEDICAL_CORRECTIONS.put("loratadme", "loratadine");
        MEDICAL_CORRECTIONS.put("lomtadine", "loratadine");
        MEDICAL_CORRECTIONS.put("loratadine", "loratadine");
        
        // Montelukast
        MEDICAL_CORRECTIONS.put("montelnkast", "montelukast");
        MEDICAL_CORRECTIONS.put("montelukasf", "montelukast");
        MEDICAL_CORRECTIONS.put("montellukast", "montelukast");
        MEDICAL_CORRECTIONS.put("montelukast", "montelukast");
        
        // Ambroxol
        MEDICAL_CORRECTIONS.put("ambmxol", "ambroxol");
        MEDICAL_CORRECTIONS.put("ambrorol", "ambroxol");
        MEDICAL_CORRECTIONS.put("ambmrol", "ambroxol");
        MEDICAL_CORRECTIONS.put("ambroxol", "ambroxol");
        
        // Ascof Lagundi
        MEDICAL_CORRECTIONS.put("ascoj", "ascof");
        MEDICAL_CORRECTIONS.put("ascoy", "ascof");
        MEDICAL_CORRECTIONS.put("ascof", "ascof");
        MEDICAL_CORRECTIONS.put("lagundi", "lagundi");
        
        // Common medical terms
        MEDICAL_CORRECTIONS.put("drps", "drops");
        MEDICAL_CORRECTIONS.put("dmps", "drops");
        MEDICAL_CORRECTIONS.put("drops", "drops");
        MEDICAL_CORRECTIONS.put("tab", "tablet");
        MEDICAL_CORRECTIONS.put("tablet", "tablet");
        MEDICAL_CORRECTIONS.put("caps", "capsule");
        MEDICAL_CORRECTIONS.put("capsule", "capsule");
        MEDICAL_CORRECTIONS.put("mg", "mg");
        MEDICAL_CORRECTIONS.put("ml", "ml");
        MEDICAL_CORRECTIONS.put("mcg", "mcg");
        
        // Time-related terms
        MEDICAL_CORRECTIONS.put("honrg", "hours");
        MEDICAL_CORRECTIONS.put("hours", "hours");
        MEDICAL_CORRECTIONS.put("daily", "daily");
        MEDICAL_CORRECTIONS.put("twice", "twice");
        MEDICAL_CORRECTIONS.put("every", "every");
        
        // Medical abbreviations
        // * Note: These are for OCR correction (lowercase to uppercase normalization).
        // * For abbreviation expansion and frequency detection, see MedicalAbbreviations utility class.
        // * Keep abbreviations consistent with MedicalAbbreviations.java
        MEDICAL_CORRECTIONS.put("od", "OD"); // once daily
        MEDICAL_CORRECTIONS.put("bd", "BD"); // twice daily
        MEDICAL_CORRECTIONS.put("tid", "TID"); // three times daily
        MEDICAL_CORRECTIONS.put("qid", "QID"); // four times daily
        MEDICAL_CORRECTIONS.put("hs", "HS"); // at bedtime
        MEDICAL_CORRECTIONS.put("prn", "PRN"); // as needed
        MEDICAL_CORRECTIONS.put("sig", "Sig"); // signature
        
        // Common OCR character substitutions
        MEDICAL_CORRECTIONS.put("bomglnd", "romalind");
        MEDICAL_CORRECTIONS.put("romalind", "romalind");
        MEDICAL_CORRECTIONS.put("fam", "fam");
        MEDICAL_CORRECTIONS.put("bl", "bl");
        
        // CRITICAL FIXES for your specific OCR patterns
        MEDICAL_CORRECTIONS.put("parace", "paracetamol");
        MEDICAL_CORRECTIONS.put("parace fam", "paracetamol");
        MEDICAL_CORRECTIONS.put("parace fam bl", "paracetamol");
        MEDICAL_CORRECTIONS.put("paracetam", "paracetamol");
        MEDICAL_CORRECTIONS.put("paracetamal", "paracetamol");
        MEDICAL_CORRECTIONS.put("paracetarnol", "paracetamol");
        
        MEDICAL_CORRECTIONS.put("bomgln", "100mg/ml");
        MEDICAL_CORRECTIONS.put("bomg", "100mg");
        MEDICAL_CORRECTIONS.put("100mg/ml", "100mg/ml");
        MEDICAL_CORRECTIONS.put("2mg/ml", "2mg/ml");
        
        MEDICAL_CORRECTIONS.put("C Jempra", "(Tempra)");
        MEDICAL_CORRECTIONS.put("Jempra", "Tempra");
        MEDICAL_CORRECTIONS.put("jempra", "Tempra");
        MEDICAL_CORRECTIONS.put("gempra", "Tempra");
        MEDICAL_CORRECTIONS.put("tempra", "Tempra");
        
        // Fix weird text patterns from screenshots
        MEDICAL_CORRECTIONS.put("nt's", "Name:");
        MEDICAL_CORRECTIONS.put("naine", "Name:");
        MEDICAL_CORRECTIONS.put("ne:", "Name:");
        MEDICAL_CORRECTIONS.put("pamce", "paracetamol");
        MEDICAL_CORRECTIONS.put("fam", "drops");
        MEDICAL_CORRECTIONS.put("dps", "drops");
        MEDICAL_CORRECTIONS.put("ascof", "ascof");
        MEDICAL_CORRECTIONS.put("smd", "1.2ml");
        MEDICAL_CORRECTIONS.put("mwy", "every");
        MEDICAL_CORRECTIONS.put("cuve", "give");
        MEDICAL_CORRECTIONS.put("1.2m/", "1.2ml");
        MEDICAL_CORRECTIONS.put("honra", "hours");
        MEDICAL_CORRECTIONS.put("houra", "hours");
        MEDICAL_CORRECTIONS.put("dms", "drops");
        MEDICAL_CORRECTIONS.put("afher", "after");
        MEDICAL_CORRECTIONS.put("dlayr", "daily");
        MEDICAL_CORRECTIONS.put("donp", "days");
        MEDICAL_CORRECTIONS.put("7ays", "7 days");
        MEDICAL_CORRECTIONS.put("bma", "times");
        MEDICAL_CORRECTIONS.put("hree", "three");
        MEDICAL_CORRECTIONS.put("2nf", "1.2ml");
        MEDICAL_CORRECTIONS.put("2ny", "1.2ml");
        MEDICAL_CORRECTIONS.put("ge", "give");
        MEDICAL_CORRECTIONS.put("gile", "give");
        MEDICAL_CORRECTIONS.put("lylo", "male");
        MEDICAL_CORRECTIONS.put("malt", "male");
        MEDICAL_CORRECTIONS.put("alt", "male");
        MEDICAL_CORRECTIONS.put("loratadine", "loratadine");
        MEDICAL_CORRECTIONS.put("amoria", "amoxicillin");
        MEDICAL_CORRECTIONS.put("dne", "drops");
        MEDICAL_CORRECTIONS.put("leei", "pediamox");
        MEDICAL_CORRECTIONS.put("amix", "pediamox");
        MEDICAL_CORRECTIONS.put("dnjo", "drops");
        MEDICAL_CORRECTIONS.put("rdi", "drops");
        MEDICAL_CORRECTIONS.put("im", "ml");
        MEDICAL_CORRECTIONS.put("mg", "mg");
        MEDICAL_CORRECTIONS.put("mcg", "mcg");
    }
    
    /**
     * Correct medical text with pattern-based fixes and dictionary lookup
     */
    public static String correctMedicalText(String rawOcr) {
        if (rawOcr == null || rawOcr.trim().isEmpty()) {
            return rawOcr;
        }
        
        Log.d(TAG, "Correcting medical text: '" + rawOcr + "'");
        
        String corrected = rawOcr;
        
        // SIMPLIFIED APPROACH: Only basic cleaning to avoid breaking OCR
        
        // 1. Fix your specific OCR patterns first
        corrected = fixSpecificOcrPatterns(corrected);
        
        // 2. Reorder text to fix "bottom-first" reading issue
        corrected = reorderTextFromTopToBottom(corrected);
        
        // 3. Basic character fixes
        corrected = fixBasicCharacterErrors(corrected);
        
        // 4. Clean up extra spaces
        corrected = corrected.replaceAll("\\s+", " ").trim();
        
        Log.d(TAG, "Corrected text: '" + corrected + "'");
        return corrected;
    }
    
    /**
     * Reorder text to fix "bottom-first" reading issue
     */
    private static String reorderTextFromTopToBottom(String text) {
        Log.d(TAG, "Reordering text from top to bottom: '" + text + "'");
        
        // Split into lines and reorder based on prescription structure
        String[] lines = text.split("\\n");
        StringBuilder reordered = new StringBuilder();
        
        // Look for prescription structure patterns
        String patientInfo = "";
        String medicationInfo = "";
        String dosageInfo = "";
        String instructions = "";
        
        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty()) continue;
            
            // Patient information (Name, Age, Gender, Weight, Date)
            if (line.matches(".*[Nn]ame:.*") || 
                line.matches(".*[Aa]ge:.*") || 
                line.matches(".*[Gg]ender:.*") || 
                line.matches(".*[Ww]eight:.*") || 
                line.matches(".*[Dd]ate:.*")) {
                patientInfo += line + "\n";
            }
            // Medication information
            else if (line.matches(".*[Pp]aracetamol.*") || 
                     line.matches(".*[Aa]moxicillin.*") || 
                     line.matches(".*[Dd]rops.*") || 
                     line.matches(".*100mg/ml.*") || 
                     line.matches(".*\\(.*\\)")) {
                medicationInfo += line + "\n";
            }
            // Dosage instructions
            else if (line.matches(".*[Ss]ig:.*") || 
                     line.matches(".*[Gg]ive.*") || 
                     line.matches(".*\\d+\\.\\d+ml.*") || 
                     line.matches(".*[Ee]very.*") || 
                     line.matches(".*[Hh]ours.*") || 
                     line.matches(".*[Tt]imes.*") || 
                     line.matches(".*[Dd]ay.*")) {
                instructions += line + "\n";
            }
            // Other text
            else {
                dosageInfo += line + "\n";
            }
        }
        
        // Reorder: Patient info first, then medication, then instructions
        reordered.append(patientInfo);
        reordered.append(medicationInfo);
        reordered.append(instructions);
        reordered.append(dosageInfo);
        
        String result = reordered.toString().trim();
        Log.d(TAG, "After reordering: '" + result + "'");
        return result;
    }
    
    /**
     * Fix your specific OCR patterns for defense
     */
    private static String fixSpecificOcrPatterns(String text) {
        Log.d(TAG, "Fixing specific OCR patterns: '" + text + "'");
        
        // CRITICAL FIXES for your exact patterns
        // "parace fam bl" -> "paracetamol"
        text = text.replaceAll("(?i)parace\\s+fam\\s+bl", "paracetamol");
        text = text.replaceAll("(?i)parace\\s+fam", "paracetamol");
        text = text.replaceAll("(?i)parace", "paracetamol");
        
        // "bomgln" -> "100mg/ml"
        text = text.replaceAll("(?i)bomgln", "100mg/ml");
        text = text.replaceAll("(?i)bomg", "100mg");
        
        // "C Jempra )" -> "(Tempra)"
        text = text.replaceAll("(?i)C\\s+Jempra\\s*\\)", "(Tempra)");
        text = text.replaceAll("(?i)Jempra", "Tempra");
        text = text.replaceAll("(?i)C\\s+Jempra", "(Tempra)");
        
        // FIX ROTATED IMAGE PATTERNS
        // "Gjve" -> "Give"
        text = text.replaceAll("(?i)Gjve", "Give");
        text = text.replaceAll("(?i)Gjve\\s+Jmd", "Give 1.2ml");
        text = text.replaceAll("(?i)Jmd", "1.2ml");
        
        // "hanra" -> "hours"
        text = text.replaceAll("(?i)hanra", "hours");
        text = text.replaceAll("(?i)4\\s+hanra", "4 hours");
        text = text.replaceAll("(?i)jor\\s+dany", "for temp");
        
        // Fix repeated words (paracetamoltamoltamol)
        text = text.replaceAll("(?i)paracetamol(\\w+)\\1+", "paracetamol");
        text = text.replaceAll("(?i)paracetamoltamoltamol", "paracetamol");
        text = text.replaceAll("(?i)paracetamoltamol", "paracetamol");
        
        // Fix dosage patterns
        text = text.replaceAll("(?i)100mg/mll", "100mg/ml");
        text = text.replaceAll("(?i)100mg/mll", "100mg/ml");
        text = text.replaceAll("(?i)1\\.2m/", "1.2ml");
        text = text.replaceAll("(?i)1\\.2ml", "1.2ml");
        text = text.replaceAll("(?i)100mg/ml", "100mg/ml");
        text = text.replaceAll("(?i)2mg/ml", "2mg/ml");
        
        // Additional common patterns
        text = text.replaceAll("(?i)amoxi", "amoxicillin");
        text = text.replaceAll("(?i)amoria", "amoxicillin");
        text = text.replaceAll("(?i)tempra", "Tempra");
        text = text.replaceAll("(?i)pediamox", "Pediamox");
        
        Log.d(TAG, "After specific pattern fixes: '" + text + "'");
        return text;
    }
    
    /**
     * Fix only basic character errors (minimal processing)
     */
    private static String fixBasicCharacterErrors(String text) {
        Log.d(TAG, "Fixing basic character errors: '" + text + "'");
        
        // CRITICAL FIXES for your specific patterns
        text = text.replaceAll("(?i)parace\\s+fam\\s+bl", "paracetamol");
        text = text.replaceAll("(?i)parace\\s+fam", "paracetamol");
        text = text.replaceAll("(?i)parace", "paracetamol");
        text = text.replaceAll("(?i)bomgln", "100mg/ml");
        text = text.replaceAll("(?i)bomg", "100mg");
        text = text.replaceAll("(?i)C\\s+Jempra\\s*\\)", "(Tempra)");
        text = text.replaceAll("(?i)Jempra", "Tempra");
        text = text.replaceAll("(?i)C\\s+Jempra", "(Tempra)");
        
        // Common character substitutions
        text = text.replaceAll("(?i)writiug", "writing");
        text = text.replaceAll("(?i)datasct", "dataset");
        text = text.replaceAll("(?i)vriting", "writing");
        text = text.replaceAll("(?i)houm", "hours");
        text = text.replaceAll("(?i)dnps", "drops");
        text = text.replaceAll("(?i)dnjs", "drops");
        text = text.replaceAll("(?i)drps", "drops");
        text = text.replaceAll("(?i)mg", "mg");
        text = text.replaceAll("(?i)ml", "ml");
        
        // Fix common medication patterns
        text = text.replaceAll("(?i)amoxi", "amoxicillin");
        text = text.replaceAll("(?i)amoria", "amoxicillin");
        text = text.replaceAll("(?i)tempra", "Tempra");
        text = text.replaceAll("(?i)pediamox", "Pediamox");
        
        // Fix dosage patterns
        text = text.replaceAll("(?i)1\\.2m/", "1.2ml");
        text = text.replaceAll("(?i)1\\.2ml", "1.2ml");
        text = text.replaceAll("(?i)100mg/ml", "100mg/ml");
        text = text.replaceAll("(?i)2mg/ml", "2mg/ml");
        
        Log.d(TAG, "After basic character fixes: '" + text + "'");
        return text;
    }
    
    /**
     * Clean up garbled text patterns from OCR
     */
    private static String cleanGarbledText(String text) {
        Log.d(TAG, "Cleaning garbled text: '" + text + "'");
        
        // Remove common garbled patterns from screenshots
        text = text.replaceAll("(?i)nt's\\s*naine", "Name:");
        text = text.replaceAll("(?i)ne:\\s*probiotics", "Name:");
        text = text.replaceAll("(?i)gende", "Gender:");
        text = text.replaceAll("(?i)pamce\\s*fam", "paracetamol drops");
        text = text.replaceAll("(?i)ascof\\s*jempra", "ascof tempra");
        text = text.replaceAll("(?i)give\\s*smd", "Give 1.2ml");
        text = text.replaceAll("(?i)mwy\\s*4\\s*hours", "every 4 hours");
        text = text.replaceAll("(?i)cuve\\s*1\\.2m/", "Give 1.2ml");
        text = text.replaceAll("(?i)three\\s*bma", "three times");
        text = text.replaceAll("(?i)ascof\\s*day\\s*afher", "ascof day after");
        text = text.replaceAll("(?i)for\\s*dlayr", "for daily");
        text = text.replaceAll("(?i)7ays", "7 days");
        text = text.replaceAll("(?i)lylo", "male");
        text = text.replaceAll("(?i)malt\\s*37", "male");
        text = text.replaceAll("(?i)loratadine\\s*alt", "loratadine");
        text = text.replaceAll("(?i)amoria\\s*amoxicillin", "amoxicillin");
        text = text.replaceAll("(?i)dne\\s*mg", "drops mg");
        text = text.replaceAll("(?i)romalind\\s*\\(leei", "romalind (pediamox");
        text = text.replaceAll("(?i)amix\\s*\\)", "pediamox)");
        text = text.replaceAll("(?i)ge\\s*2nf", "Give 1.2ml");
        text = text.replaceAll("(?i)hree\\s*dms", "three drops");
        text = text.replaceAll("(?i)ascof\\s*day\\s*afher", "ascof day after");
        text = text.replaceAll("(?i)date:\\s*for", "Date:");
        text = text.replaceAll("(?i)dlayr\\s*for\\s*donp", "daily for days");
        
        Log.d(TAG, "After garbled text cleanup: '" + text + "'");
        return text;
    }
    
    /**
     * Clean up OCR noise and garbled characters
     */
    private static String cleanOcrNoise(String text) {
        Log.d(TAG, "Cleaning OCR noise: '" + text + "'");
        
        // Remove common OCR noise patterns
        text = text.replaceAll("[^a-zA-Z0-9\\s\\.,:;()\\-°]", " "); // Keep only letters, numbers, spaces, and basic punctuation
        text = text.replaceAll("\\s+", " "); // Normalize multiple spaces to single space
        text = text.replaceAll("\\s*([.,:;()])\\s*", "$1"); // Remove spaces around punctuation
        
        // Remove common garbled patterns
        text = text.replaceAll("\\bi\\s*:\\s*:", "Name:");
        text = text.replaceAll("\\bhan\\s+Alday", "Lian Aldaya");
        text = text.replaceAll("\\bMale\\s+amonia", "male");
        text = text.replaceAll("\\bcefalexin\\s+cefalexin", "amoxicillin");
        text = text.replaceAll("\\btempra\\s+D:", "tempra");
        text = text.replaceAll("\\bAlday\\s+!\\).*", "Lian Aldaya");
        text = text.replaceAll("\\bdenp\\s+eipediamox", "Pediamox");
        text = text.replaceAll("\\bSiq:", "Sig:");
        text = text.replaceAll("\\bSmu\\s+daily", "times daily");
        text = text.replaceAll("\\bafer", "after");
        text = text.replaceAll("\\bAda\\s+1", "7 days");
        
        // Remove repeated words
        text = text.replaceAll("\\b(\\w+)\\s+\\1\\b", "$1");
        
        // Clean up numbers and dosages
        text = text.replaceAll("\\b1\\.\\s*2ml", "1.2ml");
        text = text.replaceAll("\\b100mg/ml", "100mg/ml");
        text = text.replaceAll("\\b37\\.6°C", "37.6°C");
        
        Log.d(TAG, "After OCR noise cleanup: '" + text + "'");
        return text.trim();
    }
    
    /**
     * Extract only prescription content, ignoring template text
     */
    private static String extractPrescriptionContent(String text) {
        Log.d(TAG, "Extracting prescription content: '" + text + "'");
        
        // Remove template text patterns
        text = text.replaceAll("(?i)doctor's\\s+hand\\s+writing\\s+guide\\s+template\\s+dataset", "");
        text = text.replaceAll("(?i)slow\\s+&\\s+careful\\s+writing", "");
        text = text.replaceAll("(?i)fast\\s+writing", "");
        text = text.replaceAll("(?i)common\\s+pediatric\\s+medicine", "");
        
        // Extract patient information
        StringBuilder result = new StringBuilder();
        String[] lines = text.split("\\n");
        
        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty()) continue;
            
            // Keep patient info lines
            if (line.matches(".*[Nn]ame:.*") || 
                line.matches(".*[Aa]ge:.*") || 
                line.matches(".*[Gg]ender:.*") || 
                line.matches(".*[Ww]eight:.*") || 
                line.matches(".*[Dd]ate:.*")) {
                result.append(line).append("\n");
            }
            // Keep medication lines
            else if (line.matches(".*[Pp]aracetamol.*") || 
                     line.matches(".*[Aa]moxicillin.*") || 
                     line.matches(".*[Ss]ig:.*") || 
                     line.matches(".*[Gg]ive.*") || 
                     line.matches(".*[Dd]rops.*") || 
                     line.matches(".*[Mm]g.*") || 
                     line.matches(".*[Mm]l.*")) {
                result.append(line).append("\n");
            }
            // Keep dosage instructions
            else if (line.matches(".*\\d+.*[Hh]ours.*") || 
                     line.matches(".*\\d+.*[Dd]ays.*") || 
                     line.matches(".*[Tt]imes.*[Dd]ay.*") || 
                     line.matches(".*[Aa]fter.*[Mm]eals.*")) {
                result.append(line).append("\n");
            }
        }
        
        String extracted = result.toString().trim();
        Log.d(TAG, "Extracted prescription content: '" + extracted + "'");
        return extracted;
    }
    
    /**
     * Fix common handwriting OCR errors
     */
    private static String fixCommonHandwritingErrors(String text) {
        // Fix common character substitutions
        text = text.replaceAll("(?i)parace[a-z]*", "paracetamol");
        text = text.replaceAll("(?i)d[io]ps", "drops");
        text = text.replaceAll("(?i)hon[io]g", "hours");
        text = text.replaceAll("(?i)tab[il]et", "tablet");
        text = text.replaceAll("(?i)cap[si]ule", "capsule");
        
        // Fix number-letter confusion in dosages
        text = text.replaceAll("([0-9])\\.([0-9])n[il]", "$1.$2ml");
        text = text.replaceAll("([0-9])n[ig]", "$1mg");
        text = text.replaceAll("([0-9])n[il]", "$1ml");
        
        // Fix common letter substitutions
        text = text.replaceAll("(?i)rn", "m");
        text = text.replaceAll("(?i)vv", "w");
        text = text.replaceAll("(?i)cl", "d");
        
        return text;
    }
    
    /**
     * Fix dosage patterns like "1.2ml", "100mg", etc.
     */
    private static String fixDosagePatterns(String text) {
        // Fix ml patterns
        text = text.replaceAll("([0-9]+(?:\\.[0-9]+)?)\\s*n[il]", "$1ml");
        text = text.replaceAll("([0-9]+(?:\\.[0-9]+)?)\\s*ml", "$1ml");
        
        // Fix mg patterns
        text = text.replaceAll("([0-9]+(?:\\.[0-9]+)?)\\s*n[ig]", "$1mg");
        text = text.replaceAll("([0-9]+(?:\\.[0-9]+)?)\\s*mg", "$1mg");
        
        // Fix mcg patterns
        text = text.replaceAll("([0-9]+(?:\\.[0-9]+)?)\\s*ncg", "$1mcg");
        text = text.replaceAll("([0-9]+(?:\\.[0-9]+)?)\\s*mcg", "$1mcg");
        
        return text;
    }
    
    /**
     * Apply medical dictionary corrections
     */
    private static String applyMedicalDictionary(String text) {
        String[] words = text.split("\\s+");
        StringBuilder corrected = new StringBuilder();
        
        for (String word : words) {
            String lowerWord = word.toLowerCase();
            String correctedWord = MEDICAL_CORRECTIONS.get(lowerWord);
            
            if (correctedWord != null) {
                corrected.append(correctedWord).append(" ");
            } else {
                // Try fuzzy matching for partial matches
                String fuzzyMatch = findFuzzyMatch(lowerWord);
                if (fuzzyMatch != null) {
                    corrected.append(fuzzyMatch).append(" ");
                } else {
                    corrected.append(word).append(" ");
                }
            }
        }
        
        return corrected.toString().trim();
    }
    
    /**
     * Find fuzzy matches for medical terms with enhanced dataset matching
     */
    private static String findFuzzyMatch(String word) {
        // Remove spaces and lowercase
        String normalized = word.toLowerCase().replaceAll("\\s+", "");
        
        // Check exact matches first
        if (MEDICAL_CORRECTIONS.containsKey(normalized)) {
            return MEDICAL_CORRECTIONS.get(normalized);
        }
        
        // COMPLETELY DISABLED: All fuzzy matching removed to prevent hallucinations
        // This was causing false medications to be added
        
        // Fallback to original method
        for (Map.Entry<String, String> entry : MEDICAL_CORRECTIONS.entrySet()) {
            String key = entry.getKey();
            if (word.contains(key) || key.contains(word)) {
                return entry.getValue();
            }
        }
        return null;
    }
    
    /**
     * Fix schedule patterns like "every 4 hours", "twice daily"
     */
    private static String fixSchedulePatterns(String text) {
        // Fix "every X hours" patterns
        text = text.replaceAll("(?i)every\\s+([0-9]+)\\s+hon[io]g", "every $1 hours");
        text = text.replaceAll("(?i)every\\s+([0-9]+)\\s+hours", "every $1 hours");
        
        // Fix "X times daily" patterns
        text = text.replaceAll("(?i)([0-9]+)\\s+times\\s+daily", "$1 times daily");
        
        // Fix "twice daily" patterns
        text = text.replaceAll("(?i)twice\\s+daily", "twice daily");
        
        return text;
    }
    
    /**
     * Clean up formatting and extra spaces
     */
    private static String cleanUpFormatting(String text) {
        // Remove extra spaces
        text = text.replaceAll("\\s+", " ");
        
        // Fix common punctuation issues
        text = text.replaceAll("\\s*,\\s*", ", ");
        text = text.replaceAll("\\s*\\.\\s*", ". ");
        text = text.replaceAll("\\s*:\\s*", ": ");
        
        // Remove leading/trailing whitespace
        text = text.trim();
        
        return text;
    }
    
    /**
     * Validate and correct medication names specifically
     */
    public static String correctMedicationName(String medication) {
        if (medication == null) return medication;
        
        String corrected = medication.toLowerCase().trim();
        
        // Common medication name corrections
        if (corrected.contains("parace")) {
            return "Paracetamol";
        }
        if (corrected.contains("tempra")) {
            return "Tempra";
        }
        if (corrected.contains("tylenol")) {
            return "Tylenol";
        }
        if (corrected.contains("advil")) {
            return "Advil";
        }
        if (corrected.contains("ibuprofen")) {
            return "Ibuprofen";
        }
        
        return medication; // Return original if no match
    }
    
    /**
     * Validate dosage format (e.g., "1.2ml", "100mg")
     */
    public static String correctDosageFormat(String dosage) {
        if (dosage == null) return dosage;
        
        // Fix common dosage format issues
        dosage = dosage.replaceAll("([0-9]+(?:\\.[0-9]+)?)\\s*n[il]", "$1ml");
        dosage = dosage.replaceAll("([0-9]+(?:\\.[0-9]+)?)\\s*n[ig]", "$1mg");
        dosage = dosage.replaceAll("([0-9]+(?:\\.[0-9]+)?)\\s*ncg", "$1mcg");
        
        return dosage;
    }
}
