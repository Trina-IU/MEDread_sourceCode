    package com.prescription.dashboard.activities;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;

import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.example.med_sample.R;
import com.prescription.dashboard.utils.OcrHelper;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public class ManualOcrTeachingActivity extends AppCompatActivity {
    private static final String TAG = "ManualOcrTeaching";

    // UI Components
    private ImageButton backButton;
    private ImageView prescriptionImageView;
    private Button uploadImageButton;
    private Button captureImageButton;
    private Button processImageButton;
    private Button clearButton;
    private Button submitCorrectionButton;
    // private Button uploadTrainingDataButton; // Button not in layout
    private CardView ocrResultsCard;
    private TextView originalOcrText;
    private TextInputEditText correctedTextInput;
    private TextView todayContributionsText;
    private TextView totalSamplesText;
    private ProgressBar trainingProgressBar;
    private TextView progressText;

    // Data
    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private Uri selectedImageUri;
    private String extractedText = "";
    private int todayContributions = 0;
    private int totalSamples = 0;

    // Activity Result Launchers
    private ActivityResultLauncher<Intent> imagePickerLauncher;
    private ActivityResultLauncher<Intent> cameraLauncher;
    private ActivityResultLauncher<Intent> trainingDataLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manual_ocr_teaching);

        initializeViews();
        initializeFirebase();
        setupActivityResultLaunchers();
        setupClickListeners();
        loadTrainingStats();
    }

    private void initializeViews() {
        backButton = findViewById(R.id.backButton);
        prescriptionImageView = findViewById(R.id.prescriptionImageView);
        uploadImageButton = findViewById(R.id.uploadImageButton);
        captureImageButton = findViewById(R.id.captureImageButton);
        processImageButton = findViewById(R.id.processImageButton);
        clearButton = findViewById(R.id.clearButton);
        submitCorrectionButton = findViewById(R.id.submitCorrectionButton);
        // uploadTrainingDataButton = findViewById(R.id.uploadTrainingDataButton); // Button not in layout
        ocrResultsCard = findViewById(R.id.ocrResultsCard);
        originalOcrText = findViewById(R.id.originalOcrText);
        correctedTextInput = findViewById(R.id.correctedTextInput);
        todayContributionsText = findViewById(R.id.todayContributionsText);
        totalSamplesText = findViewById(R.id.totalSamplesText);
        trainingProgressBar = findViewById(R.id.trainingProgressBar);
        progressText = findViewById(R.id.progressText);
    }

    private void initializeFirebase() {
        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();
    }

    private void setupActivityResultLaunchers() {
        imagePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    selectedImageUri = result.getData().getData();
                    if (selectedImageUri != null) {
                        displaySelectedImage();
                        processImageButton.setEnabled(true);
                    }
                }
            });

        cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Bundle extras = result.getData().getExtras();
                    Bitmap imageBitmap = (Bitmap) extras.get("data");
                    if (imageBitmap != null) {
                        prescriptionImageView.setImageBitmap(imageBitmap);
                        prescriptionImageView.setVisibility(View.VISIBLE);
                        captureImageButton.setText("PHOTO CAPTURED");
                        processImageButton.setEnabled(true);

                        // Convert bitmap to URI for processing
                        selectedImageUri = getImageUriFromBitmap(imageBitmap);
                    }
                }
            });

        trainingDataLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri fileUri = result.getData().getData();
                    if (fileUri != null) {
                        uploadTrainingDataFile(fileUri);
                    }
                }
            });
    }

    private void setupClickListeners() {
        backButton.setOnClickListener(v -> finish());

        uploadImageButton.setOnClickListener(v -> selectImage());

        captureImageButton.setOnClickListener(v -> captureImage());

        processImageButton.setOnClickListener(v -> processImageWithOcr());

        clearButton.setOnClickListener(v -> clearForm());

        submitCorrectionButton.setOnClickListener(v -> submitTrainingData());

        // uploadTrainingDataButton.setOnClickListener(v -> selectTrainingDataFile()); // Button not in layout
    }

    private void selectImage() {
        Intent intent = new Intent(Intent.ACTION_PICK);
        intent.setType("image/*");
        imagePickerLauncher.launch(intent);
    }

    private void displaySelectedImage() {
        try {
            Bitmap bitmap = MediaStore.Images.Media.getBitmap(getContentResolver(), selectedImageUri);
            prescriptionImageView.setImageBitmap(bitmap);
            prescriptionImageView.setVisibility(View.VISIBLE);

            uploadImageButton.setText("IMAGE SELECTED");
        } catch (IOException e) {
            Log.e(TAG, "Error loading image", e);
            Toast.makeText(this, "Error loading image", Toast.LENGTH_SHORT).show();
        }
    }

    private void processImageWithOcr() {
        if (selectedImageUri == null) {
            Toast.makeText(this, "Please select an image first", Toast.LENGTH_SHORT).show();
            return;
        }

        processImageButton.setEnabled(false);
        processImageButton.setText("Processing...");

        try {
            Bitmap bitmap = MediaStore.Images.Media.getBitmap(getContentResolver(), selectedImageUri);

            // Use OCR helper to extract text
            OcrHelper.extractTextFromImage(bitmap, new OcrHelper.OcrCallback() {
                @Override
                public void onSuccess(String text) {
                    runOnUiThread(() -> {
                        extractedText = text;
                        originalOcrText.setText(text);
                        correctedTextInput.setText(text);
                        ocrResultsCard.setVisibility(View.VISIBLE);

                        processImageButton.setEnabled(true);
                        processImageButton.setText("EXTRACT TEXT");

                        Toast.makeText(ManualOcrTeachingActivity.this,
                            "OCR processing complete", Toast.LENGTH_SHORT).show();
                    });
                }

                @Override
                public void onError(String error) {
                    runOnUiThread(() -> {
                        processImageButton.setEnabled(true);
                        processImageButton.setText("EXTRACT TEXT");
                        Toast.makeText(ManualOcrTeachingActivity.this,
                            "OCR Error: " + error, Toast.LENGTH_SHORT).show();
                        Log.e(TAG, "OCR Error: " + error);
                    });
                }
            });

        } catch (IOException e) {
            Log.e(TAG, "Error processing image", e);
            Toast.makeText(this, "Error processing image", Toast.LENGTH_SHORT).show();
            processImageButton.setEnabled(true);
            processImageButton.setText("EXTRACT TEXT");
        }
    }

    private void clearForm() {
        prescriptionImageView.setVisibility(View.GONE);
        ocrResultsCard.setVisibility(View.GONE);
        uploadImageButton.setText("SELECT IMAGE");
        processImageButton.setEnabled(false);
        selectedImageUri = null;
        extractedText = "";
        originalOcrText.setText("");
        correctedTextInput.setText("");
    }

    private void submitTrainingData() {
        String correctedText = correctedTextInput.getText().toString().trim();

        if (TextUtils.isEmpty(correctedText)) {
            Toast.makeText(this, "Please enter the corrected text", Toast.LENGTH_SHORT).show();
            return;
        }

        if (selectedImageUri == null || TextUtils.isEmpty(extractedText)) {
            Toast.makeText(this, "Please process an image first", Toast.LENGTH_SHORT).show();
            return;
        }

        submitCorrectionButton.setEnabled(false);
        submitCorrectionButton.setText("⏳ Submitting...");

        // Create training data entry
        Map<String, Object> trainingData = new HashMap<>();
        trainingData.put("originalText", extractedText);
        trainingData.put("correctedText", correctedText);
        trainingData.put("imageUri", selectedImageUri.toString());
        trainingData.put("adminId", auth.getCurrentUser().getUid());
        trainingData.put("timestamp", System.currentTimeMillis());
        trainingData.put("status", "pending_review");

        // Submit to Firestore
        db.collection("ocr_training_data")
            .add(trainingData)
            .addOnSuccessListener(documentReference -> {
                runOnUiThread(() -> {
                    Toast.makeText(this, "✓ Training data submitted successfully!",
                        Toast.LENGTH_LONG).show();

                    // Update stats
                    todayContributions++;
                    totalSamples++;
                    updateStatsDisplay();

                    // Reset form
                    clearForm();

                    submitCorrectionButton.setEnabled(true);
                    submitCorrectionButton.setText("SUBMIT DATA");
                });
            })
            .addOnFailureListener(e -> {
                runOnUiThread(() -> {
                    Toast.makeText(this, "Error submitting training data: " + e.getMessage(),
                        Toast.LENGTH_SHORT).show();
                    Log.e(TAG, "Error submitting training data", e);

                    submitCorrectionButton.setEnabled(true);
                    submitCorrectionButton.setText("SUBMIT DATA");
                });
            });
    }

    private void loadTrainingStats() {
        String adminId = auth.getCurrentUser().getUid();

        // Load today's contributions
        long todayStart = getTodayStartTimestamp();
        db.collection("ocr_training_data")
            .whereEqualTo("adminId", adminId)
            .whereGreaterThanOrEqualTo("timestamp", todayStart)
            .get()
            .addOnSuccessListener(querySnapshot -> {
                todayContributions = querySnapshot.size();
                updateStatsDisplay();
            })
            .addOnFailureListener(e -> Log.e(TAG, "Error loading today's contributions", e));

        // Load total samples
        db.collection("ocr_training_data")
            .get()
            .addOnSuccessListener(querySnapshot -> {
                totalSamples = querySnapshot.size();
                updateStatsDisplay();
            })
            .addOnFailureListener(e -> Log.e(TAG, "Error loading total samples", e));
    }

    private void updateStatsDisplay() {
        todayContributionsText.setText(String.valueOf(todayContributions));
        totalSamplesText.setText(String.valueOf(totalSamples));

        // Calculate progress (example: need 100 samples for next update)
        int targetSamples = 100;
        int progress = Math.min(100, (totalSamples * 100) / targetSamples);
        trainingProgressBar.setProgress(progress);
        progressText.setText(progress + "% complete towards next model update");
    }

    private long getTodayStartTimestamp() {
        // Get timestamp for start of today (midnight)
        long now = System.currentTimeMillis();
        long dayInMillis = 24 * 60 * 60 * 1000;
        return now - (now % dayInMillis);
    }

    private void captureImage() {
        Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (takePictureIntent.resolveActivity(getPackageManager()) != null) {
            cameraLauncher.launch(takePictureIntent);
        } else {
            Toast.makeText(this, "Camera not available", Toast.LENGTH_SHORT).show();
        }
    }

    private Uri getImageUriFromBitmap(Bitmap bitmap) {
        // Convert bitmap to URI - simplified version
        // In production, you'd save to file and return file URI
        try {
            String path = MediaStore.Images.Media.insertImage(getContentResolver(), bitmap, "TempImage", null);
            return Uri.parse(path);
        } catch (Exception e) {
            Log.e(TAG, "Error creating URI from bitmap", e);
            return null;
        }
    }

    private void selectTrainingDataFile() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*"); // Accept any file type
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/csv", "application/json", "text/plain"});
        trainingDataLauncher.launch(intent);
    }

    private void uploadTrainingDataFile(Uri fileUri) {
        Toast.makeText(this, "Processing training data file...", Toast.LENGTH_SHORT).show();

        try {
            // Read file content
            java.io.InputStream inputStream = getContentResolver().openInputStream(fileUri);
            java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(inputStream));

            StringBuilder fileContent = new StringBuilder();
            String line;
            final int[] lineCount = {0};
            while ((line = reader.readLine()) != null && lineCount[0] < 1000) { // Limit lines for safety
                fileContent.append(line).append("\n");
                lineCount[0]++;
            }
            reader.close();

            // Store training data in Firestore
            Map<String, Object> trainingData = new HashMap<>();
            trainingData.put("adminId", auth.getCurrentUser().getUid());
            trainingData.put("timestamp", new com.google.firebase.Timestamp(new java.util.Date()));
            trainingData.put("dataType", "bulk_upload");
            trainingData.put("fileContent", fileContent.toString());
            trainingData.put("lineCount", lineCount[0]);
            trainingData.put("filename", getFileName(fileUri));

            db.collection("ai_training_uploads")
                .add(trainingData)
                .addOnSuccessListener(documentReference -> {
                    Toast.makeText(this, "Training data uploaded successfully! " + lineCount[0] + " lines processed.", Toast.LENGTH_LONG).show();
                    loadTrainingStats(); // Refresh stats
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error uploading training data", e);
                    Toast.makeText(this, "Error uploading training data: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });

        } catch (Exception e) {
            Log.e(TAG, "Error processing training data file", e);
            Toast.makeText(this, "Error processing file: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String getFileName(Uri uri) {
        String result = null;
        if (uri.getScheme().equals("content")) {
            android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null);
            try {
                if (cursor != null && cursor.moveToFirst()) {
                    int columnIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (columnIndex != -1) {
                        result = cursor.getString(columnIndex);
                    }
                }
            } finally {
                if (cursor != null) cursor.close();
            }
        }
        if (result == null) {
            result = uri.getPath();
            int cut = result.lastIndexOf('/');
            if (cut != -1) {
                result = result.substring(cut + 1);
            }
        }
        return result;
    }
}
