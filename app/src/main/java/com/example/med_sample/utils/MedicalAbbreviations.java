package com.example.med_sample.utils;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.Arrays;
import java.util.regex.Pattern;

/**
 * Centralized utility class for medical abbreviation detection and expansion.
 * Provides a single source of truth for all medical abbreviations used in prescription parsing.
 * 
 * Supported abbreviations:
 * - OD: once daily
 * - BD: twice daily
 * - TID: three times daily
 * - QID: four times daily
 * - HS: at bedtime
 * - PRN: as needed
 * - Sig: signa (directions for use)
 */
public class MedicalAbbreviations {
    
    private static final Map<String, String> ABBREVIATION_TO_MEANING = new HashMap<>();
    private static final Map<String, Integer> ABBREVIATION_TO_FREQUENCY = new HashMap<>();
    private static final Map<String, String> ABBREVIATION_TO_FREQUENCY_TEXT = new HashMap<>();
    private static final Set<String> FREQUENCY_ABBREVIATIONS = new HashSet<>();
    
    static {
        // * Abbreviation to full meaning mapping
        ABBREVIATION_TO_MEANING.put("OD", "once daily");
        ABBREVIATION_TO_MEANING.put("od", "once daily");
        ABBREVIATION_TO_MEANING.put("o.d", "once daily");
        ABBREVIATION_TO_MEANING.put("o.d.", "once daily");
        
        ABBREVIATION_TO_MEANING.put("BD", "twice daily");
        ABBREVIATION_TO_MEANING.put("bd", "twice daily");
        ABBREVIATION_TO_MEANING.put("b.d", "twice daily");
        ABBREVIATION_TO_MEANING.put("b.d.", "twice daily");
        
        ABBREVIATION_TO_MEANING.put("BID", "twice daily");
        ABBREVIATION_TO_MEANING.put("bid", "twice daily");
        ABBREVIATION_TO_MEANING.put("b.i.d", "twice daily");
        ABBREVIATION_TO_MEANING.put("b.i.d.", "twice daily");
        
        ABBREVIATION_TO_MEANING.put("TID", "three times daily");
        ABBREVIATION_TO_MEANING.put("tid", "three times daily");
        ABBREVIATION_TO_MEANING.put("t.i.d", "three times daily");
        ABBREVIATION_TO_MEANING.put("t.i.d.", "three times daily");
        
        ABBREVIATION_TO_MEANING.put("QID", "four times daily");
        ABBREVIATION_TO_MEANING.put("qid", "four times daily");
        ABBREVIATION_TO_MEANING.put("q.i.d", "four times daily");
        ABBREVIATION_TO_MEANING.put("q.i.d.", "four times daily");
        
        ABBREVIATION_TO_MEANING.put("QD", "once daily");
        ABBREVIATION_TO_MEANING.put("qd", "once daily");
        ABBREVIATION_TO_MEANING.put("q.d", "once daily");
        ABBREVIATION_TO_MEANING.put("q.d.", "once daily");
        
        ABBREVIATION_TO_MEANING.put("HS", "at bedtime");
        ABBREVIATION_TO_MEANING.put("hs", "at bedtime");
        ABBREVIATION_TO_MEANING.put("h.s", "at bedtime");
        ABBREVIATION_TO_MEANING.put("h.s.", "at bedtime");
        
        ABBREVIATION_TO_MEANING.put("PRN", "as needed");
        ABBREVIATION_TO_MEANING.put("prn", "as needed");
        ABBREVIATION_TO_MEANING.put("p.r.n", "as needed");
        ABBREVIATION_TO_MEANING.put("p.r.n.", "as needed");
        
        ABBREVIATION_TO_MEANING.put("Sig", "signa");
        ABBREVIATION_TO_MEANING.put("sig", "signa");
        ABBREVIATION_TO_MEANING.put("SIG", "signa");
        
        // * Frequency mapping (number of times per day)
        ABBREVIATION_TO_FREQUENCY.put("OD", 1);
        ABBREVIATION_TO_FREQUENCY.put("od", 1);
        ABBREVIATION_TO_FREQUENCY.put("QD", 1);
        ABBREVIATION_TO_FREQUENCY.put("qd", 1);
        
        ABBREVIATION_TO_FREQUENCY.put("BD", 2);
        ABBREVIATION_TO_FREQUENCY.put("bd", 2);
        ABBREVIATION_TO_FREQUENCY.put("BID", 2);
        ABBREVIATION_TO_FREQUENCY.put("bid", 2);
        
        ABBREVIATION_TO_FREQUENCY.put("TID", 3);
        ABBREVIATION_TO_FREQUENCY.put("tid", 3);
        
        ABBREVIATION_TO_FREQUENCY.put("QID", 4);
        ABBREVIATION_TO_FREQUENCY.put("qid", 4);
        
        ABBREVIATION_TO_FREQUENCY.put("HS", 1); // At bedtime - once daily
        ABBREVIATION_TO_FREQUENCY.put("hs", 1);
        
        // PRN is variable, so no fixed frequency
        
        // * Frequency text mapping (for display/scheduling)
        ABBREVIATION_TO_FREQUENCY_TEXT.put("OD", "once a day");
        ABBREVIATION_TO_FREQUENCY_TEXT.put("od", "once a day");
        ABBREVIATION_TO_FREQUENCY_TEXT.put("QD", "once a day");
        ABBREVIATION_TO_FREQUENCY_TEXT.put("qd", "once a day");
        
        ABBREVIATION_TO_FREQUENCY_TEXT.put("BD", "twice a day");
        ABBREVIATION_TO_FREQUENCY_TEXT.put("bd", "twice a day");
        ABBREVIATION_TO_FREQUENCY_TEXT.put("BID", "twice a day");
        ABBREVIATION_TO_FREQUENCY_TEXT.put("bid", "twice a day");
        
        ABBREVIATION_TO_FREQUENCY_TEXT.put("TID", "thrice a day");
        ABBREVIATION_TO_FREQUENCY_TEXT.put("tid", "thrice a day");
        
        ABBREVIATION_TO_FREQUENCY_TEXT.put("QID", "four times a day");
        ABBREVIATION_TO_FREQUENCY_TEXT.put("qid", "four times a day");
        
        ABBREVIATION_TO_FREQUENCY_TEXT.put("HS", "at bedtime");
        ABBREVIATION_TO_FREQUENCY_TEXT.put("hs", "at bedtime");
        
        ABBREVIATION_TO_FREQUENCY_TEXT.put("PRN", "as needed");
        ABBREVIATION_TO_FREQUENCY_TEXT.put("prn", "as needed");
        
        // * Frequency abbreviations set (for quick lookup)
        FREQUENCY_ABBREVIATIONS.addAll(Arrays.asList(
            "OD", "od", "o.d", "o.d.", "QD", "qd", "q.d", "q.d.",
            "BD", "bd", "b.d", "b.d.", "BID", "bid", "b.i.d", "b.i.d.",
            "TID", "tid", "t.i.d", "t.i.d.",
            "QID", "qid", "q.i.d", "q.i.d.",
            "HS", "hs", "h.s", "h.s."
        ));
    }
    
    /**
     * Expand a medical abbreviation to its full meaning.
     * 
     * @param abbrev The abbreviation to expand (case-insensitive)
     * @return The full meaning of the abbreviation, or the original string if not found
     */
    public static String expandAbbreviation(String abbrev) {
        if (abbrev == null || abbrev.trim().isEmpty()) {
            return abbrev;
        }
        
        String trimmed = abbrev.trim();
        String meaning = ABBREVIATION_TO_MEANING.get(trimmed);
        
        if (meaning != null) {
            return meaning;
        }
        
        // Try case-insensitive lookup
        for (Map.Entry<String, String> entry : ABBREVIATION_TO_MEANING.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(trimmed)) {
                return entry.getValue();
            }
        }
        
        return abbrev; // Return original if not found
    }
    
    /**
     * Get the frequency (times per day) for a given abbreviation.
     * 
     * @param abbrev The abbreviation
     * @return The frequency count (1-4), or -1 if not a frequency abbreviation or variable (PRN)
     */
    public static int extractFrequencyFromAbbreviation(String abbrev) {
        if (abbrev == null || abbrev.trim().isEmpty()) {
            return -1;
        }
        
        String trimmed = abbrev.trim();
        Integer frequency = ABBREVIATION_TO_FREQUENCY.get(trimmed);
        
        if (frequency != null) {
            return frequency;
        }
        
        // Try case-insensitive lookup
        for (Map.Entry<String, Integer> entry : ABBREVIATION_TO_FREQUENCY.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(trimmed)) {
                return entry.getValue();
            }
        }
        
        return -1; // Not found or variable (PRN)
    }
    
    /**
     * Get the frequency text representation for scheduling/display.
     * 
     * @param abbrev The abbreviation
     * @return The frequency text (e.g., "once a day", "twice a day"), or null if not found
     */
    public static String getFrequencyText(String abbrev) {
        if (abbrev == null || abbrev.trim().isEmpty()) {
            return null;
        }
        
        String trimmed = abbrev.trim();
        String frequencyText = ABBREVIATION_TO_FREQUENCY_TEXT.get(trimmed);
        
        if (frequencyText != null) {
            return frequencyText;
        }
        
        // Try case-insensitive lookup
        for (Map.Entry<String, String> entry : ABBREVIATION_TO_FREQUENCY_TEXT.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(trimmed)) {
                return entry.getValue();
            }
        }
        
        return null;
    }
    
    /**
     * Check if the given string is a frequency abbreviation.
     * 
     * @param abbrev The abbreviation to check
     * @return true if it's a frequency abbreviation (OD, BD, BID, TID, QID, QD, HS), false otherwise
     */
    public static boolean isFrequencyAbbreviation(String abbrev) {
        if (abbrev == null || abbrev.trim().isEmpty()) {
            return false;
        }
        
        String trimmed = abbrev.trim();
        
        // Direct lookup
        if (FREQUENCY_ABBREVIATIONS.contains(trimmed)) {
            return true;
        }
        
        // Case-insensitive lookup
        for (String freqAbbrev : FREQUENCY_ABBREVIATIONS) {
            if (freqAbbrev.equalsIgnoreCase(trimmed)) {
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * Check if a text string contains any medical abbreviation.
     * 
     * @param text The text to check
     * @return true if the text contains any medical abbreviation, false otherwise
     */
    public static boolean containsAbbreviation(String text) {
        if (text == null || text.trim().isEmpty()) {
            return false;
        }
        
        String lowerText = text.toLowerCase();
        
        // Check for all abbreviations (case-insensitive)
        for (String abbrev : ABBREVIATION_TO_MEANING.keySet()) {
            // Use word boundary to avoid partial matches
            Pattern pattern = Pattern.compile("\\b" + Pattern.quote(abbrev.toLowerCase()) + "\\b", Pattern.CASE_INSENSITIVE);
            if (pattern.matcher(text).find()) {
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * Extract the first medical abbreviation found in the text.
     * 
     * @param text The text to search
     * @return The first abbreviation found, or null if none found
     */
    public static String extractFirstAbbreviation(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        
        // Check for all abbreviations (case-insensitive, word boundary)
        for (String abbrev : ABBREVIATION_TO_MEANING.keySet()) {
            Pattern pattern = Pattern.compile("\\b" + Pattern.quote(abbrev) + "\\b", Pattern.CASE_INSENSITIVE);
            if (pattern.matcher(text).find()) {
                return abbrev;
            }
        }
        
        return null;
    }
    
    /**
     * Get a regex pattern that matches all medical abbreviations.
     * Useful for building regex patterns in other classes.
     * 
     * @return A regex pattern string matching all abbreviations
     */
    public static String getAllAbbreviationsRegex() {
        StringBuilder pattern = new StringBuilder("\\b(");
        boolean first = true;
        
        Set<String> uniqueAbbrevs = new HashSet<>();
        for (String abbrev : ABBREVIATION_TO_MEANING.keySet()) {
            // Normalize to lowercase for unique set
            String normalized = abbrev.toLowerCase().replaceAll("\\.", "\\\\.");
            if (!uniqueAbbrevs.contains(normalized)) {
                uniqueAbbrevs.add(normalized);
                if (!first) {
                    pattern.append("|");
                }
                pattern.append(Pattern.quote(abbrev));
                first = false;
            }
        }
        
        pattern.append(")\\b");
        return pattern.toString();
    }
    
    /**
     * Get all abbreviation variants for regex patterns.
     * Returns a list suitable for building regex alternations.
     * 
     * @return Set of all abbreviation strings (with dots escaped)
     */
    public static Set<String> getAllAbbreviationsForRegex() {
        Set<String> regexSafe = new HashSet<>();
        for (String abbrev : ABBREVIATION_TO_MEANING.keySet()) {
            // Escape dots for regex
            regexSafe.add(abbrev.replace(".", "\\."));
        }
        return regexSafe;
    }
}

