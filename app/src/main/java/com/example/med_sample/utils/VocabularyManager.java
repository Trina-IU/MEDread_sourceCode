package com.example.med_sample.utils;

import android.content.Context;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * VocabularyManager loads and manages the android_vocabulary.json file
 * for enhanced OCR processing with medical prescription terms.
 */
public class VocabularyManager {
    private static final String TAG = "VocabularyManager";
    private static final String VOCABULARY_FILE = "android_vocabulary.json";

    private static VocabularyManager instance;
    private final Context context;

    // Vocabulary data
    private List<String> characters;
    private Map<String, Integer> charToIdx;
    private Map<Integer, String> idxToChar;
    private List<String> words;
    private Map<String, Integer> wordToIdx;
    private Map<Integer, String> idxToWord;
    private List<String> commonLabels;
    private List<String> allLabels;
    private Map<String, Object> metadata;

    private boolean isLoaded = false;

    private VocabularyManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public static synchronized VocabularyManager getInstance(Context context) {
        if (instance == null) {
            instance = new VocabularyManager(context);
        }
        return instance;
    }

    /**
     * Loads the vocabulary from the assets file
     */
    public boolean loadVocabulary() {
        if (isLoaded) {
            return true;
        }

        try {
            Log.d(TAG, "Loading vocabulary from assets: " + VOCABULARY_FILE);

            // Read the JSON file from assets
            String jsonString;
            try {
                jsonString = loadJsonFromAssets(VOCABULARY_FILE);
            } catch (IOException ioEx) {
                Log.e(TAG, "Vocabulary asset not found or unreadable: " + VOCABULARY_FILE, ioEx);
                initEmptyStructures();
                // Mark as loaded (empty) to avoid repeated failing loads on main paths
                isLoaded = true;
                return false;
            }

            if (jsonString == null || jsonString.trim().isEmpty()) {
                Log.e(TAG, "Vocabulary asset is empty: " + VOCABULARY_FILE);
                initEmptyStructures();
                isLoaded = true;
                return false;
            }

            JSONObject jsonObject = new JSONObject(jsonString);

            // Load characters
            JSONArray charsArray = jsonObject.optJSONArray("characters");
            characters = new ArrayList<>();
            charToIdx = new HashMap<>();
            idxToChar = new HashMap<>();
            if (charsArray != null) {
                for (int i = 0; i < charsArray.length(); i++) {
                    String character = charsArray.optString(i, "");
                    characters.add(character);
                    charToIdx.put(character, i);
                    idxToChar.put(i, character);
                }
            }

            // Load words
            JSONArray wordsArray = jsonObject.optJSONArray("words");
            words = new ArrayList<>();
            wordToIdx = new HashMap<>();
            idxToWord = new HashMap<>();

            if (wordsArray != null) {
                for (int i = 0; i < wordsArray.length(); i++) {
                    String word = wordsArray.optString(i, "");
                    words.add(word);
                    wordToIdx.put(word, i);
                    idxToWord.put(i, word);
                }
            }

            // Load common labels
            JSONArray commonLabelsArray = jsonObject.optJSONArray("common_labels");
            commonLabels = new ArrayList<>();
            if (commonLabelsArray != null) {
                for (int i = 0; i < commonLabelsArray.length(); i++) {
                    commonLabels.add(commonLabelsArray.optString(i, ""));
                }
            }

            // Load all labels
            JSONArray allLabelsArray = jsonObject.optJSONArray("all_labels");
            allLabels = new ArrayList<>();
            if (allLabelsArray != null) {
                for (int i = 0; i < allLabelsArray.length(); i++) {
                    allLabels.add(allLabelsArray.optString(i, ""));
                }
            }

            // Load metadata
            JSONObject metadataObj = jsonObject.optJSONObject("metadata");
            metadata = new HashMap<>();
            if (metadataObj != null) {
                metadata.put("total_samples", metadataObj.optInt("total_samples", 0));
                metadata.put("user_corrections", metadataObj.optInt("user_corrections", 0));
                metadata.put("huggingface_samples", metadataObj.optInt("huggingface_samples", 0));
            }

            isLoaded = true;
            Log.d(TAG, "Vocabulary loaded successfully. Characters: " + characters.size() +
                      ", Words: " + words.size() + ", Common labels: " + commonLabels.size());

            return true;

        } catch (Exception e) {
            Log.e(TAG, "Error loading vocabulary", e);
            initEmptyStructures();
            isLoaded = true;
            return false;
        }
    }

    /**
     * Initialize empty structures to avoid NPEs when vocabulary is missing.
     */
    private void initEmptyStructures() {
        characters = new ArrayList<>();
        charToIdx = new HashMap<>();
        idxToChar = new HashMap<>();
        words = new ArrayList<>();
        wordToIdx = new HashMap<>();
        idxToWord = new HashMap<>();
        commonLabels = new ArrayList<>();
        allLabels = new ArrayList<>();
        metadata = new HashMap<>();
    }

    /**
     * Loads JSON string from assets
     */
    private String loadJsonFromAssets(String fileName) throws IOException {
        InputStream inputStream = context.getAssets().open(fileName);
        int size = inputStream.available();
        byte[] buffer = new byte[size];
        inputStream.read(buffer);
        inputStream.close();
        return new String(buffer, StandardCharsets.UTF_8);
    }

    /**
     * Checks if a word is in the medical vocabulary (case-insensitive)
     */
    public boolean isMedicalWord(String word) {
        ensureReady();

        String lowerWord = word.toLowerCase();

        // Check words array (case-insensitive)
        for (String vocabWord : words) {
            if (vocabWord.toLowerCase().equals(lowerWord)) {
                return true;
            }
        }

        // Check common labels (case-insensitive)
        for (String label : commonLabels) {
            if (label.toLowerCase().equals(lowerWord)) {
                return true;
            }
        }

        // Check all labels (case-insensitive)
        for (String label : allLabels) {
            if (label.toLowerCase().equals(lowerWord)) {
                return true;
            }
        }

        return false;
    }

    /**
     * Finds the most similar medical word to the given word
     */
    public String findSimilarMedicalWord(String inputWord) {
        ensureReady();

        String lowerInput = inputWord.toLowerCase();

        // Exact match
        if (words.contains(lowerInput)) {
            return words.get(words.indexOf(lowerInput));
        }

        // Check common labels
        for (String label : commonLabels) {
            if (label.toLowerCase().equals(lowerInput)) {
                return label;
            }
        }

        // Check all labels
        for (String label : allLabels) {
            if (label.toLowerCase().equals(lowerInput)) {
                return label;
            }
        }

        // Fuzzy matching - find words with high similarity
        String bestMatch = null;
        double bestSimilarity = 0.0;

        for (String word : words) {
            double similarity = calculateSimilarity(lowerInput, word.toLowerCase());
            if (similarity > bestSimilarity && similarity > 0.7) {
                bestSimilarity = similarity;
                bestMatch = word;
            }
        }

        return bestMatch;
    }

    /**
     * Calculates similarity between two strings using Levenshtein distance
     */
    private double calculateSimilarity(String s1, String s2) {
        int distance = levenshteinDistance(s1, s2);
        int maxLength = Math.max(s1.length(), s2.length());
        return maxLength == 0 ? 1.0 : (1.0 - (double) distance / maxLength);
    }

    /**
     * Calculates Levenshtein distance between two strings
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
                if (s1.charAt(i - 1) == s2.charAt(j - 1)) {
                    dp[i][j] = dp[i - 1][j - 1];
                } else {
                    dp[i][j] = 1 + Math.min(dp[i - 1][j - 1],
                                          Math.min(dp[i - 1][j], dp[i][j - 1]));
                }
            }
        }

        return dp[s1.length()][s2.length()];
    }

    /**
     * Gets all medical words that start with the given prefix
     */
    public List<String> getMedicalWordsWithPrefix(String prefix) {
        ensureReady();

        List<String> matches = new ArrayList<>();
        String lowerPrefix = prefix.toLowerCase();

        for (String word : words) {
            if (word.toLowerCase().startsWith(lowerPrefix)) {
                matches.add(word);
            }
        }

        return matches;
    }

    /**
     * Gets all common medical labels
     */
    public List<String> getCommonLabels() {
        ensureReady();
        return new ArrayList<>(commonLabels);
    }

    /**
     * Gets all medical words
     */
    public List<String> getAllWords() {
        ensureReady();
        return new ArrayList<>(words);
    }

    /**
     * Gets character vocabulary
     */
    public List<String> getCharacters() {
        ensureReady();
        return new ArrayList<>(characters);
    }

    /**
     * Gets character to index mapping
     */
    public Map<String, Integer> getCharToIdx() {
        ensureReady();
        return new HashMap<>(charToIdx);
    }

    /**
     * Gets index to character mapping
     */
    public Map<Integer, String> getIdxToChar() {
        ensureReady();
        return new HashMap<>(idxToChar);
    }

    /**
     * Gets vocabulary metadata
     */
    public Map<String, Object> getMetadata() {
        ensureReady();
        return new HashMap<>(metadata);
    }

    /**
     * Ensure that vocabulary data structures are loaded and non-null.
     */
    private synchronized void ensureReady() {
        if (!isLoaded) {
            loadVocabulary();
        }

        // If any structure is still null, initialize empties to avoid NPEs
        if (characters == null || charToIdx == null || idxToChar == null ||
            words == null || wordToIdx == null || idxToWord == null ||
            commonLabels == null || allLabels == null || metadata == null) {
            initEmptyStructures();
            isLoaded = true;
        }
    }

    /**
     * Checks if vocabulary is loaded
     */
    public boolean isVocabularyLoaded() {
        return isLoaded;
    }

    /**
     * Reloads vocabulary (useful for testing)
     */
    public void reloadVocabulary() {
        isLoaded = false;
        loadVocabulary();
    }
}
