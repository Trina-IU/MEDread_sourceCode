package com.example.med_sample.ml;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;
import android.util.Pair;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.auth.FirebaseAuth;
// Use the ML package VocabularyManager (enhanced version) instead of the legacy utils one
import com.example.med_sample.ml.VocabularyManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Adaptive Learning Engine for Continuous OCR Improvement
 *
 * Features:
 * - Real-time learning from user corrections
 * - Model fine-tuning with incremental updates
 * - Confidence-based prediction weighting
 * - Vocabulary expansion from medical terms
 * - Performance tracking and accuracy metrics
 */
public class AdaptiveLearningEngine {
    private static final String TAG = "AdaptiveLearningEngine";
    private static final boolean DEBUG_LEARNING = true;

    // Shared singleton so training activity and scanning fragment see same in-memory state immediately
    private static volatile AdaptiveLearningEngine INSTANCE;
    public static AdaptiveLearningEngine getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AdaptiveLearningEngine.class) {
                if (INSTANCE == null) {
                    INSTANCE = new AdaptiveLearningEngine(context.getApplicationContext());
                }
            }
        }
        return INSTANCE;
    }

    // Collections for ML data
    private static final String ML_COLLECTION = "OCR_MachineLearning";
    private static final String CORRECTIONS_COLLECTION = "ocr_corrections";
    private static final String LEARNING_METRICS_COLLECTION = "learning_metrics";

    // Learning parameters
    private static final double LEARNING_RATE = 0.001;
    private static final double CONFIDENCE_THRESHOLD = 0.7;
    // Process every correction immediately for instant feedback
    private static final int BATCH_SIZE = 1;
    private static final int MAX_CORRECTIONS_TO_PROCESS = 100;

    private final Context context;
    private final FirebaseFirestore db;
    private final FirebaseAuth auth;
    private final ExecutorService executorService;

    // ML Models
    private String adaptiveModelVersion = "firestore_v1.0";
    private VocabularyManager vocabularyManager;
    private ConfidenceCalculator confidenceCalculator;

    // Learning data
    private final Queue<CorrectionSample> correctionBuffer;
    private final Map<String, Double> wordConfidenceMap;
    private final Map<String, Integer> wordFrequencyMap;

    public AdaptiveLearningEngine(Context context) {
        this.context = context.getApplicationContext();
        this.db = FirebaseFirestore.getInstance();
        this.auth = FirebaseAuth.getInstance();
        this.executorService = Executors.newFixedThreadPool(2);
        this.correctionBuffer = new LinkedList<>();
        this.wordConfidenceMap = new HashMap<>();
        this.wordFrequencyMap = new HashMap<>();

        initializeComponents();
        loadHistoricalCorrections();
    }

    private void initializeComponents() {
    vocabularyManager = VocabularyManager.getInstance(context);
        confidenceCalculator = new ConfidenceCalculator();

        try {
            loadAdaptiveModel();
        } catch (Exception e) {
            Log.e(TAG, "Failed to load adaptive model", e);
        }
    }

    private void loadAdaptiveModel() {
        if (DEBUG_LEARNING) {
            Log.d(TAG, "Initializing Firestore-based adaptive learning engine");
        }
        adaptiveModelVersion = "firestore_ml_v1.0";
        loadLearningPatternsFromFirestore();
    }

    private void loadLearningPatternsFromFirestore() {
        // Load common OCR correction patterns from Firestore
        db.collection("ocr_learning_patterns")
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                if (DEBUG_LEARNING) {
                    Log.d(TAG, "Loaded " + queryDocumentSnapshots.size() + " learning patterns from Firestore");
                }
            })
            .addOnFailureListener(e -> Log.w(TAG, "Could not load learning patterns", e));
    }

    /**
     * Process OCR result with adaptive learning
     */
    public CompletableFuture<EnhancedOcrResult> processWithAdaptiveLearning(Bitmap image, String rawOcrText) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                // 1. Calculate confidence for raw OCR result
                double rawConfidence = confidenceCalculator.calculateConfidence(rawOcrText, image);

                if (DEBUG_LEARNING) {
                    Log.d(TAG, "RAW OCR: " + rawOcrText);
                }

                // 2. Apply vocabulary-based corrections
                String vocabularyCorrectedText = vocabularyManager.applyVocabularyCorrections(rawOcrText);
                double vocabConfidence = confidenceCalculator.calculateConfidence(vocabularyCorrectedText, image);
                if (DEBUG_LEARNING) {
                    Log.d(TAG, "VOCAB CORRECTED: " + vocabularyCorrectedText);
                }

                // 3. Apply pattern-based ML corrections (no PyTorch needed)
                String mlCorrectedText = applyPatternBasedCorrections(vocabularyCorrectedText);
                double mlConfidence = confidenceCalculator.calculateConfidence(mlCorrectedText, image);
                if (DEBUG_LEARNING) {
                    Log.d(TAG, "PATTERN CORRECTED: " + mlCorrectedText);
                }

                // 4. Select best result based on confidence
                String finalText;
                double finalConfidence;
                String method;

                if (mlConfidence > Math.max(rawConfidence, vocabConfidence)) {
                    finalText = mlCorrectedText;
                    finalConfidence = mlConfidence;
                    method = "ML_Enhanced";
                } else if (vocabConfidence > rawConfidence) {
                    finalText = vocabularyCorrectedText;
                    finalConfidence = vocabConfidence;
                    method = "Vocabulary_Corrected";
                } else {
                    finalText = rawOcrText;
                    finalConfidence = rawConfidence;
                    method = "Raw_OCR";
                }

                // 5. Update word confidence and frequency maps
                updateWordStatistics(finalText, finalConfidence);

                // 6. Log for learning analytics
                logPrediction(rawOcrText, finalText, finalConfidence, method);
                if (DEBUG_LEARNING) {
                    Log.d(TAG, "FINAL (" + method + ") => " + finalText + " (conf=" + finalConfidence + ")");
                }

                return new EnhancedOcrResult(finalText, finalConfidence, method,
                    System.currentTimeMillis(), getModelVersion());

            } catch (Exception e) {
                Log.e(TAG, "Error in adaptive processing", e);
                return new EnhancedOcrResult(rawOcrText, 0.5, "Error_Fallback",
                    System.currentTimeMillis(), "unknown");
            }
        }, executorService);
    }

    /**
     * Apply additional pattern-based corrections beyond vocabulary substitution.
     * This is a lightweight, regex / heuristic layer replacing the earlier PyTorch sequence model.
     * Examples handled: dosage normalization (e.g., "2 x daily" -> "2x daily"), spacing fixes,
     * and simple OCR artifacts removal. Extend as needed.
     */
    private String applyPatternBasedCorrections(String text) {
        if (text == null || text.isEmpty()) return text;
        String corrected = text;
        try {
            // Normalize common dosage patterns
            corrected = corrected.replaceAll("(?i)\\b(\n|\\r)+", " ");
            corrected = corrected.replaceAll("(?i)\\b(\u00D7|x) \\b", "x"); // remove space around 'x'
            corrected = corrected.replaceAll("(?i)\\b(once daily|qd)\\b", "daily");
            corrected = corrected.replaceAll("(?i)\\b(two times|twice daily|bid)\\b", "twice daily");
            corrected = corrected.replaceAll("(?i)\\b(three times|tid)\\b", "three times");
            corrected = corrected.replaceAll("(?i)\\b(four times|qid)\\b", "four times");
            // Collapse multiple spaces
            corrected = corrected.replaceAll(" +", " ").trim();
        } catch (Exception e) {
            Log.w(TAG, "applyPatternBasedCorrections failed, returning original", e);
            return text;
        }
        return corrected;
    }

    /**
     * Learn from user correction
     */
    public CompletableFuture<Boolean> learnFromCorrection(Bitmap image, String originalText,
                                                          String correctedText, double userConfidence) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                // 1. Create correction sample
                CorrectionSample sample = new CorrectionSample(
                    image, originalText, correctedText, userConfidence, System.currentTimeMillis()
                );

                // 2. Add to correction buffer
                synchronized (correctionBuffer) {
                    correctionBuffer.offer(sample);
                    // Always process immediately for instant effect
                    processCorrectionBatch();
                }

                // 3. Update vocabulary with new medical terms
                vocabularyManager.learnFromCorrection(originalText, correctedText);

                // 4. * IMMEDIATELY save vocabulary to file to ensure persistence
                try {
                    vocabularyManager.saveToFile();
                    if (DEBUG_LEARNING) {
                        Log.d(TAG, "Vocabulary saved to file immediately after learning correction");
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Failed to save vocabulary to file", e);
                }

                // 5. Save correction to Firestore for future training
                saveCorrectionToFirestore(originalText, correctedText, userConfidence);

                // 6. Update confidence scores
                updateConfidenceFromCorrection(originalText, correctedText, userConfidence);

                if (DEBUG_LEARNING) {
                    Log.d(TAG, "Learned correction: '" + originalText + "' -> '" + correctedText + "' (saved to file)");
                }
                return true;

            } catch (Exception e) {
                Log.e(TAG, "Error learning from correction", e);
                return false;
            }
        }, executorService);
    }

    public void forceFlushLearning() {
        processCorrectionBatch();
    }

    private void processCorrectionBatch() {
        executorService.execute(() -> {
            try {
                List<CorrectionSample> batch = new ArrayList<>();
                synchronized (correctionBuffer) {
                    while (!correctionBuffer.isEmpty() && batch.size() < BATCH_SIZE) {
                        batch.add(correctionBuffer.poll());
                    }
                }

                if (batch.isEmpty()) return;
                if (DEBUG_LEARNING) {
                    Log.d(TAG, "Processing correction batch of size: " + batch.size());
                }

                // Apply incremental learning
                boolean success = applyIncrementalLearning(batch);

                if (success) {
                    // Update model metrics
                    updateLearningMetrics(batch.size());

                    // Save updated model
                    saveAdaptiveModel();
                }

            } catch (Exception e) {
                Log.e(TAG, "Error processing correction batch", e);
            }
        });
    }

    private boolean applyIncrementalLearning(List<CorrectionSample> batch) {
        try {
            // Firestore-based incremental learning (no PyTorch model required)
            if (DEBUG_LEARNING) {
                Log.d(TAG, "Processing incremental learning batch with Firestore backend");
            }

            // Apply vocabulary-based learning and pattern corrections
            for (CorrectionSample sample : batch) {
                vocabularyManager.addMedicalTerm(sample.correctedText);
                updateWordConfidenceMap(sample.originalText, sample.correctedText, sample.userConfidence);

                // Save learning pattern to Firestore
                saveLearningPatternToFirestore(sample.originalText, sample.correctedText, sample.userConfidence);
            }

            if (DEBUG_LEARNING) {
                Log.d(TAG, "Applied incremental learning to " + batch.size() + " samples using Firestore");
            }
            return true;

        } catch (Exception e) {
            Log.e(TAG, "Error in incremental learning", e);
            return false;
        }
    }

    private void saveLearningPatternToFirestore(String original, String corrected, double confidence) {
        Map<String, Object> pattern = new HashMap<>();
        pattern.put("original", original);
        pattern.put("corrected", corrected);
        pattern.put("confidence", confidence);
        pattern.put("timestamp", System.currentTimeMillis());

        db.collection("ocr_learning_patterns")
            .add(pattern)
            .addOnFailureListener(e -> Log.w(TAG, "Failed to save learning pattern", e));
    }

    // This method is replaced by applyPatternBasedCorrections in processWithAdaptiveLearning

    private String getCorrectedWord(String word) {
        // Check learned corrections from historical data
        Double confidence = wordConfidenceMap.get(word.toLowerCase());
        if (confidence != null && confidence < CONFIDENCE_THRESHOLD) {
            // Look for learned replacement
            return vocabularyManager.getPreferredSpelling(word);
        }
        return null;
    }

    private void updateWordConfidenceMap(String original, String corrected, double userConfidence) {
        synchronized (wordConfidenceMap) {
            // Lower confidence for original word
            wordConfidenceMap.put(original.toLowerCase(),
                Math.min(wordConfidenceMap.getOrDefault(original.toLowerCase(), 1.0) * 0.8, 0.9));

            // Increase confidence for corrected word
            wordConfidenceMap.put(corrected.toLowerCase(),
                Math.min(wordConfidenceMap.getOrDefault(corrected.toLowerCase(), 0.5) + 0.1, 1.0));
        }
    }

    private void updateWordStatistics(String text, double confidence) {
        String[] words = text.toLowerCase().split("\\s+");

        synchronized (wordFrequencyMap) {
            for (String word : words) {
                word = word.replaceAll("[^a-z0-9]", ""); // Clean word
                if (!word.isEmpty()) {
                    wordFrequencyMap.put(word, wordFrequencyMap.getOrDefault(word, 0) + 1);

                    // Update confidence based on frequency (more frequent = more confidence)
                    int frequency = wordFrequencyMap.get(word);
                    double adjustedConfidence = Math.min(confidence + (frequency * 0.01), 1.0);
                    wordConfidenceMap.put(word, adjustedConfidence);
                }
            }
        }
    }

    private void saveCorrectionToFirestore(String original, String corrected, double confidence) {
        if (auth.getCurrentUser() == null) return;

        Map<String, Object> correction = new HashMap<>();
        correction.put("originalText", original);
        correction.put("correctedText", corrected);
        correction.put("userConfidence", confidence);
        correction.put("userId", auth.getCurrentUser().getUid());
        correction.put("timestamp", System.currentTimeMillis());
        correction.put("modelVersion", getModelVersion());
        correction.put("learningSession", UUID.randomUUID().toString());

        db.collection(CORRECTIONS_COLLECTION)
            .add(correction)
            .addOnSuccessListener(doc -> Log.d(TAG, "Correction saved: " + doc.getId()))
            .addOnFailureListener(e -> Log.w(TAG, "Failed to save correction", e));
    }

    private void logPrediction(String raw, String final_text, double confidence, String method) {
        Map<String, Object> prediction = new HashMap<>();
        prediction.put("rawText", raw);
        prediction.put("finalText", final_text);
        prediction.put("confidence", confidence);
        prediction.put("method", method);
        prediction.put("timestamp", System.currentTimeMillis());
        prediction.put("modelVersion", getModelVersion());

        db.collection("ocr_predictions")
            .add(prediction)
            .addOnFailureListener(e -> Log.w(TAG, "Failed to log prediction", e));
    }

    private void loadHistoricalCorrections() {
        executorService.execute(() -> {
            try {
                db.collection(CORRECTIONS_COLLECTION)
                    .orderBy("timestamp")
                    .limit(MAX_CORRECTIONS_TO_PROCESS)
                    .get()
                    .addOnSuccessListener(query -> {
                        int count = 0;
                        for (QueryDocumentSnapshot doc : query) {
                            String original = doc.getString("originalText");
                            String corrected = doc.getString("correctedText");
                            Double confidence = doc.getDouble("userConfidence");

                            if (original != null && corrected != null && confidence != null) {
                                vocabularyManager.learnFromCorrection(original, corrected);
                                updateConfidenceFromCorrection(original, corrected, confidence);
                                count++;
                            }
                        }
                        if (DEBUG_LEARNING) {
                            Log.d(TAG, "Loaded " + count + " historical corrections");
                        }
                    })
                    .addOnFailureListener(e -> Log.w(TAG, "Failed to load historical corrections", e));

            } catch (Exception e) {
                Log.e(TAG, "Error loading historical corrections", e);
            }
        });
    }

    private void updateConfidenceFromCorrection(String original, String corrected, double confidence) {
        updateWordConfidenceMap(original, corrected, confidence);
    }

    private void updateLearningMetrics(int batchSize) {
        Map<String, Object> metrics = new HashMap<>();
        metrics.put("batchSize", batchSize);
        metrics.put("timestamp", System.currentTimeMillis());
        metrics.put("totalCorrections", getTotalCorrections());
        metrics.put("averageConfidence", getAverageConfidence());
        metrics.put("vocabularySize", vocabularyManager.getVocabularySize());
        metrics.put("modelVersion", getModelVersion());

        db.collection(LEARNING_METRICS_COLLECTION)
            .add(metrics)
            .addOnFailureListener(e -> Log.w(TAG, "Failed to update learning metrics", e));
    }

    private void saveAdaptiveModel() {
        // Save learning patterns to Firestore instead of PyTorch model
        try {
            vocabularyManager.saveToFile();
            saveConfidenceMap();
            saveLearningPatternsToFirestore();
            Log.d(TAG, "Adaptive learning data saved to Firestore");
        } catch (Exception e) {
            Log.e(TAG, "Failed to save adaptive learning data", e);
        }
    }

    private void saveLearningPatternsToFirestore() {
        Map<String, Object> learningData = new HashMap<>();
        learningData.put("modelVersion", adaptiveModelVersion);
        learningData.put("lastUpdated", System.currentTimeMillis());
        learningData.put("totalCorrections", getTotalCorrections());
        learningData.put("averageConfidence", getAverageConfidence());

        db.collection("ocr_learning_patterns")
            .document("global_patterns")
            .set(learningData)
            .addOnSuccessListener(aVoid -> Log.d(TAG, "Learning patterns saved to Firestore"))
            .addOnFailureListener(e -> Log.e(TAG, "Failed to save learning patterns", e));
    }

    private void saveConfidenceMap() throws IOException {
        File confidenceFile = new File(context.getFilesDir(), "word_confidence.json");

        // Convert to JSON and save
        org.json.JSONObject json = new org.json.JSONObject();
        try {
            for (Map.Entry<String, Double> entry : wordConfidenceMap.entrySet()) {
                json.put(entry.getKey(), entry.getValue());
            }

            try (FileOutputStream fos = new FileOutputStream(confidenceFile)) {
                fos.write(json.toString().getBytes());
            }
        } catch (Exception e) {
            throw new IOException("Failed to save confidence map", e);
        }
    }

    private int getTotalCorrections() {
        synchronized (correctionBuffer) {
            return correctionBuffer.size();
        }
    }

    private double getAverageConfidence() {
        synchronized (wordConfidenceMap) {
            if (wordConfidenceMap.isEmpty()) return 0.0;

            double sum = 0.0;
            for (Double confidence : wordConfidenceMap.values()) {
                sum += confidence;
            }
            return sum / wordConfidenceMap.size();
        }
    }

    private String getModelVersion() {
        return "adaptive_v1.0_" + System.currentTimeMillis();
    }

    /**
     * Get learning statistics
     */
    public LearningStatistics getLearningStatistics() {
        return new LearningStatistics(
            getTotalCorrections(),
            getAverageConfidence(),
            vocabularyManager.getVocabularySize(),
            wordConfidenceMap.size(),
            getModelVersion()
        );
    }

    public void shutdown() {
        if (executorService != null && !executorService.isShutdown()) {
            executorService.shutdown();
        }
    }

    // Data classes
    public static class EnhancedOcrResult {
        public final String text;
        public final double confidence;
        public final String method;
        public final long timestamp;
        public final String modelVersion;

        public EnhancedOcrResult(String text, double confidence, String method,
                               long timestamp, String modelVersion) {
            this.text = text;
            this.confidence = confidence;
            this.method = method;
            this.timestamp = timestamp;
            this.modelVersion = modelVersion;
        }
    }

    public static class LearningStatistics {
        public final int totalCorrections;
        public final double averageConfidence;
        public final int vocabularySize;
        public final int learnedWords;
        public final String modelVersion;

        public LearningStatistics(int totalCorrections, double averageConfidence,
                                int vocabularySize, int learnedWords, String modelVersion) {
            this.totalCorrections = totalCorrections;
            this.averageConfidence = averageConfidence;
            this.vocabularySize = vocabularySize;
            this.learnedWords = learnedWords;
            this.modelVersion = modelVersion;
        }
    }

    private static class CorrectionSample {
        final Bitmap image;
        final String originalText;
        final String correctedText;
        final double userConfidence;
        final long timestamp;

        CorrectionSample(Bitmap image, String originalText, String correctedText,
                        double userConfidence, long timestamp) {
            this.image = image;
            this.originalText = originalText;
            this.correctedText = correctedText;
            this.userConfidence = userConfidence;
            this.timestamp = timestamp;
        }
    }
}