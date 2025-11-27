package com.example.med_sample;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.utils.AccuracyEvaluator;
import com.example.med_sample.utils.DualModelOcrHelper;
import com.example.med_sample.adapters.AccuracyTestAdapter;
import com.example.med_sample.models.AccuracyTestResult;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AccuracyEvaluationActivity extends AppCompatActivity {
    private static final String TAG = "AccuracyEvaluation";

    private TextView accuracyOverviewText, avgProcessingTimeText, totalTestsText;
    private TextView targetAccuracyText, currentStatusText;
    private ProgressBar evaluationProgressBar;
    private Button startEvaluationButton, viewDetailedResultsButton;
    private RecyclerView accuracyResultsRecycler;

    private AccuracyEvaluator accuracyEvaluator;
    private DualModelOcrHelper ocrHelper;
    private AccuracyTestAdapter adapter;
    private List<AccuracyTestResult> testResults;
    private ExecutorService executorService;
    private FirebaseFirestore db;

    // Target accuracy from manuscript: ≥90% accuracy, <3s per scan
    private static final double TARGET_ACCURACY = 90.0;
    private static final long TARGET_PROCESSING_TIME_MS = 3000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_accuracy_evaluation);
//wanq
        initializeComponents();
        setupRecyclerView();
        loadPreviousResults();
        updateCurrentStatus();
    }

    private void initializeComponents() {
        // Initialize Firebase
        db = FirebaseFirestore.getInstance();

        // Initialize utilities
        accuracyEvaluator = new AccuracyEvaluator(this);
        ocrHelper = new DualModelOcrHelper(this);
        executorService = Executors.newSingleThreadExecutor();
        testResults = new ArrayList<>();

        // Initialize views
        accuracyOverviewText = findViewById(R.id.accuracyOverviewText);
        avgProcessingTimeText = findViewById(R.id.avgProcessingTimeText);
        totalTestsText = findViewById(R.id.totalTestsText);
        targetAccuracyText = findViewById(R.id.targetAccuracyText);
        currentStatusText = findViewById(R.id.currentStatusText);

        evaluationProgressBar = findViewById(R.id.evaluationProgressBar);
        startEvaluationButton = findViewById(R.id.startEvaluationButton);
        viewDetailedResultsButton = findViewById(R.id.viewDetailedResultsButton);
        accuracyResultsRecycler = findViewById(R.id.accuracyResultsRecycler);

        // Set target values from manuscript
        targetAccuracyText.setText(String.format("Target: ≥%.1f%% accuracy, <%.1fs processing",
            TARGET_ACCURACY, TARGET_PROCESSING_TIME_MS / 1000.0));

        setupClickListeners();
    }

    private void setupRecyclerView() {
        adapter = new AccuracyTestAdapter(testResults);
        accuracyResultsRecycler.setLayoutManager(new LinearLayoutManager(this));
        accuracyResultsRecycler.setAdapter(adapter);
    }

    private void setupClickListeners() {
        startEvaluationButton.setOnClickListener(v -> startAccuracyEvaluation());

        viewDetailedResultsButton.setOnClickListener(v -> {
            // Navigate to detailed results activity
            // startActivity(new Intent(this, DetailedAccuracyResultsActivity.class));
            Toast.makeText(this, "Detailed results feature coming soon", Toast.LENGTH_SHORT).show();
        });
    }

    private void startAccuracyEvaluation() {
        startEvaluationButton.setEnabled(false);
        evaluationProgressBar.setVisibility(View.VISIBLE);
        currentStatusText.setText("Running accuracy evaluation...");

        executorService.execute(() -> {
            try {
                // Run comprehensive accuracy evaluation
                AccuracyEvaluator.EvaluationResult result = accuracyEvaluator.runComprehensiveEvaluation();

                runOnUiThread(() -> {
                    displayEvaluationResults(result);
                    evaluationProgressBar.setVisibility(View.GONE);
                    startEvaluationButton.setEnabled(true);
                    currentStatusText.setText("Evaluation completed");
                });

                // Save results to Firebase
                saveEvaluationResults(result);

            } catch (Exception e) {
                Log.e(TAG, "Error during evaluation", e);
                runOnUiThread(() -> {
                    Toast.makeText(AccuracyEvaluationActivity.this,
                        "Error during evaluation: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    evaluationProgressBar.setVisibility(View.GONE);
                    startEvaluationButton.setEnabled(true);
                    currentStatusText.setText("Evaluation failed");
                });
            }
        });
    }

    private void displayEvaluationResults(AccuracyEvaluator.EvaluationResult result) {
        // Update overview statistics
        accuracyOverviewText.setText(String.format("%.1f%%", result.getOverallAccuracy()));
        avgProcessingTimeText.setText(String.format("%.2fs", result.getAverageProcessingTime() / 1000.0));
        totalTestsText.setText(String.valueOf(result.getTotalTests()));

        // Update status based on targets
        boolean meetsAccuracyTarget = result.getOverallAccuracy() >= TARGET_ACCURACY;
        boolean meetsTimeTarget = result.getAverageProcessingTime() <= TARGET_PROCESSING_TIME_MS;

        if (meetsAccuracyTarget && meetsTimeTarget) {
            currentStatusText.setText("Meets manuscript targets");
            currentStatusText.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
        } else if (meetsAccuracyTarget) {
            currentStatusText.setText("WARNING: Accuracy target met, processing time needs improvement");
            currentStatusText.setTextColor(getResources().getColor(android.R.color.holo_orange_dark));
        } else if (meetsTimeTarget) {
            currentStatusText.setText("WARNING: Processing time target met, accuracy needs improvement");
            currentStatusText.setTextColor(getResources().getColor(android.R.color.holo_orange_dark));
        } else {
            currentStatusText.setText("Both targets need improvement");
            currentStatusText.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
        }

        // Update test results list
        testResults.clear();
        testResults.addAll(result.getDetailedResults());
        adapter.notifyDataSetChanged();
    }

    private void saveEvaluationResults(AccuracyEvaluator.EvaluationResult result) {
        // Save aggregated accuracy to app_settings/global so admin UI can display it
        try {
            double overall = result.getOverallAccuracy();
            Map<String, Object> updates = new java.util.HashMap<>();
            updates.put("ocrAccuracy", overall);
            updates.put("ocrAccuracyLastUpdated", System.currentTimeMillis());
            if (db != null) {
                db.collection("app_settings").document("global")
                    .set(updates, com.google.firebase.firestore.SetOptions.merge())
                    .addOnSuccessListener(aVoid -> Log.d(TAG, "Saved accuracy to settings"))
                    .addOnFailureListener(e -> Log.e(TAG, "Failed to save accuracy", e));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error saving evaluation results", e);
        }
    }

    private void loadPreviousResults() {
        // Analytics collection disabled: do not load previous results from Firestore.
        Log.d(TAG, "Analytics disabled - skipping loadPreviousResults");
    }

    private void updateCurrentStatus() {
        // This method updates the status based on loaded data
        String accuracyText = accuracyOverviewText.getText().toString();
        String timeText = avgProcessingTimeText.getText().toString();

        if (!accuracyText.equals("--") && !timeText.equals("--")) {
            try {
                double accuracy = Double.parseDouble(accuracyText.replace("%", ""));
                double time = Double.parseDouble(timeText.replace("s", ""));

                boolean meetsAccuracyTarget = accuracy >= TARGET_ACCURACY;
                boolean meetsTimeTarget = time <= (TARGET_PROCESSING_TIME_MS / 1000.0);

                if (meetsAccuracyTarget && meetsTimeTarget) {
                    currentStatusText.setText("Meets manuscript targets");
                    currentStatusText.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
                } else {
                    currentStatusText.setText("WARNING: Needs improvement");
                    currentStatusText.setTextColor(getResources().getColor(android.R.color.holo_orange_dark));
                }
            } catch (NumberFormatException e) {
                currentStatusText.setText("No evaluation data");
            }
        } else {
            currentStatusText.setText("No evaluation data");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (executorService != null && !executorService.isShutdown()) {
            executorService.shutdown();
        }
        if (ocrHelper != null) {
            // Clean up OCR helper if needed
        }
    }
}
