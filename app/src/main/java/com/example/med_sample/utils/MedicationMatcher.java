package com.example.med_sample.utils;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fuzzy matching and correction for medication names using MEDread vocabulary and Philippine medications
 * Implements Levenshtein distance matching and medical term prioritization
 */
public class MedicationMatcher {
    private static final String TAG = "MedicationMatcher";
    
    // * Matching parameters
    private static final int MAX_EDIT_DISTANCE = 2; // Maximum Levenshtein distance for fuzzy matching
    private static final float MIN_SIMILARITY = 0.7f; // Minimum similarity score
    private static final float MEDICAL_TERM_BOOST = 0.1f; // Boost for medical terms
    
    private Context context;
    private Map<String, String> medreadVocabulary;
    private Map<String, String> philippineMedications;
    private List<String> medicalTerms;
    
    public MedicationMatcher(Context context) {
        this.context = context;
        loadVocabularies();
    }
    
    /**
     * * Load vocabularies from assets
     */
    private void loadVocabularies() {
        medreadVocabulary = new HashMap<>();
        philippineMedications = new HashMap<>();
        medicalTerms = new ArrayList<>();
        
        try {
            // * Load MEDread vocabulary
            loadMedreadVocabulary();
            
            // * Load Philippine medications
            loadPhilippineMedications();
            
            Log.d(TAG, "Loaded vocabularies: " + medreadVocabulary.size() + " MEDread terms, " + 
                philippineMedications.size() + " Philippine medications");
            
        } catch (Exception e) {
            Log.e(TAG, "Error loading vocabularies", e);
        }
    }
    
    /**
     * * Load MEDread vocabulary from JSON
     */
    private void loadMedreadVocabulary() {
        try {
            InputStream is = context.getAssets().open("medread_integration/medread_vocabulary.json");
            String json = new String(is.readAllBytes());
            JSONObject jsonObject = new JSONObject(json);
            
            // * Load characters
            if (jsonObject.has("characters")) {
                JSONArray characters = jsonObject.getJSONArray("characters");
                for (int i = 0; i < characters.length(); i++) {
                    String character = characters.getString(i);
                    medreadVocabulary.put(character.toLowerCase(), character);
                }
            }
            
            // * Load medical terms
            if (jsonObject.has("medical_terms")) {
                JSONArray terms = jsonObject.getJSONArray("medical_terms");
                for (int i = 0; i < terms.length(); i++) {
                    String term = terms.getString(i);
                    medicalTerms.add(term.toLowerCase());
                    medreadVocabulary.put(term.toLowerCase(), term);
                }
            }
            
            // * Load prescription words
            if (jsonObject.has("prescription_words")) {
                JSONArray words = jsonObject.getJSONArray("prescription_words");
                for (int i = 0; i < words.length(); i++) {
                    String word = words.getString(i);
                    medreadVocabulary.put(word.toLowerCase(), word);
                }
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Error loading MEDread vocabulary", e);
        }
    }
    
    /**
     * * Load Philippine medications from JSON
     */
    private void loadPhilippineMedications() {
        try {
            InputStream is = context.getAssets().open("philippine_medications.json");
            String json = new String(is.readAllBytes());
            JSONObject jsonObject = new JSONObject(json);
            
            // * Load medications (assuming the JSON has a "medications" array)
            if (jsonObject.has("medications")) {
                JSONArray medications = jsonObject.getJSONArray("medications");
                for (int i = 0; i < medications.length(); i++) {
                    JSONObject med = medications.getJSONObject(i);
                    String name = med.getString("name");
                    philippineMedications.put(name.toLowerCase(), name);
                }
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Error loading Philippine medications", e);
        }
    }
    
    /**
     * * Match and correct a list of words
     * @param words List of words to match and correct
     * @return List of corrected words with metadata
     */
    public List<Word> matchAndCorrectWords(List<Word> words) {
        if (words == null || words.isEmpty()) {
            return new ArrayList<>();
        }
        
        Log.d(TAG, "Matching and correcting " + words.size() + " words");
        
        List<Word> correctedWords = new ArrayList<>();
        
        for (Word word : words) {
            Word correctedWord = matchAndCorrectWord(word);
            correctedWords.add(correctedWord);
        }
        
        Log.d(TAG, "Matching complete: " + correctedWords.size() + " words processed");
        return correctedWords;
    }
    
    /**
     * * Match and correct a single word
     */
    public Word matchAndCorrectWord(Word word) {
        if (word == null || word.text == null || word.text.trim().isEmpty()) {
            return word;
        }
        
        String originalText = word.text;
        String correctedText = originalText;
        String correctionMethod = "none";
        
        // * Step 1: Exact match against vocabularies
        String exactMatch = findExactMatch(originalText);
        if (exactMatch != null) {
            correctedText = exactMatch;
            correctionMethod = "exact";
        } else {
            // * Step 2: Fuzzy match
            FuzzyMatchResult fuzzyMatch = findFuzzyMatch(originalText);
            if (fuzzyMatch != null && fuzzyMatch.similarity >= MIN_SIMILARITY) {
                correctedText = fuzzyMatch.correctedText;
                correctionMethod = "fuzzy (" + String.format("%.2f", fuzzyMatch.similarity) + ")";
            }
        }
        
        // * Step 3: Pattern-based corrections
        if (correctionMethod.equals("none")) {
            String patternCorrected = applyPatternCorrections(originalText);
            if (!patternCorrected.equals(originalText)) {
                correctedText = patternCorrected;
                correctionMethod = "pattern";
            }
        }
        
        // * Create corrected word if changes were made
        if (!correctedText.equals(originalText)) {
            Word correctedWord = new Word(correctedText, word.boundingBox, word.confidence, word.source);
            correctedWord.characters = word.characters;
            correctedWord.lineNumber = word.lineNumber;
            correctedWord.markAsCorrected(originalText, correctionMethod);
            
            Log.d(TAG, "Corrected: '" + originalText + "' → '" + correctedText + "' (" + correctionMethod + ")");
            return correctedWord;
        }
        
        return word; // No correction needed
    }
    
    /**
     * * Find exact match in vocabularies
     */
    private String findExactMatch(String text) {
        String lowerText = text.toLowerCase();
        
        // * Check MEDread vocabulary first
        if (medreadVocabulary.containsKey(lowerText)) {
            return medreadVocabulary.get(lowerText);
        }
        
        // * Check Philippine medications
        if (philippineMedications.containsKey(lowerText)) {
            return philippineMedications.get(lowerText);
        }
        
        return null;
    }
    
    /**
     * * Find fuzzy match using Levenshtein distance
     */
    private FuzzyMatchResult findFuzzyMatch(String text) {
        String lowerText = text.toLowerCase();
        FuzzyMatchResult bestMatch = null;
        float bestSimilarity = 0.0f;
        
        // * Check MEDread vocabulary
        for (Map.Entry<String, String> entry : medreadVocabulary.entrySet()) {
            String vocabularyTerm = entry.getKey();
            int distance = calculateLevenshteinDistance(lowerText, vocabularyTerm);
            
            if (distance <= MAX_EDIT_DISTANCE) {
                float similarity = 1.0f - ((float) distance / Math.max(lowerText.length(), vocabularyTerm.length()));
                
                // * Boost similarity for medical terms
                if (medicalTerms.contains(vocabularyTerm)) {
                    similarity += MEDICAL_TERM_BOOST;
                }
                
                if (similarity > bestSimilarity) {
                    bestSimilarity = similarity;
                    bestMatch = new FuzzyMatchResult(entry.getValue(), similarity);
                }
            }
        }
        
        // * Check Philippine medications
        for (Map.Entry<String, String> entry : philippineMedications.entrySet()) {
            String medicationName = entry.getKey();
            int distance = calculateLevenshteinDistance(lowerText, medicationName);
            
            if (distance <= MAX_EDIT_DISTANCE) {
                float similarity = 1.0f - ((float) distance / Math.max(lowerText.length(), medicationName.length()));
                
                // * Higher boost for medication names
                similarity += MEDICAL_TERM_BOOST * 2;
                
                if (similarity > bestSimilarity) {
                    bestSimilarity = similarity;
                    bestMatch = new FuzzyMatchResult(entry.getValue(), similarity);
                }
            }
        }
        
        return bestMatch;
    }
    
    /**
     * * Apply pattern-based corrections
     */
    private String applyPatternCorrections(String text) {
        String corrected = text;
        
        // * Common OCR errors
        corrected = corrected.replace("0", "O"); // Zero to letter O
        corrected = corrected.replace("1", "l"); // One to lowercase l
        corrected = corrected.replace("5", "S"); // Five to letter S
        
        // * Medical term patterns
        if (corrected.toLowerCase().contains("parace")) {
            corrected = corrected.replaceAll("(?i)parace", "Paracetamol");
        }
        if (corrected.toLowerCase().contains("amox")) {
            corrected = corrected.replaceAll("(?i)amox", "Amoxicillin");
        }
        
        return corrected;
    }
    
    /**
     * * Calculate Levenshtein distance between two strings
     */
    private int calculateLevenshteinDistance(String s1, String s2) {
        int len1 = s1.length();
        int len2 = s2.length();
        
        int[][] dp = new int[len1 + 1][len2 + 1];
        
        for (int i = 0; i <= len1; i++) {
            dp[i][0] = i;
        }
        for (int j = 0; j <= len2; j++) {
            dp[0][j] = j;
        }
        
        for (int i = 1; i <= len1; i++) {
            for (int j = 1; j <= len2; j++) {
                if (s1.charAt(i - 1) == s2.charAt(j - 1)) {
                    dp[i][j] = dp[i - 1][j - 1];
                } else {
                    dp[i][j] = 1 + Math.min(dp[i - 1][j], Math.min(dp[i][j - 1], dp[i - 1][j - 1]));
                }
            }
        }
        
        return dp[len1][len2];
    }
    
    /**
     * * Get matching statistics
     */
    public String getMatchingStats(List<Word> words) {
        if (words == null || words.isEmpty()) {
            return "No words to analyze";
        }
        
        int totalWords = words.size();
        int correctedWords = 0;
        int exactMatches = 0;
        int fuzzyMatches = 0;
        int patternMatches = 0;
        
        for (Word word : words) {
            if (word.isCorrected) {
                correctedWords++;
                if (word.correctionMethod != null) {
                    if (word.correctionMethod.equals("exact")) {
                        exactMatches++;
                    } else if (word.correctionMethod.startsWith("fuzzy")) {
                        fuzzyMatches++;
                    } else if (word.correctionMethod.equals("pattern")) {
                        patternMatches++;
                    }
                }
            }
        }
        
        return String.format("Matching stats: %d/%d corrected (%d exact, %d fuzzy, %d pattern)", 
            correctedWords, totalWords, exactMatches, fuzzyMatches, patternMatches);
    }
    
    /**
     * * Data class for fuzzy match results
     */
    private static class FuzzyMatchResult {
        String correctedText;
        float similarity;
        
        FuzzyMatchResult(String correctedText, float similarity) {
            this.correctedText = correctedText;
            this.similarity = similarity;
        }
    }
}
