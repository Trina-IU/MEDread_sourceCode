package com.example.med_sample.activities;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.med_sample.R;
import com.example.med_sample.utils.DualModelOcrHelper;
import com.google.firebase.firestore.FirebaseFirestore;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * ML Training Activity for collecting OCR corrections
 */
public class MLTrainingActivity extends AppCompatActivity {
    
    private static final String TAG = "MLTrainingActivity";
    private static final int PICK_IMAGE_REQUEST = 1001;
    
    // UI Components
    private ImageView imagePreview;
    private Button selectImageButton;
    private Button runOcrButton;
    private Button submitCorrectionButton;
    private EditText originalTextEdit;
    private EditText correctedTextEdit;
    private SeekBar confidenceSeekBar;
    private TextView confidenceText;
    private ProgressBar processingProgress;
    
    // Data
    private Bitmap selectedImage;
    private String currentOcrResult;
    private DualModelOcrHelper dualModelOcrHelper;
    private FirebaseFirestore db;
    
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ml_training);
        
        // Initialize Firebase
        db = FirebaseFirestore.getInstance();
        
        // Initialize OCR helper
        dualModelOcrHelper = new DualModelOcrHelper(this);
        
        // Initialize views
        initializeViews();
        setupClickListeners();
    }
    
    private void initializeViews() {
        imagePreview = findViewById(R.id.imagePreview);
        selectImageButton = findViewById(R.id.selectImageButton);
        runOcrButton = findViewById(R.id.runOcrButton);
        submitCorrectionButton = findViewById(R.id.submitCorrectionButton);
        originalTextEdit = findViewById(R.id.originalTextEdit);
        correctedTextEdit = findViewById(R.id.correctedTextEdit);
        confidenceSeekBar = findViewById(R.id.confidenceSeekBar);
        confidenceText = findViewById(R.id.confidenceLabel);
        processingProgress = findViewById(R.id.processingProgress);
        
        // Setup confidence seekbar
        confidenceSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                confidenceText.setText("Confidence: " + progress + "%");
            }
            
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}
            
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        
        // Set initial confidence
        confidenceSeekBar.setProgress(80);
        confidenceText.setText("Confidence: 80%");
    }
    
    private void setupClickListeners() {
        selectImageButton.setOnClickListener(v -> selectImage());
        runOcrButton.setOnClickListener(v -> runOcr());
        submitCorrectionButton.setOnClickListener(v -> submitCorrection());
    }
    
    private void selectImage() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        startActivityForResult(intent, PICK_IMAGE_REQUEST);
    }
    
    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        
        if (requestCode == PICK_IMAGE_REQUEST && resultCode == RESULT_OK && data != null) {
            Uri imageUri = data.getData();
            if (imageUri != null) {
                try {
                    selectedImage = MediaStore.Images.Media.getBitmap(getContentResolver(), imageUri);
                    imagePreview.setImageBitmap(selectedImage);
                    imagePreview.setVisibility(View.VISIBLE);
                    runOcrButton.setEnabled(true);
                } catch (IOException e) {
                    Log.e(TAG, "Error loading image", e);
                    Toast.makeText(this, "Error loading image", Toast.LENGTH_SHORT).show();
                }
            }
        }
    }
    
    private void runOcr() {
        if (selectedImage == null) {
            Toast.makeText(this, "Please select an image first", Toast.LENGTH_SHORT).show();
            return;
        }
        
        if (dualModelOcrHelper == null) {
            Toast.makeText(this, "OCR helper not available", Toast.LENGTH_SHORT).show();
            return;
        }
        
        processingProgress.setVisibility(View.VISIBLE);
        runOcrButton.setEnabled(false);
        
        dualModelOcrHelper.performOcr(selectedImage, new DualModelOcrHelper.OcrCallback() {
            @Override
            public void onSuccess(DualModelOcrHelper.OcrResult result) {
                runOnUiThread(() -> {
                    currentOcrResult = result.text;
                    originalTextEdit.setText(result.text);
                    correctedTextEdit.setText(result.text);
                    processingProgress.setVisibility(View.GONE);
                    runOcrButton.setEnabled(true);
                    submitCorrectionButton.setEnabled(true);
                    Toast.makeText(MLTrainingActivity.this, "OCR completed", Toast.LENGTH_SHORT).show();
                });
            }
            
            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    processingProgress.setVisibility(View.GONE);
                    runOcrButton.setEnabled(true);
                    Toast.makeText(MLTrainingActivity.this, "OCR failed: " + error, Toast.LENGTH_LONG).show();
                });
            }
        });
    }
    
    private void submitCorrection() {
        String originalText = originalTextEdit.getText().toString().trim();
        String correctedText = correctedTextEdit.getText().toString().trim();
        int confidence = confidenceSeekBar.getProgress();
        
        if (originalText.isEmpty()) {
            Toast.makeText(this, "Please enter original text", Toast.LENGTH_SHORT).show();
            return;
        }
        
        if (correctedText.isEmpty()) {
            Toast.makeText(this, "Please enter corrected text", Toast.LENGTH_SHORT).show();
            return;
        }
        
        processingProgress.setVisibility(View.VISIBLE);
        submitCorrectionButton.setEnabled(false);
        
        // Save correction to Firebase
        Map<String, Object> payload = new HashMap<>();
        payload.put("original", originalText);
        payload.put("corrected", correctedText);
        payload.put("confidence", confidence);
        payload.put("timestamp", System.currentTimeMillis());
        payload.put("device", android.os.Build.BRAND + " " + android.os.Build.MODEL);
        
        db.collection("ocr_corrections_pending")
            .add(payload)
            .addOnSuccessListener(documentReference -> {
                runOnUiThread(() -> {
                    processingProgress.setVisibility(View.GONE);
                    submitCorrectionButton.setEnabled(true);
                    Toast.makeText(this, "Correction saved successfully", Toast.LENGTH_LONG).show();
                    clearForm();
                });
            })
            .addOnFailureListener(e -> {
                runOnUiThread(() -> {
                    processingProgress.setVisibility(View.GONE);
                    submitCorrectionButton.setEnabled(true);
                    Toast.makeText(this, "Failed to save correction: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            });
    }
    
    private void clearForm() {
        currentOcrResult = null;
        imagePreview.setVisibility(View.GONE);
        originalTextEdit.setText("");
        correctedTextEdit.setText("");
        confidenceSeekBar.setProgress(80);
        runOcrButton.setEnabled(false);
        submitCorrectionButton.setEnabled(false);
    }
    
    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (dualModelOcrHelper != null) {
            // Clean up dual model OCR helper if needed
        }
    }
}