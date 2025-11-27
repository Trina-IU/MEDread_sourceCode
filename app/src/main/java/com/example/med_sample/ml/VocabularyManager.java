package com.example.med_sample.ml;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.regex.Pattern;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

/**
 * Intelligent Vocabulary Manager for Medical Text Recognition
 *
 * Features:
 * - Medical terminology database
 * - Context-aware spelling corrections
 * - Adaptive vocabulary expansion
 * - Fuzzy matching for handwriting variations
 * - Frequency-based word prioritization
 */
public class VocabularyManager {
    private static final String TAG = "VocabularyManager";

    private static final String MEDICAL_VOCAB_FILE = "medical_vocabulary.json";
    private static final String ANDROID_VOCAB_FILE = "android_vocabulary.json";
    private static final String LEARNED_VOCAB_FILE = "learned_vocabulary.json";

    // Edit distance threshold for fuzzy matching
    private static final int MAX_EDIT_DISTANCE = 2;
    private static final double MIN_SIMILARITY_SCORE = 0.6;

    // * Singleton pattern to ensure shared instance across app
    private static volatile VocabularyManager INSTANCE;
    public static VocabularyManager getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (VocabularyManager.class) {
                if (INSTANCE == null) {
                    INSTANCE = new VocabularyManager(context.getApplicationContext());
                }
            }
        }
        return INSTANCE;
    }

    private final Context context;

    // Vocabulary databases
    private final Set<String> medicalTerms;
    private final Set<String> commonWords;
    private final Map<String, String> learnedCorrections;
    private final Map<String, Integer> wordFrequency;
    private final Map<String, Set<String>> similarWords;

    // Medical patterns
    private final Map<String, Pattern> medicalPatterns;

    private VocabularyManager(Context context) {
        this.context = context.getApplicationContext();
        this.medicalTerms = new HashSet<>();
        this.commonWords = new HashSet<>();
        this.learnedCorrections = new HashMap<>();
        this.wordFrequency = new HashMap<>();
        this.similarWords = new HashMap<>();
        this.medicalPatterns = new HashMap<>();

        initialize();
    }

    private void initialize() {
        try {
            loadMedicalVocabulary();
            loadAndroidVocabulary();
            loadLearnedVocabulary();
            loadPhilippineMedications();
            buildMedicalPatterns();
            buildSimilarityMaps();

            Log.d(TAG, String.format("Vocabulary loaded: %d medical terms, %d common words, %d learned corrections",
                medicalTerms.size(), commonWords.size(), learnedCorrections.size()));

            // * Load corrections from Firebase (for cross-device sync)
            loadCorrectionsFromFirebase();

        } catch (Exception e) {
            Log.e(TAG, "Error initializing vocabulary", e);
        }
    }

    private void loadMedicalVocabulary() throws IOException {
        loadVocabularyFromAsset(MEDICAL_VOCAB_FILE, medicalTerms);
    }

    private void loadAndroidVocabulary() throws IOException {
        loadVocabularyFromAsset(ANDROID_VOCAB_FILE, commonWords);
    }

    private void loadVocabularyFromAsset(String filename, Set<String> targetSet) throws IOException {
        try (InputStream is = context.getAssets().open(filename)) {
            byte[] buffer = new byte[is.available()];
            is.read(buffer);
            String json = new String(buffer);

            JSONObject obj = new JSONObject(json);
            if (obj.has("words")) {
                JSONArray wordsArray = obj.getJSONArray("words");
                for (int i = 0; i < wordsArray.length(); i++) {
                    String word = wordsArray.getString(i).toLowerCase().trim();
                    if (!word.isEmpty()) {
                        targetSet.add(word);
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed to load " + filename + ": " + e.getMessage());
        }
    }

    private void loadLearnedVocabulary() {
        try {
            File learnedFile = new File(context.getFilesDir(), LEARNED_VOCAB_FILE);
            if (!learnedFile.exists()) {
                Log.d(TAG, "No learned vocabulary file found at: " + learnedFile.getAbsolutePath());
                return;
            }

            Log.d(TAG, "Loading learned vocabulary from: " + learnedFile.getAbsolutePath());

            try (FileInputStream fis = new FileInputStream(learnedFile)) {
                byte[] buffer = new byte[(int) learnedFile.length()];
                fis.read(buffer);
                String json = new String(buffer);

                JSONObject obj = new JSONObject(json);
                int correctionsLoaded = 0;
                int frequencyLoaded = 0;

                if (obj.has("corrections")) {
                    JSONObject corrections = obj.getJSONObject("corrections");
                    Iterator<String> keys = corrections.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        String value = corrections.getString(key);
                        learnedCorrections.put(key, value);
                        correctionsLoaded++;
                    }
                }

                if (obj.has("frequency")) {
                    JSONObject frequency = obj.getJSONObject("frequency");
                    Iterator<String> keys = frequency.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        int value = frequency.getInt(key);
                        wordFrequency.put(key, value);
                        frequencyLoaded++;
                    }
                }

                Log.d(TAG, "Loaded learned vocabulary: " + correctionsLoaded + " corrections, " + frequencyLoaded + " frequency entries");
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed to load learned vocabulary: " + e.getMessage());
        }
    }

    /**
     * Load Philippine medications from database
     */
    private void loadPhilippineMedications() {
        try {
            // Import PhilippineMedicationDatabase
            Class<?> dbClass = Class.forName("com.example.med_sample.data.PhilippineMedicationDatabase");
            Object dbInstance = dbClass.getMethod("getInstance", Context.class).invoke(null, context);
            
            // Get all medications
            Object medications = dbClass.getMethod("getAllWords").invoke(dbInstance);
            if (medications instanceof List) {
                @SuppressWarnings("unchecked")
                List<String> medList = (List<String>) medications;
                
                synchronized (medicalTerms) {
                    for (String medication : medList) {
                        medicalTerms.add(medication.toLowerCase());
                    }
                }
                
                Log.d(TAG, "Loaded " + medList.size() + " Philippine medications");
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed to load Philippine medications: " + e.getMessage());
        }
    }

    private void buildMedicalPatterns() {
        // Common medical abbreviations and patterns
        medicalPatterns.put("mg", Pattern.compile("\\b(mg|mgs?)\\b", Pattern.CASE_INSENSITIVE));
        medicalPatterns.put("ml", Pattern.compile("\\b(ml|mls?)\\b", Pattern.CASE_INSENSITIVE));
        medicalPatterns.put("tablet", Pattern.compile("\\b(tab|tabs|tablet[s]?)\\b", Pattern.CASE_INSENSITIVE));
        medicalPatterns.put("capsule", Pattern.compile("\\b(cap|caps|capsule[s]?)\\b", Pattern.CASE_INSENSITIVE));
        // * Include all frequency abbreviations: OD, BD, BID, TID, QID, QD, HS, PRN
        // * Note: For complete abbreviation mappings, see MedicalAbbreviations utility class
        medicalPatterns.put("twice", Pattern.compile("\\b(bid|b\\.?i\\.?d\\.?|bd|b\\.?d\\.?|twice)\\b", Pattern.CASE_INSENSITIVE));
        medicalPatterns.put("three times", Pattern.compile("\\b(tid|t\\.?i\\.?d\\.?|three times)\\b", Pattern.CASE_INSENSITIVE));
        medicalPatterns.put("four times", Pattern.compile("\\b(qid|q\\.?i\\.?d\\.?|four times)\\b", Pattern.CASE_INSENSITIVE));
        medicalPatterns.put("daily", Pattern.compile("\\b(od|o\\.?d\\.?|qd|q\\.?d\\.?|daily|once daily)\\b", Pattern.CASE_INSENSITIVE));
        medicalPatterns.put("bedtime", Pattern.compile("\\b(hs|h\\.?s\\.?|bedtime|at bedtime)\\b", Pattern.CASE_INSENSITIVE));
        medicalPatterns.put("as needed", Pattern.compile("\\b(prn|p\\.?r\\.?n\\.?|as needed)\\b", Pattern.CASE_INSENSITIVE));
    }

    private void buildSimilarityMaps() {
        // Build similarity maps for common OCR errors
        for (String word : medicalTerms) {
            Set<String> similar = findSimilarWords(word);
            if (!similar.isEmpty()) {
                similarWords.put(word, similar);
            }
        }
    }

    /**
     * Apply vocabulary-based corrections to text
     */
    public String applyVocabularyCorrections(String text) {
        if (text == null || text.trim().isEmpty()) {
            return text;
        }

        String corrected = text;

        // 1. Apply learned corrections first
        corrected = applyLearnedCorrections(corrected);

        // 2. Apply medical pattern corrections
        corrected = applyMedicalPatterns(corrected);

        // 3. Apply fuzzy matching for individual words
        corrected = applyFuzzyCorrections(corrected);

        return corrected;
    }

    private String applyLearnedCorrections(String text) {
        if (learnedCorrections.isEmpty()) {
            Log.d(TAG, "No learned corrections available (total: 0)");
            return text;
        }

        Log.d(TAG, "Applying learned corrections to text: '" + text + "' (total corrections available: " + learnedCorrections.size() + ")");

    String[] tokens = text.split("(\\n|\\r|\\s)+");
        StringBuilder rebuilt = new StringBuilder();
        boolean first = true;
        List<String> applied = new ArrayList<>();

        for (String token : tokens) {
            if (!first) rebuilt.append(" ");
            first = false;

            // Capture leading and trailing punctuation
            String leading = token.replaceAll("(^[\\\\p{Punct}]+).*", "$1");
            if (!leading.equals(token)) {
                token = token.substring(leading.length());
            } else {
                leading = "";
            }
            String trailing = token.replaceAll(".*?([\\\\p{Punct}]+)$", "$1");
            if (!trailing.equals(token)) {
                token = token.substring(0, token.length() - trailing.length());
            } else {
                trailing = "";
            }

            String coreLower = token.toLowerCase();
            String learned = learnedCorrections.get(coreLower);
            if (learned != null && !learned.isEmpty()) {
                String preserved = preserveCase(token, learned);
                rebuilt.append(leading).append(preserved).append(trailing);
                applied.add(token + "->" + preserved);
                Log.d(TAG, "Applied correction: '" + token + "' → '" + preserved + "' (from learned: '" + coreLower + "' → '" + learned + "')");
            } else {
                rebuilt.append(leading).append(token).append(trailing);
                Log.v(TAG, "No correction found for token: '" + token + "' (core: '" + coreLower + "')");
            }
        }

        String result = rebuilt.toString();
        if (!applied.isEmpty()) {
            Log.d(TAG, "Applied " + applied.size() + " learned corrections: " + applied);
            Log.d(TAG, "Final corrected text: '" + result + "'");
        } else {
            Log.d(TAG, "No corrections applied to text: '" + text + "'");
        }
        return result;
    }

    private String applyMedicalPatterns(String text) {
        String result = text;

        for (Map.Entry<String, Pattern> entry : medicalPatterns.entrySet()) {
            String replacement = entry.getKey();
            Pattern pattern = entry.getValue();
            result = pattern.matcher(result).replaceAll(replacement);
        }

        return result;
    }

    private String applyFuzzyCorrections(String text) {
        String[] words = text.split("\\s+");
        StringBuilder result = new StringBuilder();

        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            String cleanWord = word.replaceAll("[^a-zA-Z0-9]", "").toLowerCase();

            if (cleanWord.isEmpty()) {
                result.append(word);
            } else {
                String correctedWord = findBestMatch(cleanWord);
                if (correctedWord != null && !correctedWord.equals(cleanWord)) {
                    // Preserve original case and punctuation
                    String finalWord = preserveCase(word, correctedWord);
                    result.append(finalWord);
                } else {
                    result.append(word);
                }
            }

            if (i < words.length - 1) {
                result.append(" ");
            }
        }

        return result.toString();
    }

    private String findBestMatch(String word) {
        if (word.length() < 3) return null; // Skip very short words

        String bestMatch = null;
        double bestScore = 0.0;

        // Check medical terms first with pediatric prioritization
        for (String term : medicalTerms) {
            double similarity = calculateSimilarity(word, term);
            
            // Apply pediatric priority boost
            double priorityBoost = isPediatricMedication(term) ? 1.5 : 1.0;
            double adjustedScore = similarity * priorityBoost;
            
            if (adjustedScore > bestScore && similarity >= MIN_SIMILARITY_SCORE) {
                bestScore = adjustedScore;
                bestMatch = term;
            }
        }

        // Check common words if no good medical match
        if (bestScore < 0.8) {
            for (String commonWord : commonWords) {
                if (commonWord.length() >= word.length() - 1 && commonWord.length() <= word.length() + 1) {
                    double similarity = calculateSimilarity(word, commonWord);
                    if (similarity > bestScore && similarity >= MIN_SIMILARITY_SCORE) {
                        bestScore = similarity;
                        bestMatch = commonWord;
                    }
                }
            }
        }

        return bestMatch;
    }
    
    /**
     * Check if medication is pediatric (simplified check)
     */
    private boolean isPediatricMedication(String term) {
        // Common pediatric medication patterns
        String[] pediatricPatterns = {
            "paracetamol", "ibuprofen", "amoxicillin", "cefalexin", "azithromycin",
            "cetirizine", "loratadine", "salbutamol", "ors", "multivitamin",
            "hydrocortisone", "metronidazole", "furosemide", "prednisone"
        };
        
        String lowerTerm = term.toLowerCase();
        for (String pattern : pediatricPatterns) {
            if (lowerTerm.contains(pattern)) {
                return true;
            }
        }
        
        return false;
    }

    private double calculateSimilarity(String s1, String s2) {
        if (s1.equals(s2)) return 1.0;

        int editDistance = levenshteinDistance(s1, s2);
        if (editDistance > MAX_EDIT_DISTANCE) return 0.0;

        int maxLength = Math.max(s1.length(), s2.length());
        return 1.0 - (double) editDistance / maxLength;
    }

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
                int cost = s1.charAt(i - 1) == s2.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(
                    Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                );
            }
        }

        return dp[s1.length()][s2.length()];
    }

    private String preserveCase(String original, String corrected) {
        if (original.length() == 0) return corrected;

        StringBuilder result = new StringBuilder();

        for (int i = 0; i < corrected.length(); i++) {
            char c = corrected.charAt(i);

            if (i < original.length() && Character.isUpperCase(original.charAt(i))) {
                result.append(Character.toUpperCase(c));
            } else {
                result.append(c);
            }
        }

        return result.toString();
    }

    private Set<String> findSimilarWords(String word) {
        Set<String> similar = new HashSet<>();

        // Find words with edit distance <= 1
        for (String candidate : medicalTerms) {
            if (candidate.equals(word)) continue;

            if (Math.abs(candidate.length() - word.length()) <= 1) {
                int distance = levenshteinDistance(word, candidate);
                if (distance == 1) {
                    similar.add(candidate);
                }
            }
        }

        return similar;
    }

    /**
     * Learn from user correction
     */
    public void learnFromCorrection(String original, String corrected) {
        if (original == null || corrected == null || original.trim().isEmpty() || corrected.trim().isEmpty()) {
            Log.w(TAG, "Invalid correction input - original: '" + original + "', corrected: '" + corrected + "'");
            return;
        }

        String originalClean = original.trim().toLowerCase();
        String correctedClean = corrected.trim().toLowerCase();

        if (originalClean.equals(correctedClean)) {
            Log.d(TAG, "No correction needed - original and corrected are the same: '" + originalClean + "'");
            return; // No correction needed
        }

        synchronized (learnedCorrections) {
            learnedCorrections.put(originalClean, correctedClean);
            Log.d(TAG, "Learned correction stored: '" + originalClean + "' → '" + correctedClean + "' (total corrections: " + learnedCorrections.size() + ")");
        }

        synchronized (wordFrequency) {
            int newFreq = wordFrequency.getOrDefault(correctedClean, 0) + 1;
            wordFrequency.put(correctedClean, newFreq);
            Log.d(TAG, "Updated frequency for '" + correctedClean + "' to " + newFreq);
        }

        // Add corrected word to medical terms if it looks medical
        if (isMedicalTerm(correctedClean)) {
            synchronized (medicalTerms) {
                medicalTerms.add(correctedClean);
                Log.d(TAG, "Added '" + correctedClean + "' to medical terms (total: " + medicalTerms.size() + ")");
            }
        }

        Log.d(TAG, "Successfully learned correction: '" + originalClean + "' → '" + correctedClean + "'");
    }

    /**
     * Add a new medical term to vocabulary
     */
    public void addMedicalTerm(String term) {
        if (term == null || term.trim().isEmpty()) return;

        String cleanTerm = term.trim().toLowerCase();
        synchronized (medicalTerms) {
            medicalTerms.add(cleanTerm);
        }

        synchronized (wordFrequency) {
            wordFrequency.put(cleanTerm, wordFrequency.getOrDefault(cleanTerm, 0) + 1);
        }
    }

    /**
     * Get preferred spelling for a word
     */
    public String getPreferredSpelling(String word) {
        if (word == null) return null;

        String cleanWord = word.trim().toLowerCase();

        // Check learned corrections first
        String learned = learnedCorrections.get(cleanWord);
        if (learned != null) {
            return learned;
        }

        // Find best match from vocabulary
        return findBestMatch(cleanWord);
    }

    private boolean isMedicalTerm(String word) {
        // Simple heuristics for medical terms
        return word.length() > 3 &&
               (word.endsWith("ine") || word.endsWith("ate") || word.endsWith("ide") ||
                word.endsWith("ase") || word.endsWith("tion") || word.contains("pharm") ||
                word.contains("med") || word.contains("drug"));
    }

    /**
     * Save learned vocabulary to file
     */
    public void saveToFile() throws IOException {
        JSONObject root = new JSONObject();

        try {
            // Save corrections
            JSONObject corrections = new JSONObject();
            for (Map.Entry<String, String> entry : learnedCorrections.entrySet()) {
                corrections.put(entry.getKey(), entry.getValue());
            }
            root.put("corrections", corrections);

            // Save frequency
            JSONObject frequency = new JSONObject();
            for (Map.Entry<String, Integer> entry : wordFrequency.entrySet()) {
                frequency.put(entry.getKey(), entry.getValue());
            }
            root.put("frequency", frequency);

            // Save timestamp
            root.put("lastUpdated", System.currentTimeMillis());

            // Write to file
            File learnedFile = new File(context.getFilesDir(), LEARNED_VOCAB_FILE);
            try (FileOutputStream fos = new FileOutputStream(learnedFile)) {
                fos.write(root.toString(2).getBytes());
            }

            Log.d(TAG, "Vocabulary saved to file: " + learnedFile.getAbsolutePath() + 
                  " (corrections: " + learnedCorrections.size() + 
                  ", frequency entries: " + wordFrequency.size() + ")");

        } catch (Exception e) {
            Log.e(TAG, "Failed to save vocabulary to file", e);
            throw new IOException("Failed to save vocabulary", e);
        }
    }

    /**
     * Get vocabulary size
     */
    public int getVocabularySize() {
        return medicalTerms.size() + commonWords.size();
    }

    /**
     * Get learning statistics
     */
    public VocabularyStats getStats() {
        return new VocabularyStats(
            medicalTerms.size(),
            commonWords.size(),
            learnedCorrections.size(),
            wordFrequency.size()
        );
    }

    /** Debug / inspection helpers **/
    public boolean hasLearnedCorrection(String original) {
        if (original == null) return false;
        return learnedCorrections.containsKey(original.trim().toLowerCase());
    }

    public String getLearnedCorrection(String original) {
        if (original == null) return null;
        return learnedCorrections.get(original.trim().toLowerCase());
    }

    public Map<String, String> snapshotLearnedCorrections() {
        return new HashMap<>(learnedCorrections);
    }

    /**
     * * Diagnostic method to test correction flow
     */
    public void testCorrectionFlow(String testOriginal, String testCorrected) {
        Log.d(TAG, "=== TESTING CORRECTION FLOW ===");
        Log.d(TAG, "Test input: '" + testOriginal + "' → '" + testCorrected + "'");
        
        // Test 1: Check if correction exists
        boolean hasCorrection = hasLearnedCorrection(testOriginal);
        String learnedCorrection = getLearnedCorrection(testOriginal);
        Log.d(TAG, "Test 1 - Has correction: " + hasCorrection + ", learned: '" + learnedCorrection + "'");
        
        // Test 2: Apply correction to sample text
        String testText = "Sample text with " + testOriginal + " in it";
        String correctedText = applyVocabularyCorrections(testText);
        Log.d(TAG, "Test 2 - Original text: '" + testText + "'");
        Log.d(TAG, "Test 2 - Corrected text: '" + correctedText + "'");
        Log.d(TAG, "Test 2 - Correction applied: " + !testText.equals(correctedText));
        
        // Test 3: Show all available corrections
        Log.d(TAG, "Test 3 - Total corrections available: " + learnedCorrections.size());
        for (Map.Entry<String, String> entry : learnedCorrections.entrySet()) {
            Log.d(TAG, "Test 3 - Available: '" + entry.getKey() + "' → '" + entry.getValue() + "'");
        }
        
        Log.d(TAG, "=== END CORRECTION FLOW TEST ===");
    }

    /**
     * Check if a word is a medical term
     */
    public boolean isMedicalWord(String word) {
        if (word == null || word.trim().isEmpty()) return false;
        String cleanWord = word.trim().toLowerCase();
        
        // Check if it's in medical terms set
        synchronized (medicalTerms) {
            if (medicalTerms.contains(cleanWord)) {
                return true;
            }
        }
        
        // Check if it looks like a medical term
        return isMedicalTerm(cleanWord);
    }

    /**
     * Find similar medical word using fuzzy matching
     */
    public String findSimilarMedicalWord(String word) {
        if (word == null || word.trim().isEmpty()) return null;
        String cleanWord = word.trim().toLowerCase();
        
        // First check learned corrections
        String learned = learnedCorrections.get(cleanWord);
        if (learned != null) {
            return learned;
        }
        
        // Find best match from medical terms
        return findBestMatch(cleanWord);
    }

    /**
     * Get common medical labels/terms
     */
    public List<String> getCommonLabels() {
        List<String> labels = new ArrayList<>();
        synchronized (medicalTerms) {
            labels.addAll(medicalTerms);
        }
        return labels;
    }

    /**
     * Get all words in vocabulary
     */
    public List<String> getAllWords() {
        List<String> allWords = new ArrayList<>();
        synchronized (medicalTerms) {
            allWords.addAll(medicalTerms);
        }
        synchronized (learnedCorrections) {
            allWords.addAll(learnedCorrections.keySet());
            allWords.addAll(learnedCorrections.values());
        }
        return allWords;
    }

    /**
     * Get medical words with given prefix
     */
    public List<String> getMedicalWordsWithPrefix(String prefix) {
        List<String> matches = new ArrayList<>();
        if (prefix == null || prefix.trim().isEmpty()) return matches;
        
        String cleanPrefix = prefix.trim().toLowerCase();
        synchronized (medicalTerms) {
            for (String term : medicalTerms) {
                if (term.startsWith(cleanPrefix)) {
                    matches.add(term);
                }
            }
        }
        return matches;
    }

    /**
     * Load vocabulary from file (compatibility method)
     */
    public boolean loadVocabulary() {
        try {
            loadLearnedVocabulary();
            Log.d(TAG, "Vocabulary loaded successfully");
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Failed to load vocabulary: " + e.getMessage());
            return false;
        }
    }

    /**
     * Get metadata about vocabulary (compatibility method)
     */
    public Map<String, Object> getMetadata() {
        Map<String, Object> metadata = new HashMap<>();
        synchronized (medicalTerms) {
            metadata.put("medicalTerms", medicalTerms.size());
        }
        synchronized (learnedCorrections) {
            metadata.put("learnedCorrections", learnedCorrections.size());
        }
        synchronized (wordFrequency) {
            metadata.put("wordFrequency", wordFrequency.size());
        }
        metadata.put("totalWords", getAllWords().size());
        return metadata;
    }

    /**
     * * Load learned corrections from Firebase ocr_corrections collection
     * ! This ensures all devices get the latest corrections from admin training
     */
    private void loadCorrectionsFromFirebase() {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        
        db.collection("ocr_corrections")
            .get()
            .addOnSuccessListener(querySnapshot -> {
                int loadedCount = 0;
                for (QueryDocumentSnapshot doc : querySnapshot) {
                    String originalText = doc.getString("originalText");
                    String correctedText = doc.getString("correctedText");
                    
                    if (originalText != null && correctedText != null && 
                        !originalText.isEmpty() && !correctedText.isEmpty()) {
                        
                        // Add to learned corrections map
                        learnedCorrections.put(originalText.toLowerCase(), correctedText);
                        loadedCount++;
                    }
                }
                
                Log.d(TAG, "Loaded " + loadedCount + " corrections from Firebase ocr_corrections");
                
                // Save to local file for offline access
                try {
                    saveToFile();
                } catch (Exception e) {
                    Log.e(TAG, "Failed to save Firebase corrections to file", e);
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Failed to load corrections from Firebase", e);
            });
    }

    /**
     * * Reload corrections from Firebase
     * ! Call this after admin submits ML Training to immediately apply corrections
     */
    public void reloadCorrectionsFromFirebase() {
        Log.d(TAG, "=== MANUALLY RELOADING CORRECTIONS FROM FIREBASE ===");
        loadCorrectionsFromFirebase();
    }

    public static class VocabularyStats {
        public final int medicalTerms;
        public final int commonWords;
        public final int learnedCorrections;
        public final int trackedWords;

        public VocabularyStats(int medicalTerms, int commonWords,
                             int learnedCorrections, int trackedWords) {
            this.medicalTerms = medicalTerms;
            this.commonWords = commonWords;
            this.learnedCorrections = learnedCorrections;
            this.trackedWords = trackedWords;
        }
    }
}