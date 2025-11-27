package com.example.med_sample;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import com.example.med_sample.utils.DualModelOcrHelper;
import com.example.med_sample.ml.VocabularyManager;
import com.example.med_sample.utils.OcrPostProcessor;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Test activity to demonstrate enhanced OCR functionality
 */
public class EnhancedOcrTestActivity extends AppCompatActivity {
    private static final String TAG = "EnhancedOcrTest";
    private static final int PICK_IMAGE_REQUEST = 1;

    private Button selectImageButton;
    private Button testVocabularyButton;
    private Button testPostProcessorButton;
    private TextView resultTextView;
    private TextView vocabularyStatsTextView;

    private DualModelOcrHelper dualModelOcrHelper;
    private VocabularyManager vocabularyManager;
    private OcrPostProcessor ocrPostProcessor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_enhanced_ocr_test);

        // Initialize UI
        selectImageButton = findViewById(R.id.selectImageButton);
        testVocabularyButton = findViewById(R.id.testVocabularyButton);
        testPostProcessorButton = findViewById(R.id.testPostProcessorButton);
        resultTextView = findViewById(R.id.resultTextView);
        vocabularyStatsTextView = findViewById(R.id.vocabularyStatsTextView);

        // Initialize enhanced OCR components
        try {
            vocabularyManager = VocabularyManager.getInstance(this);
            vocabularyManager.loadVocabulary();
            dualModelOcrHelper = new DualModelOcrHelper(this);
            ocrPostProcessor = new OcrPostProcessor(this);

            // Display vocabulary statistics
            displayVocabularyStats();

            Log.d(TAG, "Enhanced OCR components initialized successfully");
        } catch (Exception e) {
            Log.e(TAG, "Error initializing enhanced OCR components", e);
            Toast.makeText(this, "Error initializing enhanced OCR: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }

        // Set up button click listeners
        selectImageButton.setOnClickListener(v -> selectImage());
        testVocabularyButton.setOnClickListener(v -> testVocabulary());
        testPostProcessorButton.setOnClickListener(v -> testPostProcessor());
    }

    private void selectImage() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        startActivityForResult(intent, PICK_IMAGE_REQUEST);
    }

    private void testVocabulary() {
        if (vocabularyManager == null) {
            Toast.makeText(this, "Vocabulary manager not initialized", Toast.LENGTH_SHORT).show();
            return;
        }

        StringBuilder result = new StringBuilder();
        result.append("=== VOCABULARY TEST ===\n\n");

        // Test medical word detection
        String[] testWords = {"Amoxicillin", "Pain", "Fever", "Tablet", "Aspirin", "unknown", "test"};
        result.append("Medical word detection:\n");
        for (String word : testWords) {
            boolean isMedical = vocabularyManager.isMedicalWord(word);
            result.append(word).append(": ").append(isMedical ? "YES" : "NO").append("\n");
        }

        // Test similar word finding
        result.append("\nSimilar word finding:\n");
        String[] similarTestWords = {"amox", "pane", "fevar", "tabl"};
        for (String word : similarTestWords) {
            String similar = vocabularyManager.findSimilarMedicalWord(word);
            result.append(word).append(" -> ").append(similar != null ? similar : "NO MATCH").append("\n");
        }

        // Test prefix matching
        result.append("\nPrefix matching (for 'Am'):\n");
        List<String> prefixMatches = vocabularyManager.getMedicalWordsWithPrefix("Am");
        for (String match : prefixMatches) {
            result.append("- ").append(match).append("\n");
        }

        resultTextView.setText(result.toString());
    }

    private void testPostProcessor() {
        if (ocrPostProcessor == null) {
            Toast.makeText(this, "Post-processor not initialized", Toast.LENGTH_SHORT).show();
            return;
        }

        StringBuilder result = new StringBuilder();
        result.append("=== POST-PROCESSOR TEST ===\n\n");

        // Test OCR error correction
        String[] testTexts = {
            "Amoxicillin 500mg twice daily",
            "Pain 1ablet as needed",
            "Fever 5yrup 3 times",
            "Aspirin 8efore breakfast",
            "Metformin 1wice daily"
        };

        result.append("OCR error correction:\n");
        for (String text : testTexts) {
            String corrected = ocrPostProcessor.postProcessOcrResult(text);
            result.append("Original: ").append(text).append("\n");
            result.append("Corrected: ").append(corrected).append("\n");
            result.append("---\n");
        }

        // Test medical term detection
        result.append("\nMedical term detection:\n");
        String testText = "Take Amoxicillin 500mg twice daily for pain and fever";
        List<String> medicalTerms = ocrPostProcessor.getMedicalTermsInText(testText);
        result.append("Text: ").append(testText).append("\n");
        result.append("Medical terms: ").append(medicalTerms.toString()).append("\n");

        // Test confidence calculation
        double confidence = ocrPostProcessor.calculateConfidence(testText, testText);
        result.append("Confidence: ").append(String.format("%.2f", confidence)).append("\n");

        resultTextView.setText(result.toString());
    }

    private void displayVocabularyStats() {
        if (vocabularyManager == null) {
            vocabularyStatsTextView.setText("Vocabulary not loaded");
            return;
        }

        Map<String, Object> stats = vocabularyManager.getMetadata();
        StringBuilder statsText = new StringBuilder();
        statsText.append("=== VOCABULARY STATISTICS ===\n");
        statsText.append("Total samples: ").append(stats.get("total_samples")).append("\n");
        statsText.append("User corrections: ").append(stats.get("user_corrections")).append("\n");
        statsText.append("Hugging Face samples: ").append(stats.get("huggingface_samples")).append("\n");

        Map<String, Object> vocabSize = (Map<String, Object>) stats.get("vocabulary_size");
        if (vocabSize != null) {
            statsText.append("Characters: ").append(vocabSize.get("characters")).append("\n");
            statsText.append("Words: ").append(vocabSize.get("words")).append("\n");
            statsText.append("Unique labels: ").append(vocabSize.get("unique_labels")).append("\n");
        }

        vocabularyStatsTextView.setText(statsText.toString());
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == PICK_IMAGE_REQUEST && resultCode == RESULT_OK && data != null) {
            Uri imageUri = data.getData();
            if (imageUri != null) {
                try {
                    Bitmap bitmap = MediaStore.Images.Media.getBitmap(getContentResolver(), imageUri);
                    processImageWithEnhancedOcr(bitmap);
                } catch (IOException e) {
                    Log.e(TAG, "Error loading image", e);
                    Toast.makeText(this, "Error loading image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    private void processImageWithEnhancedOcr(Bitmap bitmap) {
        if (dualModelOcrHelper == null) {
            Toast.makeText(this, "Enhanced OCR not initialized", Toast.LENGTH_SHORT).show();
            return;
        }

        resultTextView.setText("Processing image with enhanced OCR...");

        dualModelOcrHelper.performOcr(bitmap, new DualModelOcrHelper.OcrCallback() {
            @Override
            public void onSuccess(DualModelOcrHelper.OcrResult result) {
                runOnUiThread(() -> {
                    StringBuilder resultText = new StringBuilder();
                    resultText.append("=== ENHANCED OCR RESULT ===\n\n");
                    resultText.append("Raw OCR: ").append(result.text).append("\n");
                    resultText.append("Confidence: ").append(String.format("%.2f", result.confidence)).append("\n\n");

                    // Post-process the result
                    if (ocrPostProcessor != null) {
                        String processedText = ocrPostProcessor.postProcessOcrResult(result.text);
                        resultText.append("Post-processed: ").append(processedText).append("\n\n");

                        // Show medical terms found
                        List<String> medicalTerms = ocrPostProcessor.getMedicalTermsInText(processedText);
                        resultText.append("Medical terms found: ").append(medicalTerms.toString()).append("\n");

                        // Show suggestions for non-medical words
                        String[] words = processedText.split("\\s+");
                        resultText.append("\nSuggestions for non-medical words:\n");
                        for (String word : words) {
                            if (!vocabularyManager.isMedicalWord(word)) {
                                List<String> suggestions = ocrPostProcessor.suggestCorrections(word);
                                if (!suggestions.isEmpty()) {
                                    resultText.append(word).append(" -> ").append(suggestions.get(0)).append("\n");
                                }
                            }
                        }
                    }

                    resultTextView.setText(resultText.toString());
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    Log.e(TAG, "Enhanced OCR error: " + error);
                    resultTextView.setText("Error: " + error);
                    Toast.makeText(EnhancedOcrTestActivity.this,
                        "Enhanced OCR error: " + error, Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (dualModelOcrHelper != null) {
            // Clean up dual model OCR helper if needed
        }
    }
}
