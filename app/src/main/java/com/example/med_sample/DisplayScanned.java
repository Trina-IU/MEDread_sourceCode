package com.example.med_sample;

import com.example.med_sample.utils.MedicationTextExtractor;
import com.example.med_sample.utils.TextRecognitionHelper;
import com.example.med_sample.utils.MedicationTextProcessor;
import com.example.med_sample.ml.VocabularyManager;
import com.example.med_sample.utils.OcrPostProcessor;
import com.example.med_sample.utils.DualModelOcrHelper;
import com.example.med_sample.utils.HandwritingRecognitionPipeline;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.method.ScrollingMovementMethod;
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.Toast;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.lifecycle.Observer;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;

import com.example.med_sample.data.model.Medication;
import com.example.med_sample.data.repository.MedicationRepository;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.UploadTask;

import org.opencv.android.OpenCVLoader;
import com.google.mlkit.vision.common.InputImage;

import java.util.Calendar;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.example.med_sample.utils.TextCorrectionUtils;
import com.example.med_sample.utils.AdminUtils;
import com.example.med_sample.utils.HandwritingPostProcessor;
import com.example.med_sample.utils.ImageProcessingUtils;

import java.io.ByteArrayOutputStream;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.graphics.Color;
import java.util.Stack;
import androidx.work.OneTimeWorkRequest;
import androidx.work.Data;
import androidx.work.Constraints;
import androidx.work.NetworkType;
import android.content.DialogInterface;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.example.med_sample.OcrUploadWorker;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import android.os.Looper;

public class DisplayScanned extends AppCompatActivity {
    // * Feature flag: hard-disable PyTorch Enhanced OCR by default to avoid native crashes
    // Enhanced ML learning OCR is now PyTorch-free using ML Kit + Firestore

    private boolean isPyTorchSafe() {
        try {
            String manufacturer = android.os.Build.MANUFACTURER;
            String brand = android.os.Build.BRAND;
            String product = android.os.Build.PRODUCT;
            String fingerprint = android.os.Build.FINGERPRINT;
            String abi = android.os.Build.SUPPORTED_ABIS != null && android.os.Build.SUPPORTED_ABIS.length > 0 ? android.os.Build.SUPPORTED_ABIS[0] : "";
            boolean isEmulator = fingerprint != null && (fingerprint.contains("generic") || fingerprint.contains("emulator") || (product != null && product.contains("sdk")));
            boolean isX86 = abi.contains("x86");
            boolean isKnownRestrictiveVendor =
                    (manufacturer != null && (manufacturer.toLowerCase().contains("xiaomi") || manufacturer.toLowerCase().contains("redmi") || manufacturer.toLowerCase().contains("huawei") || manufacturer.toLowerCase().contains("honor")))
                            || (brand != null && (brand.toLowerCase().contains("xiaomi") || brand.toLowerCase().contains("redmi") || brand.toLowerCase().contains("huawei") || brand.toLowerCase().contains("honor")));

            boolean isArm64 = abi.contains("arm64");
            return isArm64 && !isEmulator && !isX86 && !isKnownRestrictiveVendor;
        } catch (Exception e) {
            return false;
        }
    }
    private static final String TAG = "DisplayScanned";
    private EditText resultTextView;
    private ImageView capturedImageView, backToDashboardButton;
    private Button processButton, retakeButton, refreshButton;
    private TextView ocrModeIndicator;
    private String extractedText;
    private Bitmap capturedImage;
    private DatabaseReference dbRef;
    private DatabaseReference historyRef;
    private String userId;
    private BroadcastReceiver textUpdateReceiver;
    private LocalBroadcastManager localBroadcastManager;
    private TextRecognitionHelper textRecognitionHelper;
    private VocabularyManager vocabularyManager;
    private OcrPostProcessor ocrPostProcessor;
    private DualModelOcrHelper dualModelOcrHelper;
    private boolean isProcessing = false;
    private boolean isUserEditing = false;
    private boolean isProgrammaticChange = false;
    private boolean isRefreshButtonPressed = false;
    private ExecutorService postProcessingExecutor;
    private FirebaseFirestore firestoreDb;
    private String rawOcrResult = "";
    private ProgressBar progressBar;

    // Undo/Redo support (simple stack-based)
    private final Stack<String> undoStack = new Stack<>();
    private final Stack<String> redoStack = new Stack<>();

    private static final String MODEL_VERSION = "v1.0";
    private String userFeedbackValue = null;

    static {
        try {
            if (!OpenCVLoader.initDebug()) {
                Log.e(TAG, "OpenCV initialization failed");
            } else {
                Log.d(TAG, "OpenCV initialization succeeded");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error during OpenCV initialization", e);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.display_scanned);

        Log.d(TAG, "Starting DisplayScanned activity");

    postProcessingExecutor = Executors.newSingleThreadExecutor();

        // Initialize LocalBroadcastManager
        localBroadcastManager = LocalBroadcastManager.getInstance(this);

        // Initialize UI elements
        resultTextView = findViewById(R.id.result_text);
        capturedImageView = findViewById(R.id.capturedImageView);
        processButton = findViewById(R.id.saveButton);
        retakeButton = findViewById(R.id.retakeButton);
        backToDashboardButton = findViewById(R.id.backToDashboardButton);
        refreshButton = findViewById(R.id.refreshButton);
        progressBar = findViewById(R.id.progressBar);
        progressBar.setVisibility(View.GONE);
        
        // * Initialize OCR mode indicator
        ocrModeIndicator = findViewById(R.id.ocrModeIndicator);
        if (ocrModeIndicator != null) {
            ocrModeIndicator.setText("📱 ML Kit Full Text"); // * Default to ML Kit mode for full prescriptions
        }

        TextView pendingUploadsIndicator = findViewById(R.id.pendingUploadsIndicator);
        if (pendingUploadsIndicator != null) {
            pendingUploadsIndicator.setVisibility(View.GONE);
            WorkManager.getInstance(this).getWorkInfosByTagLiveData("OcrUploadWorkerTag").observe(this, new Observer<List<WorkInfo>>() {
                @Override
                public void onChanged(List<WorkInfo> workInfos) {
                    boolean hasPending = false;
                    if (workInfos != null) {
                        for (WorkInfo info : workInfos) {
                            if (info.getState() == WorkInfo.State.ENQUEUED || info.getState() == WorkInfo.State.RUNNING) {
                                hasPending = true;
                                break;
                            }
                        }
                    }
                    pendingUploadsIndicator.setVisibility(hasPending ? View.VISIBLE : View.GONE);
                }
            });
        }

        // Add text change listener - track user editing and learn automatically
        resultTextView.addTextChangedListener(new TextWatcher() {
            private String beforeText = "";

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                if (!isProgrammaticChange) {
                    beforeText = s.toString();
                }
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!isProgrammaticChange) {
                    isUserEditing = true;
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (isProgrammaticChange) {
                    isProgrammaticChange = false;
                    isUserEditing = false;
                    return;
                }

                String currentText = s.toString();

                // If user made significant edits, learn from it automatically
                if (isUserEditing && !beforeText.equals(currentText) &&
                    !rawOcrResult.isEmpty() && dualModelOcrHelper != null) {

                    // Check if the edit is significant enough to learn from
                    if (shouldLearnFromEdit(rawOcrResult, currentText)) {
                        learnFromUserEdit(rawOcrResult, currentText);
                    }
                }

                // Reset editing flag after processing
                isUserEditing = false;
            }
        });

        // Initialize text recognition helper
        try {
            textRecognitionHelper = new TextRecognitionHelper(this);
            Log.d(TAG, "TextRecognitionHelper initialized successfully");
        } catch (Exception e) {
            Log.e(TAG, "Error initializing TextRecognitionHelper", e);
            Toast.makeText(this, "Error initializing text recognition: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        // Initialize enhanced OCR components
        try {
            vocabularyManager = VocabularyManager.getInstance(this);
            boolean vocabLoaded = vocabularyManager.loadVocabulary();
            if (!vocabLoaded) {
                Log.w(TAG, "Vocabulary failed to load or was empty; proceeding with limited OCR features");
            }

            // Initialize OCR components
            ocrPostProcessor = new OcrPostProcessor(this);
            dualModelOcrHelper = new DualModelOcrHelper(this);

            Log.d(TAG, "Enhanced OCR components initialized (vocabLoaded=" + vocabLoaded + ")");
        } catch (Exception e) {
            Log.e(TAG, "Error initializing enhanced OCR components", e);
            Toast.makeText(this, "Warning: Enhanced OCR features may not be available", Toast.LENGTH_SHORT).show();
            // Ensure nulls are set so other code can check
            ocrPostProcessor = null;
            dualModelOcrHelper = null;
        }

        // Enable vertical scrolling for the TextView
        resultTextView.setMovementMethod(new ScrollingMovementMethod());

        // Set up broadcast receiver for text updates
        textUpdateReceiver = new TextUpdateReceiver();
        IntentFilter filter = new IntentFilter("UPDATE_RECOGNIZED_TEXT");
        localBroadcastManager.registerReceiver(textUpdateReceiver, filter);

        // Retrieve extras from the Intent
        extractedText = getIntent().getStringExtra("text");
        String imagePath = getIntent().getStringExtra("imagePath");

    rawOcrResult = extractedText != null ? extractedText : "";

        Log.d(TAG, "Image path: " + imagePath);
        Log.d(TAG, "Initial extracted text: " + extractedText);

        backToDashboardButton.setOnClickListener(v -> {
            // ! Navigate back to dashboard instead of using onBackPressed to avoid session loss
            Intent intent = new Intent(this, Dashboard_main.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });

        // Set initial state ONCE before any processing
        if (extractedText != null && !extractedText.isEmpty()) {
            setProgrammaticText(extractedText);
        } else {
            setProgrammaticText("Processing image...");
        }

        // Load image from file path
        if (imagePath != null) {
            try {
                Log.d(TAG, "Loading image from path: " + imagePath);
                capturedImage = BitmapFactory.decodeFile(imagePath);
                if (capturedImage != null) {
                    Log.d(TAG, "Image loaded successfully. Size: " + capturedImage.getWidth() + "x" + capturedImage.getHeight());

                    // * Apply orientation correction to fix rotated images
                    Log.d(TAG, "Applying orientation correction...");
                    Log.d(TAG, "Original image size: " + capturedImage.getWidth() + "x" + capturedImage.getHeight());
                    Bitmap correctedImage = correctImageOrientation(capturedImage, imagePath);
                    if (correctedImage != capturedImage) {
                        Log.d(TAG, "Image was rotated. New size: " + correctedImage.getWidth() + "x" + correctedImage.getHeight());
                        capturedImage = correctedImage;
                    } else {
                        Log.d(TAG, "No rotation needed - image is already correctly oriented");
                    }

                    capturedImageView.setImageBitmap(capturedImage);

                    // Process the image with OCR
                    Log.d(TAG, "Processing image for OCR...");
                    
                    // * Add defensive null check and error handling
                    if (capturedImage == null) {
                        Log.e(TAG, "capturedImage is null after loading");
                        setProgrammaticText("Error: Failed to load image");
                        Toast.makeText(this, "Could not load image", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    
                    try {
                        processImage(capturedImage);
                    } catch (Exception e) {
                        Log.e(TAG, "Error calling processImage", e);
                        setProgrammaticText("Error processing image: " + e.getMessage());
                        Toast.makeText(this, "Error processing image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                } else {
                    Log.e(TAG, "Failed to load image: Bitmap is null");
                    Toast.makeText(this, "Could not load image", Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                Log.e(TAG, "Error loading image", e);
                Toast.makeText(this, "Error loading image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        } else {
            Log.e(TAG, "No image path provided");
            Toast.makeText(this, "No image available", Toast.LENGTH_SHORT).show();
        }


        // Retake: Return to the home (or scan) fragment
        retakeButton.setOnClickListener(v -> {
            Intent intent = new Intent(this, Dashboard_main.class);
            intent.putExtra("open_scan", true);
            startActivity(intent);
            finish();
        });

        // Add a refresh button to reprocess the image
        if (refreshButton != null) {
            refreshButton.setOnClickListener(v -> {
                if (isProcessing) {
                    Toast.makeText(this, "Please wait for the current operation to finish", Toast.LENGTH_SHORT).show();
                    return;
                }

                String currentText = resultTextView.getText().toString();
                Log.d(TAG, "Refresh button pressed. Current text: " + currentText);
                runDeferredPostProcessing(currentText);
            });
        }

        // Check for user authentication
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            userId = FirebaseAuth.getInstance().getCurrentUser().getUid();
        } else {
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show();
            finish();
        }

        // Firebase database references
        dbRef = FirebaseDatabase.getInstance().getReference("users").child(userId).child("medicine_schedule");
        historyRef = FirebaseDatabase.getInstance().getReference("users").child(userId).child("history");

        // Process button: Confirm and save the result to Firebase
        processButton.setOnClickListener(v -> {
            processScannedText();
        });

        firestoreDb = FirebaseFirestore.getInstance();
    }

    private void ensurePostProcessingExecutor() {
        if (postProcessingExecutor == null || postProcessingExecutor.isShutdown()) {
            postProcessingExecutor = Executors.newSingleThreadExecutor();
        }
    }

    private void setProcessingIndicator(boolean processing) {
        isProcessing = processing;
        Runnable updater = () -> {
            if (progressBar != null) {
                progressBar.setVisibility(processing ? View.VISIBLE : View.GONE);
            }
            if (refreshButton != null) {
                refreshButton.setEnabled(!processing);
            }
            if (processButton != null) {
                processButton.setEnabled(!processing);
            }
        };

        if (Looper.myLooper() == Looper.getMainLooper()) {
            updater.run();
        } else {
            runOnUiThread(updater);
        }
    }

    private void runDeferredPostProcessing(String sourceText) {
        if (sourceText == null || sourceText.trim().isEmpty()) {
            Toast.makeText(this, "No text available for post-processing", Toast.LENGTH_SHORT).show();
            return;
        }

        ensurePostProcessingExecutor();
        setProcessingIndicator(true);

        postProcessingExecutor.execute(() -> {
            String processedText = sourceText;
            try {
                Log.d(TAG, "=== REFRESH BUTTON - APPLYING VOCABULARY CORRECTIONS ===");
                Log.d(TAG, "Original text: '" + sourceText + "'");

                // Use VocabularyManager directly for learned corrections only (no aggressive fuzzy matching)
                VocabularyManager vocabManager = VocabularyManager.getInstance(DisplayScanned.this);

                // Show available corrections for debugging
                int correctionCount = vocabManager.snapshotLearnedCorrections().size();
                Log.d(TAG, "Available learned corrections: " + correctionCount);
                if (correctionCount > 0) {
                    Log.d(TAG, "Sample corrections: " + vocabManager.snapshotLearnedCorrections());
                }

                String beforeVocab = processedText;
                processedText = vocabManager.applyVocabularyCorrections(processedText);
                Log.d(TAG, "After vocabulary corrections: '" + beforeVocab + "' → '" + processedText + "'");

                // Check if any corrections were applied
                boolean correctionsApplied = !beforeVocab.equals(processedText);
                if (correctionsApplied) {
                    Log.d(TAG, "✅ Corrections applied successfully");
                } else {
                    Log.d(TAG, "⚠️ No corrections available - consider training in ML Training Activity");
                }

                // Only apply schedule text corrections (no aggressive fuzzy matching)
                String beforeSchedule = processedText;
                processedText = TextCorrectionUtils.correctScheduleText(processedText);
                Log.d(TAG, "After schedule corrections: '" + beforeSchedule + "' → '" + processedText + "'");
                
                // * Apply aggressive medication name cleaning for duplicate suffixes
                String beforeMedClean = processedText;
                processedText = cleanDuplicateMedicationSuffixes(processedText);
                Log.d(TAG, "After medication name cleaning: '" + beforeMedClean + "' → '" + processedText + "'");

                Log.d(TAG, "=== REFRESH COMPLETE: '" + sourceText + "' → '" + processedText + "' ===");
            } catch (Exception e) {
                Log.e(TAG, "Deferred post-processing failed", e);
            }

            final String finalText = processedText;
            runOnUiThread(() -> {
                setProcessingIndicator(false);
                if (finalText != null && !finalText.isEmpty()) {
                    setProgrammaticText(finalText);
                    extractedText = finalText;
                    isRefreshButtonPressed = true;
                    Toast.makeText(DisplayScanned.this,
                        "Text refreshed with enhanced corrections",
                        Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(DisplayScanned.this,
                        "No additional corrections available",
                        Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void processImage(Bitmap image) {
        if (image == null) {
            Log.e(TAG, "processImage called with null bitmap");
            setProgrammaticText("Error: Invalid image");
            isProcessing = false;
            return;
        }

        Log.d(TAG, "Processing image. Size: " + image.getWidth() + "x" + image.getHeight());
        setProgrammaticText("Processing text with CNN OCR...");
        
        // * Update UI indicator immediately to show CNN OCR is being used
        updateOcrModeIndicator("CNN OCR");

        // * Add timeout safeguard - clear loading state after 5 seconds
        android.os.Handler timeoutHandler = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable timeoutRunnable = () -> {
            if (resultTextView.getText().toString().contains("Processing text with CNN OCR")) {
                Log.w(TAG, "OCR timeout - clearing loading state");
                setProgrammaticText("OCR timeout - please try again");
                isProcessing = false;
            }
        };
        timeoutHandler.postDelayed(timeoutRunnable, 5000);

        try {
            // ! Skip text localization/cropping - it's causing issues
            // ! Use the full image for better OCR accuracy
            Bitmap processedImage = image; // Use original image instead of cropped

            Log.d(TAG, "Using full image for OCR (skipping cropping to avoid text loss)");

            // * BYPASS HYBRID PIPELINE - GO DIRECTLY TO CNN OCR
            Log.d(TAG, "=== BYPASSING HYBRID PIPELINE - GOING DIRECTLY TO CNN OCR ===");
            Log.d(TAG, "Image size for CNN OCR: " + processedImage.getWidth() + "x" + processedImage.getHeight());
            
            // Cancel timeout since we're proceeding
            timeoutHandler.removeCallbacks(timeoutRunnable);
            performBasicOcr(processedImage);
        } catch (Exception e) {
            Log.e(TAG, "Error in processImage", e);
            setProgrammaticText("Error processing image: " + e.getMessage());
            isProcessing = false;
            timeoutHandler.removeCallbacks(timeoutRunnable);
        }
    }

    private void fallbackToOptimizedOcr(Bitmap processedImage) {
        Log.d(TAG, "=== FALLING BACK TO BASIC OCR ===");
        performBasicOcr(processedImage);
    }

    private void fallbackToFixedOcr(Bitmap processedImage) {
        Log.d(TAG, "=== FALLING BACK TO BASIC OCR ===");
        performBasicOcr(processedImage);
    }

    private void performHybridOcr(Bitmap image) {
        Log.d(TAG, "=== USING HYBRID CHARACTER & WORD RECOGNITION PIPELINE ===");
        Log.d(TAG, "Image size for hybrid OCR: " + image.getWidth() + "x" + image.getHeight());

        // * Use the new handwriting recognition pipeline
        HandwritingRecognitionPipeline pipeline = new HandwritingRecognitionPipeline(this);
        pipeline.recognizePrescription(image, new HandwritingRecognitionPipeline.Callback() {
            @Override
            public void onSuccess(String text, float confidence, Map<String, Object> metadata) {
                Log.d(TAG, "Hybrid OCR success: '" + text + "' (conf: " + confidence + ")");
                runOnUiThread(() -> {
                    if (!text.trim().isEmpty()) {
                        resultTextView.setText(text);
                        extractedText = text;
                        rawOcrResult = text;
                        
                        // * Update OCR mode indicator
                        updateOcrModeIndicator("Hybrid: " + metadata.get("method"));
                        isProcessing = false;
                        
                        // * Show detailed results
                        int characterCount = (Integer) metadata.getOrDefault("characterCount", 0);
                        int wordCount = (Integer) metadata.getOrDefault("wordCount", 0);
                        int corrections = (Integer) metadata.getOrDefault("correctionsApplied", 0);
                        
                        Toast.makeText(DisplayScanned.this,
                            String.format("Hybrid OCR: %d chars, %d words, %d corrections (%.1f%% conf)", 
                                characterCount, wordCount, corrections, confidence * 100),
                            Toast.LENGTH_LONG).show();
                    } else {
                        resultTextView.setText("No text found. Try adjusting the image or lighting.");
                        isProcessing = false;
                    }
                });
            }
            
            @Override
            public void onError(String error) {
                Log.e(TAG, "Hybrid OCR error: " + error);
                runOnUiThread(() -> {
                    // * Fallback to basic OCR
                    Log.d(TAG, "Falling back to basic OCR due to hybrid error");
                    performBasicOcr(image);
                });
            }
        });
    }

    private void performBasicOcr(Bitmap image) {
        Log.d(TAG, "=== USING SIMPLE ML KIT ONLY ===");
        Log.d(TAG, "Image size: " + image.getWidth() + "x" + image.getHeight());
        
        try {
            // Use original image without heavy preprocessing
            Log.d(TAG, "Using original image without preprocessing");
            
            // Simple ML Kit OCR call
            performSimpleMlKitOcr(image);
            
        } catch (Exception e) {
            Log.e(TAG, "Exception in simple OCR", e);
            runOnUiThread(() -> {
                setProgrammaticText("Error: " + e.getMessage());
                Toast.makeText(DisplayScanned.this,
                    "Error: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
                isProcessing = false;
            });
        }
    }
    
    /**
     * Simple ML Kit OCR without heavy preprocessing
     */
    private void performSimpleMlKitOcr(Bitmap image) {
        Log.d(TAG, "Performing simple ML Kit OCR...");
        
        // Check if image needs rotation correction
        Bitmap correctedImage = correctImageRotation(image);
        if (correctedImage != null) {
            Log.d(TAG, "Applied image rotation correction");
            image = correctedImage;
        }
        
        // Use existing TextRecognitionHelper for ML Kit
        TextRecognitionHelper helper = new TextRecognitionHelper(this);
        helper.extractTextFromImage(image, new TextRecognitionHelper.OcrCallback() {
            @Override
            public void onSuccess(String recognizedText, double confidence) {
                Log.d(TAG, "Raw ML Kit result: '" + recognizedText + "' (confidence: " + confidence + ")");
                
                if (recognizedText != null && !recognizedText.trim().isEmpty()) {
                    // Remove trained model marker from display text
                    String cleanText = recognizedText.replace("[TRAINED] ", "");
                    // Apply minimal medical corrections
                    String corrected = HandwritingPostProcessor.correctMedicalText(cleanText);
                    Log.d(TAG, "After minimal corrections: '" + corrected + "'");
                    
                    // * Apply aggressive medication name cleaning for duplicate suffixes
                    corrected = cleanDuplicateMedicationSuffixes(corrected);
                    Log.d(TAG, "After medication name cleaning: '" + corrected + "'");
                    
                    // * Make final copy for use in lambda expression
                    final String finalCorrected = corrected;
                    
                    // Display result
                    runOnUiThread(() -> {
                        resultTextView.setText(finalCorrected);
                        extractedText = finalCorrected;
                        rawOcrResult = recognizedText;
                        if (recognizedText.contains("[TRAINED]")) {
                            updateOcrModeIndicator("CNN OCR");
                        } else {
                            updateOcrModeIndicator("ML Kit Fallback");
                        }
                        isProcessing = false;
                        Toast.makeText(DisplayScanned.this,
                            "OCR completed! Click PROCESS to schedule medications",
                            Toast.LENGTH_LONG).show();
                    });
                } else {
                    Log.w(TAG, "No text detected");
                    runOnUiThread(() -> {
                        setProgrammaticText("No text detected. Please retake with better lighting.");
                        Toast.makeText(DisplayScanned.this,
                            "No text detected - try retaking",
                            Toast.LENGTH_SHORT).show();
                        isProcessing = false;
                    });
                }
            }
            
            @Override
            public void onError(String error) {
                Log.e(TAG, "ML Kit OCR failed: " + error);
                runOnUiThread(() -> {
                    setProgrammaticText("OCR failed: " + error);
                    Toast.makeText(DisplayScanned.this,
                        "OCR failed: " + error,
                        Toast.LENGTH_SHORT).show();
                    isProcessing = false;
                });
            }
        });
    }
    
    /**
     * * Aggressively clean duplicate medication name suffixes from OCR text
     * Fixes patterns like "paracetamoltamol" → "paracetamol" and "amoxicillincillincillin" → "amoxicillin"
     */
    private String cleanDuplicateMedicationSuffixes(String text) {
        if (text == null || text.trim().isEmpty()) {
            return text;
        }
        
        String cleaned = text;
        
        // * Multiple passes to catch all variations
        // Pattern 1: Catch repeated "tamol" suffix after "paracetamol"
        cleaned = cleaned.replaceAll("(?i)\\bparacetamol(?:tamol)+\\b", "Paracetamol");
        // Pattern 2: Catch repeated "cillin" suffix after "amoxicillin"
        cleaned = cleaned.replaceAll("(?i)\\bamoxicillin(?:cillin)+\\b", "Amoxicillin");
        
        // * Also catch variations where the base word might be repeated
        // e.g., "paracetamoltamol" (where "tamol" is duplicated)
        cleaned = cleaned.replaceAll("(?i)\\bparacetamol(?:(?:tamol)+|(?:tamol){2,})\\b", "Paracetamol");
        cleaned = cleaned.replaceAll("(?i)\\bamoxicillin(?:(?:cillin)+|(?:cillin){2,})\\b", "Amoxicillin");
        
        // * Additional patterns for other common medications with similar issues
        cleaned = cleaned.replaceAll("(?i)\\b(acetaminophen)(?:ophen)+\\b", "Acetaminophen");
        cleaned = cleaned.replaceAll("(?i)\\b(ibuprofen)(?:profen)+\\b", "Ibuprofen");
        cleaned = cleaned.replaceAll("(?i)\\b(azithromycin)(?:mycin)+\\b", "Azithromycin");
        cleaned = cleaned.replaceAll("(?i)\\b(cefalexin)(?:lexin)+\\b", "Cefalexin");
        
        Log.d(TAG, "Medication name cleaning: '" + text + "' → '" + cleaned + "'");
        return cleaned;
    }
    
    /**
     * Correct image rotation to fix "bottom-first" reading issue
     */
    private Bitmap correctImageRotation(Bitmap image) {
        try {
            // Check if image is rotated (width > height suggests rotation)
            if (image.getWidth() > image.getHeight()) {
                Log.d(TAG, "Image appears rotated, attempting correction");
                
                // Rotate 90 degrees counter-clockwise
                Matrix matrix = new Matrix();
                matrix.postRotate(-90);
                
                Bitmap rotated = Bitmap.createBitmap(image, 0, 0, 
                    image.getWidth(), image.getHeight(), matrix, true);
                
                if (rotated != null) {
                    Log.d(TAG, "Image rotation correction applied");
                    return rotated;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error correcting image rotation", e);
        }
        
        return null;
    }
    
    /**
     * Single optimized OCR approach - no conflicting preprocessing
     */
    private void performSingleOptimizedOcr(Bitmap image) {
        Log.d(TAG, "Performing single optimized OCR...");
        
        // Use existing TextRecognitionHelper for ML Kit
        TextRecognitionHelper helper = new TextRecognitionHelper(this);
        helper.extractTextFromImage(image, new TextRecognitionHelper.OcrCallback() {
            @Override
            public void onSuccess(String recognizedText, double confidence) {
                Log.d(TAG, "Raw ML Kit result: '" + recognizedText + "' (confidence: " + confidence + ")");
                
                if (recognizedText != null && !recognizedText.trim().isEmpty()) {
                    // Remove trained model marker from display text
                    String cleanText = recognizedText.replace("[TRAINED] ", "");
                    // Apply medical corrections
                    String corrected = HandwritingPostProcessor.correctMedicalText(cleanText);
                    Log.d(TAG, "After medical corrections: '" + corrected + "'");
                    
                    // Display result
                    runOnUiThread(() -> {
                        resultTextView.setText(corrected);
                        extractedText = corrected;
                        rawOcrResult = recognizedText;
                        if (recognizedText.contains("[TRAINED]")) {
                            updateOcrModeIndicator("CNN OCR");
                        } else {
                            updateOcrModeIndicator("ML Kit Fallback");
                        }
                                isProcessing = false;
                                Toast.makeText(DisplayScanned.this,
                            "OCR completed! Click PROCESS to schedule medications",
                                    Toast.LENGTH_LONG).show();
                    });
                            } else {
                    Log.w(TAG, "No text detected");
                    runOnUiThread(() -> {
                        setProgrammaticText("No text detected. Please retake with better lighting.");
                        Toast.makeText(DisplayScanned.this,
                            "No text detected - try retaking",
                            Toast.LENGTH_SHORT).show();
                                isProcessing = false;
                        });
                }
                    }

                    @Override
                    public void onError(String error) {
                Log.e(TAG, "ML Kit OCR failed: " + error);
                        runOnUiThread(() -> {
                    setProgrammaticText("OCR failed: " + error);
                    Toast.makeText(DisplayScanned.this,
                        "OCR failed: " + error,
                        Toast.LENGTH_SHORT).show();
                    isProcessing = false;
                });
            }
        });
    }
    
    /**
     * Try multiple preprocessing approaches and combine results for better accuracy
     */
    private void tryMultiplePreprocessingApproaches(Bitmap original, Bitmap enhanced) {
        Log.d(TAG, "Trying multiple preprocessing approaches...");
        
        // Try different preprocessing versions
        Bitmap bilateral = ImageProcessingUtils.applyBilateralFilter(original);
        Bitmap clahe = ImageProcessingUtils.applyCLAHE(original);
        Bitmap sharpened = ImageProcessingUtils.sharpenImage(original);
        
        // List of all versions to try
        java.util.List<Bitmap> versions = java.util.Arrays.asList(
            original, enhanced, bilateral, clahe, sharpened
        );
        
        java.util.List<String> results = new java.util.ArrayList<>();
        final java.util.concurrent.atomic.AtomicInteger completed = new java.util.concurrent.atomic.AtomicInteger(0);
        final int totalVersions = versions.size();
        
        for (int i = 0; i < versions.size(); i++) {
            final Bitmap version = versions.get(i);
            final int versionIndex = i;
            
            if (version == null) {
                int currentCompleted = completed.incrementAndGet();
                if (currentCompleted >= totalVersions) {
                    combineOcrResults(results);
                }
                continue;
            }
            
            try {
                InputImage inputImage = InputImage.fromBitmap(version, 0);
                textRecognitionHelper.recognizeText(inputImage, new TextRecognitionHelper.TextRecognitionCallback() {
                    @Override
                    public void onSuccess(String text, double confidence) {
                        Log.d(TAG, "Version " + versionIndex + " OCR result: '" + text + "' (confidence: " + confidence + ")");
                        results.add(text);
                        int currentCompleted = completed.incrementAndGet();
                        
                        if (currentCompleted >= totalVersions) {
                            // All versions completed, combine results
                            combineOcrResults(results);
                        }
                    }

                    @Override
                    public void onError(String error) {
                        Log.w(TAG, "Version " + versionIndex + " OCR error: " + error);
                        results.add(""); // Add empty result
                        int currentCompleted = completed.incrementAndGet();
                        
                        if (currentCompleted >= totalVersions) {
                            // All versions completed, combine results
                            combineOcrResults(results);
                        }
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error processing version " + versionIndex, e);
                results.add("");
                int currentCompleted = completed.incrementAndGet();
                
                if (currentCompleted >= totalVersions) {
                    combineOcrResults(results);
                }
            }
        }
    }
    
    /**
     * Combine OCR results from multiple preprocessing approaches
     */
    private void combineOcrResults(java.util.List<String> results) {
        Log.d(TAG, "Combining OCR results from " + results.size() + " approaches");
        
        // Filter out empty results
        java.util.List<String> validResults = new java.util.ArrayList<>();
        for (String result : results) {
            if (result != null && !result.trim().isEmpty()) {
                validResults.add(result.trim());
            }
        }
        
        if (validResults.isEmpty()) {
            Log.w(TAG, "No valid OCR results found");
            runOnUiThread(() -> {
                setProgrammaticText("No text found. Try adjusting the image or lighting.");
                isProcessing = false;
                });
                return;
        }
        
        // Select the best result (longest non-empty result)
        String bestResult = selectBestResult(validResults);
        Log.d(TAG, "Selected best result: '" + bestResult + "'");
        
        // Apply medical post-processing
        String corrected = HandwritingPostProcessor.correctMedicalText(bestResult);
        Log.d(TAG, "After medical post-processing: '" + corrected + "'");
        
        // Check if result quality is good enough
        double confidence = calculateResultConfidence(corrected);
        Log.d(TAG, "Result confidence: " + confidence);
        
        if (confidence >= 0.5) {
            // Good quality result, use it
            runOnUiThread(() -> {
                resultTextView.setText(corrected);
                extractedText = corrected;
                rawOcrResult = bestResult; // Store original for learning
                updateOcrModeIndicator("Enhanced ML Kit");
                isProcessing = false;
                Toast.makeText(DisplayScanned.this,
                    "Enhanced OCR: " + validResults.size() + " approaches combined",
                    Toast.LENGTH_SHORT).show();
            });
        } else {
            // Low confidence, show result anyway (no server fallback)
            Log.d(TAG, "Low confidence (" + confidence + "), showing result anyway");
            runOnUiThread(() -> {
                resultTextView.setText(corrected);
                extractedText = corrected;
                rawOcrResult = bestResult;
                updateOcrModeIndicator("Enhanced ML Kit (Low Confidence)");
                isProcessing = false;
                Toast.makeText(DisplayScanned.this,
                    "Result may need verification (confidence: " + String.format("%.0f%%", confidence * 100) + ")",
                    Toast.LENGTH_SHORT).show();
            });
        }
    }
    
    /**
     * Select the best OCR result from multiple attempts
     */
    private String selectBestResult(java.util.List<String> results) {
        if (results.isEmpty()) return "";
        
        // Strategy: Select the longest result that contains medical terms
        String bestResult = "";
        int maxScore = 0;
        
        for (String result : results) {
            int score = calculateResultScore(result);
            if (score > maxScore) {
                maxScore = score;
                bestResult = result;
            }
        }
        
        // If no high-scoring result, return the longest
        if (maxScore == 0) {
            for (String result : results) {
                if (result.length() > bestResult.length()) {
                    bestResult = result;
                }
            }
        }
        
        return bestResult;
    }
    
    /**
     * Calculate score for OCR result based on medical terms and length
     */
    private int calculateResultScore(String result) {
        if (result == null || result.isEmpty()) return 0;
        
        int score = result.length(); // Base score on length
        
        // Bonus points for medical terms
        String lowerResult = result.toLowerCase();
        if (lowerResult.contains("paracetamol") || lowerResult.contains("parace")) score += 20;
        if (lowerResult.contains("drops") || lowerResult.contains("drps")) score += 15;
        if (lowerResult.contains("mg") || lowerResult.contains("ml")) score += 10;
        if (lowerResult.contains("hours") || lowerResult.contains("honrg")) score += 10;
        if (lowerResult.contains("tablet") || lowerResult.contains("tab")) score += 10;
        if (lowerResult.contains("daily") || lowerResult.contains("twice")) score += 10;
        
        // Bonus for dosage patterns
        if (lowerResult.matches(".*\\d+(\\.\\d+)?\\s*(ml|mg|mcg).*")) score += 15;
        
        return score;
    }
    
    /**
     * Calculate confidence score for OCR result
     */
    private double calculateResultConfidence(String text) {
        if (text == null || text.isEmpty()) return 0.0;
        
        double confidence = 0.0;
        String lowerText = text.toLowerCase();
        
        // Base confidence on text length
        confidence += Math.min(text.length() / 100.0, 0.3);
        
        // Bonus for medical terms
        if (lowerText.contains("paracetamol") || lowerText.contains("parace")) confidence += 0.2;
        if (lowerText.contains("drops") || lowerText.contains("tablet")) confidence += 0.15;
        if (lowerText.contains("mg") || lowerText.contains("ml")) confidence += 0.1;
        if (lowerText.contains("hours") || lowerText.contains("daily")) confidence += 0.1;
        
        // Bonus for dosage patterns
        if (lowerText.matches(".*\\d+(\\.\\d+)?\\s*(ml|mg|mcg).*")) confidence += 0.15;
        
        // Penalty for garbled text
        if (lowerText.matches(".*[^a-zA-Z0-9\\s.,:;()\\-].*")) confidence -= 0.1;
        
        return Math.max(0.0, Math.min(1.0, confidence));
    }
    
    /**
     * Try server TrOCR for better handwriting accuracy
     */
    private void tryServerTrOcr(Bitmap image) {
        Log.d(TAG, "Trying server TrOCR for better handwriting accuracy...");
        
        if (dualModelOcrHelper == null) {
            Log.e(TAG, "DualModelOcrHelper not available for server TrOCR");
        runOnUiThread(() -> {
                setProgrammaticText("Server OCR not available");
                isProcessing = false;
            });
            return;
        }
        
        // Use DualModelOcrHelper to perform server TrOCR
        dualModelOcrHelper.performOcr(image, new DualModelOcrHelper.OcrCallback() {
            @Override
            public void onSuccess(DualModelOcrHelper.OcrResult result) {
                Log.d(TAG, "Server TrOCR success: '" + result.text + "' (confidence: " + result.confidence + ")");
                runOnUiThread(() -> {
                    resultTextView.setText(result.text);
                    extractedText = result.text;
                    rawOcrResult = result.text;
                    updateOcrModeIndicator("Server TrOCR");
                    isProcessing = false;
            Toast.makeText(DisplayScanned.this,
                        "Server TrOCR: " + String.format("%.0f%% accuracy", result.confidence * 100),
                        Toast.LENGTH_SHORT).show();
                });
            }
            
            @Override
            public void onError(String error) {
                Log.e(TAG, "Server TrOCR failed: " + error);
                runOnUiThread(() -> {
                    setProgrammaticText("Server TrOCR failed: " + error);
            isProcessing = false;
                });
            }
        });
    }

    // Add a new method to reprocess the image
    private void reprocessImage() {
        if (capturedImage == null) {
            Log.e(TAG, "Cannot reprocess: capturedImage is null");
            Toast.makeText(this, "No image available to process", Toast.LENGTH_SHORT).show();
            return;
        }

        Log.d(TAG, "Reprocessing image. Size: " + capturedImage.getWidth() + "x" + capturedImage.getHeight());
        setProgrammaticText("Reprocessing with enhanced OCR...");

        // Reset the last recognition time to force a new recognition
        try {
            // ! Skip text localization/cropping - use full image for better accuracy
            Bitmap processedImage = capturedImage; // Use full image instead of cropped

            Log.d(TAG, "Reprocessing with full image (skipping cropping to avoid text loss)");

        // Use optimized OCR for reprocessing
        Log.d(TAG, "=== USING OPTIMIZED OCR FOR REPROCESSING ===");
        performBasicOcr(processedImage);
        } catch (Exception e) {
            Log.e(TAG, "Error in reprocessImage", e);
            resultTextView.setText("Error reprocessing image: " + e.getMessage());
        }
    }

    private void fallbackToOptimizedOcrReprocess(Bitmap processedImage) {
        Log.d(TAG, "=== FALLING BACK TO OPTIMIZED OCR ===");
        performBasicOcr(processedImage);
    }

    private void fallbackToFixedOcrReprocess(Bitmap processedImage) {
        Log.d(TAG, "=== FALLING BACK TO OPTIMIZED OCR ===");
        performBasicOcr(processedImage);
    }

    private void performBasicOcrReprocess(Bitmap image) {
        Log.d(TAG, "=== REPROCESS: prefer server OCR, fallback to ML Kit ===");
        if (dualModelOcrHelper != null) {
            try {
                dualModelOcrHelper.performOcr(image, new DualModelOcrHelper.OcrCallback() {
                    @Override
                    public void onSuccess(DualModelOcrHelper.OcrResult result) {
                        Log.d(TAG, "Server OCR reprocess success (model=" + result.modelUsed + "): '" + result.text + "'");
                        runOnUiThread(() -> {
                            if (result.text != null && !result.text.isEmpty()) {
                                resultTextView.setText("[" + result.modelUsed + "] " + result.text);
                                extractedText = result.text;
                                rawOcrResult = result.text;
                                Toast.makeText(DisplayScanned.this, "Text updated (" + result.modelUsed + ")", Toast.LENGTH_SHORT).show();
                            } else {
                                resultTextView.setText("No text found. Try adjusting the image or lighting.");
                                Toast.makeText(DisplayScanned.this, "No text found in image", Toast.LENGTH_SHORT).show();
                            }
                        });
                    }

                    @Override
                    public void onError(String error) {
                        Log.e(TAG, "Server OCR reprocess error: " + error);
                        runOnUiThread(() -> {
                            resultTextView.setText("Server OCR error: " + error);
                            Toast.makeText(DisplayScanned.this,
                                "Server OCR error: " + error,
                                Toast.LENGTH_LONG).show();
                        });
                    }
                });
                return;
            } catch (Exception e) {
                Log.e(TAG, "Exception calling server OCR for reprocess", e);
                // fall through to ML Kit fallback
            }
        }

        try {
            InputImage inputImage = InputImage.fromBitmap(image, 0);
            textRecognitionHelper.recognizeText(inputImage, new TextRecognitionHelper.TextRecognitionCallback() {
                @Override
                public void onSuccess(String text, double confidence) {
                    Log.d(TAG, "Basic OCR reprocess result: " + text);
                    runOnUiThread(() -> {
                        if (text != null && !text.isEmpty()) {
                            resultTextView.setText(text);
                            extractedText = text;
                            rawOcrResult = text;
                            Toast.makeText(DisplayScanned.this, "Text updated", Toast.LENGTH_SHORT).show();
                        } else {
                            resultTextView.setText("No text found. Try adjusting the image or lighting.");
                            Toast.makeText(DisplayScanned.this, "No text found in image", Toast.LENGTH_SHORT).show();
                        }
                    });
                }

                @Override
                public void onError(String error) {
                    Log.e(TAG, "Basic OCR reprocess error: " + error);
                    runOnUiThread(() -> {
                        resultTextView.setText("Error processing text. Please try again.");
                        Toast.makeText(DisplayScanned.this,
                            "Error processing text: " + error,
                            Toast.LENGTH_LONG).show();
                    });
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error in performBasicOcrReprocess", e);
            resultTextView.setText("Error processing image: " + e.getMessage());
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (textUpdateReceiver != null && localBroadcastManager != null) {
            localBroadcastManager.unregisterReceiver(textUpdateReceiver);
        }
        if (textRecognitionHelper != null) {
            textRecognitionHelper.close();
        }
        if (dualModelOcrHelper != null) {
            // Clean up dual model OCR helper if needed
        }
        if (postProcessingExecutor != null && !postProcessingExecutor.isShutdown()) {
            postProcessingExecutor.shutdown();
        }
    }

    private void processScannedText() {
        if (isProcessing) {
            return;
        }

        String scannedText = resultTextView.getText().toString();
        if (scannedText.isEmpty() || scannedText.equals("No text detected")) {
            Toast.makeText(this, "Please scan a prescription first", Toast.LENGTH_SHORT).show();
            return;
        }

        // Check authentication
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Please log in to process prescriptions", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        showSaveConfirmationDialog();
    }

    private void showSaveConfirmationDialog() {
        if (isProcessing) {
            return;
        }
        isProcessing = true;
        String scannedText = resultTextView.getText().toString();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show();
            isProcessing = false;
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Save Prescription")
               .setMessage("Do you want to save this prescription and schedule the medications?")
               .setPositiveButton("Yes", (dialog, which) -> {
                   try {
                       MedicationTextProcessor processor = new MedicationTextProcessor(this, user.getUid());
                       processor.processAndScheduleMedications(scannedText);
                       DatabaseReference historyRef = FirebaseDatabase.getInstance()
                               .getReference("users")
                               .child(user.getUid())
                               .child("history")
                               .push();
                       Map<String, Object> historyEntry = new HashMap<>();
                       historyEntry.put("text", scannedText);
                       historyEntry.put("timestamp", ServerValue.TIMESTAMP);
                       historyRef.setValue(historyEntry);

                       String userId = user.getUid();
                       long timestamp = System.currentTimeMillis();
                       String correctedText = scannedText;

                       // * Check admin status before uploading OCR data
                       AdminUtils.checkAdminStatus(new AdminUtils.AdminStatusCallback() {
                           @Override
                           public void onAdminStatusResult(boolean isAdmin) {
                               if (!isAdmin) {
                                   // * Non-admin users can still process prescriptions but not upload to ML collection
                                   Log.d(TAG, "Non-admin user - skipping OCR upload to ML collection");
                                   progressBar.setVisibility(View.GONE);
                                   processButton.setEnabled(true);
                                   Toast.makeText(DisplayScanned.this,
                                       "Prescription processed successfully (OCR data not uploaded for training)",
                                       Toast.LENGTH_LONG).show();
                                   Intent intent = new Intent(DisplayScanned.this, MedicinescheduleActivity.class);
                                   startActivity(intent);
                                   finish();
                                   return;
                               }

                               // * Admin user - proceed with OCR upload (text only, no images)
                               Log.d(TAG, "Admin user - proceeding with OCR upload to ML collection");
                               progressBar.setVisibility(View.VISIBLE);
                               processButton.setEnabled(false);

                               // * Save OCR correction data to Firestore (text only)
                               Map<String, Object> ocrCorrection = new HashMap<>();
                               ocrCorrection.put("userId", userId);
                               ocrCorrection.put("timestamp", timestamp);
                               ocrCorrection.put("originalOcrText", rawOcrResult);
                               ocrCorrection.put("correctedText", correctedText);
                               ocrCorrection.put("modelVersion", MODEL_VERSION);
                               ocrCorrection.put("userFeedback", "good"); // Default feedback
                               ocrCorrection.put("imageUrl", null); // No image URL since we're not using Storage

                               firestoreDb.collection("OCR_MachineLearning")
                                   .add(ocrCorrection)
                                   .addOnSuccessListener(documentReference -> {
                                       Log.d(TAG, "OCR correction saved to Firestore with ID: " + documentReference.getId());
                                       progressBar.setVisibility(View.GONE);
                                       processButton.setEnabled(true);
                                       Toast.makeText(DisplayScanned.this,
                                           "Prescription processed and scheduled successfully (OCR data uploaded for training)",
                                           Toast.LENGTH_SHORT).show();
                                       Intent intent = new Intent(DisplayScanned.this, MedicinescheduleActivity.class);
                                       startActivity(intent);
                                       finish();
                                   })
                                   .addOnFailureListener(e -> {
                                       progressBar.setVisibility(View.GONE);
                                       processButton.setEnabled(true);
                                       Log.e(TAG, "Error saving OCR correction to Firestore", e);
                                       Toast.makeText(DisplayScanned.this,
                                           "Error saving OCR data: " + e.getMessage(),
                                           Toast.LENGTH_LONG).show();
                                       // * Still proceed with prescription processing even if OCR upload fails
                                       Intent intent = new Intent(DisplayScanned.this, MedicinescheduleActivity.class);
                                       startActivity(intent);
                                       finish();
                                   });
                           }

                           @Override
                           public void onError(String error) {
                               Log.e(TAG, "Error checking admin status: " + error);
                               progressBar.setVisibility(View.GONE);
                               processButton.setEnabled(true);
                               Toast.makeText(DisplayScanned.this,
                                   "Error checking admin status. Prescription processed without OCR upload.",
                                   Toast.LENGTH_LONG).show();
                               Intent intent = new Intent(DisplayScanned.this, MedicinescheduleActivity.class);
                               startActivity(intent);
                               finish();
                           }
                       });
                   } catch (Exception e) {
                       progressBar.setVisibility(View.GONE);
                       processButton.setEnabled(true);
                       Log.e(TAG, "Error processing prescription", e);
                       Toast.makeText(DisplayScanned.this,
                           "Error processing prescription: " + e.getMessage(),
                           Toast.LENGTH_LONG).show();
                   } finally {
                       isProcessing = false;
                   }
               })
               .setNegativeButton("No", (dialog, which) -> {
                   isProcessing = false;
               })
               .setOnCancelListener(dialog -> {
                   isProcessing = false;
               });
        builder.create().show();
    }

    // Show a dialog to collect user feedback (thumbs up/down)
    private void showUserFeedbackDialog(UserFeedbackCallback callback) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("How accurate was the OCR result?");
        builder.setMessage("Please rate the OCR result:");
        builder.setPositiveButton("👍 Accurate", (dialog, which) -> {
            userFeedbackValue = "good";
            callback.onFeedback("good");
        });
        builder.setNegativeButton("👎 Needs Improvement", (dialog, which) -> {
            userFeedbackValue = "bad";
            callback.onFeedback("bad");
        });
        builder.setCancelable(false);
        builder.show();
    }

    // Callback interface for user feedback
    private interface UserFeedbackCallback {
        void onFeedback(String feedback);
    }

    // Enqueue offline upload using WorkManager
    private void enqueueOcrUploadOffline(String userId, String ocrText, String correctedText, String imageUrl, long timestamp) {
        if (ocrText == null || ocrText.trim().isEmpty() || correctedText == null || correctedText.trim().isEmpty()) {
            Log.w(TAG, "Not enqueuing upload: OCR or corrected text is empty");
            runOnUiThread(() -> Toast.makeText(this, "No valid OCR result to upload.", Toast.LENGTH_SHORT).show());
            return;
        }
        String localImagePath = null;
        if (getIntent() != null && getIntent().getStringExtra("imagePath") != null) {
            localImagePath = getIntent().getStringExtra("imagePath");
        } else if (capturedImage != null) {
            try {
                File tempFile = File.createTempFile("ocr_image_" + userId + "_" + timestamp, ".jpg", getApplicationContext().getCacheDir());
                FileOutputStream fos = new FileOutputStream(tempFile);
                capturedImage.compress(Bitmap.CompressFormat.JPEG, 80, fos);
                fos.flush();
                fos.close();
                localImagePath = tempFile.getAbsolutePath();
            } catch (Exception e) {
                Log.e(TAG, "Failed to save image for offline upload", e);
            }
        }
        Data inputData = new Data.Builder()
            .putString("userId", userId)
            .putString("ocrText", ocrText)
            .putString("correctedText", correctedText)
            .putString("imageUrl", imageUrl)
            .putLong("timestamp", timestamp)
            .putString("modelVersion", MODEL_VERSION)
            .putString("localImagePath", localImagePath)
            .putString("userFeedback", userFeedbackValue)
            .build();
        OneTimeWorkRequest uploadRequest = new OneTimeWorkRequest.Builder(OcrUploadWorker.class)
            .setInputData(inputData)
            .setConstraints(new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build())
            .addTag("OcrUploadWorkerTag")
            .build();
        WorkManager.getInstance(this).enqueue(uploadRequest);
    }

    // Make the receiver class static and public
    public static class TextUpdateReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if ("UPDATE_RECOGNIZED_TEXT".equals(intent.getAction())) {
                String newText = intent.getStringExtra("newText");
                if (newText != null && context instanceof DisplayScanned) {
                    DisplayScanned activity = (DisplayScanned) context;
                    activity.resultTextView.setText(newText);
                    activity.extractedText = newText;
                }
            }
        }
    }

    /**
     * Highlights differences between the original OCR result and the user-corrected text.
     * Call this after user edits or on demand.
     */
    private void highlightDifferences(String original, String corrected) {
        // Simple diff: highlight changed words in corrected text
        SpannableString spannable = new SpannableString(corrected);
        String[] origWords = original.split("\\s+");
        String[] corrWords = corrected.split("\\s+");
        int idx = 0;
        for (int i = 0; i < Math.min(origWords.length, corrWords.length); i++) {
            if (!origWords[i].equals(corrWords[i])) {
                int start = corrected.indexOf(corrWords[i], idx);
                int end = start + corrWords[i].length();
                spannable.setSpan(new ForegroundColorSpan(Color.RED), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            idx += corrWords[i].length() + 1;
        }
        resultTextView.setText(spannable);
    }

    private void saveToUndoStack(String text) {
        undoStack.push(text);
        redoStack.clear();
    }

    private void undo() {
        if (!undoStack.isEmpty()) {
            String prev = undoStack.pop();
            redoStack.push(resultTextView.getText().toString());
            setProgrammaticText(prev);
        }
    }

    private void redo() {
        if (!redoStack.isEmpty()) {
            String next = redoStack.pop();
            undoStack.push(resultTextView.getText().toString());
            setProgrammaticText(next);
        }
    }

    /**
     * Sets text programmatically without triggering user edit detection
     */
    private void setProgrammaticText(String text) {
        isProgrammaticChange = true;
        resultTextView.setText(text);
    }

    /**
     * Determines if a user edit is significant enough to learn from
     */
    private boolean shouldLearnFromEdit(String original, String edited) {
        if (original == null || edited == null || original.equals(edited)) {
            return false;
        }

        // Don't learn from very short texts (less than 3 characters)
        if (original.length() < 3 && edited.length() < 3) {
            return false;
        }

        // Don't learn if the change is too drastic (completely different text)
        double similarity = calculateSimilarity(original, edited);
        if (similarity < 0.3) { // Less than 30% similar
            return false;
        }

        // Don't learn from very minor changes (1-2 character differences)
        int editDistance = calculateEditDistance(original, edited);
        int minLength = Math.min(original.length(), edited.length());
        if (editDistance <= 2 && minLength > 10) {
            return false;
        }

        return true;
    }

    /**
     * Automatically learns from user corrections without them knowing
     */
    private void learnFromUserEdit(String originalText, String correctedText) {
        if (dualModelOcrHelper == null || capturedImage == null) {
            return;
        }

        // Learn in background without user notification
        new Thread(() -> {
            try {
                Log.d(TAG, "🤖 Auto-learning from user edit: '" + originalText + "' → '" + correctedText + "'");

                // Calculate confidence based on edit quality
                double confidence = calculateEditConfidence(originalText, correctedText);

                // Submit correction for learning directly through VocabularyManager
                try {
                    VocabularyManager vocabManager = VocabularyManager.getInstance(DisplayScanned.this);
                    vocabManager.learnFromCorrection(originalText, correctedText);
                            Log.d(TAG, "Auto-learning successful - System improved from user edit");
                } catch (Exception e) {
                    Log.w(TAG, "WARNING: Auto-learning failed: " + e.getMessage());
                        }

            } catch (Exception e) {
                Log.e(TAG, "Error in automatic learning", e);
            }
        }).start();
    }

    /**
     * Calculates confidence score for user corrections
     */
    private double calculateEditConfidence(String original, String corrected) {
        // Base confidence on various factors
        double confidence = 0.7; // Default confidence

        // Higher confidence for medical terms
        String[] medicalTerms = {"mg", "ml", "tablet", "capsule", "dosage", "medicine",
                               "prescription", "daily", "twice", "morning", "evening"};
        for (String term : medicalTerms) {
            if (corrected.toLowerCase().contains(term.toLowerCase())) {
                confidence += 0.1;
            }
        }

        // Higher confidence for corrections that follow medical patterns
        if (corrected.matches(".*\\d+\\s*(mg|ml|tablet).*")) {
            confidence += 0.1;
        }

        // Lower confidence for very short corrections
        if (corrected.length() < 5) {
            confidence -= 0.2;
        }

        // Ensure confidence is within bounds
        return Math.max(0.1, Math.min(1.0, confidence));
    }

    /**
     * Calculates text similarity using simple character comparison
     */
    private double calculateSimilarity(String text1, String text2) {
        if (text1.length() == 0 && text2.length() == 0) return 1.0;
        if (text1.length() == 0 || text2.length() == 0) return 0.0;

        int maxLength = Math.max(text1.length(), text2.length());
        int editDistance = calculateEditDistance(text1, text2);
        return 1.0 - ((double) editDistance / maxLength);
    }

    /**
     * Calculates Levenshtein distance between two strings
     */
    private int calculateEditDistance(String str1, String str2) {
        int len1 = str1.length();
        int len2 = str2.length();

        int[][] dp = new int[len1 + 1][len2 + 1];

        for (int i = 0; i <= len1; i++) {
            dp[i][0] = i;
        }

        for (int j = 0; j <= len2; j++) {
            dp[0][j] = j;
        }

        for (int i = 1; i <= len1; i++) {
            for (int j = 1; j <= len2; j++) {
                if (str1.charAt(i - 1) == str2.charAt(j - 1)) {
                    dp[i][j] = dp[i - 1][j - 1];
                } else {
                    dp[i][j] = 1 + Math.min(dp[i - 1][j], Math.min(dp[i][j - 1], dp[i - 1][j - 1]));
                }
            }
        }

        return dp[len1][len2];
    }

    /**
     * * Corrects image orientation based on EXIF data and device rotation
     * This fixes the issue where captured images appear rotated
     */
    private Bitmap correctImageOrientation(Bitmap bitmap, String imagePath) {
        if (bitmap == null) {
            return bitmap;
        }

        try {
            Matrix matrix = new Matrix();
            boolean needsCorrection = false;

            // * First try EXIF data
            if (imagePath != null) {
                try {
                    ExifInterface exif = new ExifInterface(imagePath);
                    int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);

                    Log.d(TAG, "EXIF orientation: " + orientation);

                    switch (orientation) {
                        case ExifInterface.ORIENTATION_ROTATE_90:
                            matrix.postRotate(270);
                            needsCorrection = true;
                            Log.d(TAG, "EXIF: Rotating 270 degrees clockwise");
                            break;
                        case ExifInterface.ORIENTATION_ROTATE_180:
                            matrix.postRotate(180);
                            needsCorrection = true;
                            Log.d(TAG, "EXIF: Rotating 180 degrees");
                            break;
                        case ExifInterface.ORIENTATION_ROTATE_270:
                            matrix.postRotate(90);
                            needsCorrection = true;
                            Log.d(TAG, "EXIF: Rotating 90 degrees clockwise");
                            break;
                        case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                            matrix.postScale(-1, 1);
                            needsCorrection = true;
                            Log.d(TAG, "EXIF: Flipping horizontally");
                            break;
                        case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                            matrix.postScale(1, -1);
                            needsCorrection = true;
                            Log.d(TAG, "EXIF: Flipping vertically");
                            break;
                        case ExifInterface.ORIENTATION_TRANSPOSE:
                            matrix.postRotate(90);
                            matrix.postScale(-1, 1);
                            needsCorrection = true;
                            Log.d(TAG, "EXIF: Transposing");
                            break;
                        case ExifInterface.ORIENTATION_TRANSVERSE:
                            matrix.postRotate(270);
                            matrix.postScale(-1, 1);
                            needsCorrection = true;
                            Log.d(TAG, "EXIF: Transversing");
                            break;
                        default:
                            Log.d(TAG, "EXIF: No rotation needed");
                            break;
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Could not read EXIF data: " + e.getMessage());
                }
            }

            // * If EXIF didn't provide correction, try device-based correction
            if (!needsCorrection) {
                Log.d(TAG, "EXIF data not helpful, trying device-based correction");

                // * Check if image dimensions suggest rotation is needed
                int width = bitmap.getWidth();
                int height = bitmap.getHeight();
                Log.d(TAG, "Image dimensions: " + width + "x" + height);

                // * Only apply rotation if image is clearly landscape in portrait mode
                // * Use more conservative approach to avoid over-rotation
                if (width > height && width > height * 1.2) {
                    Log.d(TAG, "Image appears landscape - applying 90-degree clockwise rotation");
                    matrix.postRotate(90);
                    needsCorrection = true;
                } else {
                    Log.d(TAG, "Image orientation appears correct - no rotation needed");
                }
            }

            if (needsCorrection) {
                // Apply the transformation
                Bitmap correctedBitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);

                // Recycle the original bitmap if we created a new one
                if (correctedBitmap != bitmap) {
                    bitmap.recycle();
                }

                Log.d(TAG, "Image orientation corrected successfully");
                return correctedBitmap;
            } else {
                Log.d(TAG, "No rotation correction needed");
                return bitmap;
            }

        } catch (Exception e) {
            Log.e(TAG, "Error correcting image orientation", e);
            return bitmap; // Return original bitmap if correction fails
        }
    }
    
    /**
     * * Update OCR mode indicator based on model used
     */
    private void updateOcrModeIndicator(String modelUsed) {
        if (ocrModeIndicator != null) {
            runOnUiThread(() -> {
                if (modelUsed != null) {
                        ocrModeIndicator.setText("🔍 " + modelUsed);
                    ocrModeIndicator.setBackgroundResource(R.drawable.ocr_mode_background);
                }
            });
        }
    }
}
