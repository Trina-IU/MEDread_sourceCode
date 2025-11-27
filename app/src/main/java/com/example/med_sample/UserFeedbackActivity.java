package com.example.med_sample;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.RatingBar;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.example.med_sample.utils.FeedbackCollectionManager;
import java.util.ArrayList;
import java.util.List;

public class UserFeedbackActivity extends AppCompatActivity {
    private static final String TAG = "UserFeedback";

    private RatingBar overallSatisfactionRating, easeOfUseRating, accuracyRating, speedRating;
    private EditText mostUsefulFeatureEdit, leastUsefulFeatureEdit, improvementSuggestionsEdit, additionalCommentsEdit;
    private CheckBox scanFeatureCheck, historyFeatureCheck, schedulingFeatureCheck, notificationFeatureCheck;
    private CheckBox safetyFeatureCheck, accessibilityFeatureCheck;
    private RadioGroup recommendationGroup;
    private Button submitFeedbackButton;

    private FeedbackCollectionManager feedbackManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_user_feedback);

        initializeComponents();
        setupClickListeners();
    }

    private void initializeComponents() {
        feedbackManager = new FeedbackCollectionManager(this);

        // Rating bars
        overallSatisfactionRating = findViewById(R.id.overallSatisfactionRating);
        easeOfUseRating = findViewById(R.id.easeOfUseRating);
        accuracyRating = findViewById(R.id.accuracyRating);
        speedRating = findViewById(R.id.speedRating);

        // Text inputs
        mostUsefulFeatureEdit = findViewById(R.id.mostUsefulFeatureEdit);
        leastUsefulFeatureEdit = findViewById(R.id.leastUsefulFeatureEdit);
        improvementSuggestionsEdit = findViewById(R.id.improvementSuggestionsEdit);
        additionalCommentsEdit = findViewById(R.id.additionalCommentsEdit);

        // Feature checkboxes
        scanFeatureCheck = findViewById(R.id.scanFeatureCheck);
        historyFeatureCheck = findViewById(R.id.historyFeatureCheck);
        schedulingFeatureCheck = findViewById(R.id.schedulingFeatureCheck);
        notificationFeatureCheck = findViewById(R.id.notificationFeatureCheck);
        safetyFeatureCheck = findViewById(R.id.safetyFeatureCheck);
        accessibilityFeatureCheck = findViewById(R.id.accessibilityFeatureCheck);

        // Recommendation
        recommendationGroup = findViewById(R.id.recommendationGroup);

        // Submit button
        submitFeedbackButton = findViewById(R.id.submitFeedbackButton);
    }

    private void setupClickListeners() {
        submitFeedbackButton.setOnClickListener(v -> submitFeedback());
    }

    private void submitFeedback() {
        // Validate required fields
        if (overallSatisfactionRating.getRating() == 0) {
            Toast.makeText(this, "Please provide an overall satisfaction rating", Toast.LENGTH_SHORT).show();
            return;
        }

        // Collect feedback data
        FeedbackCollectionManager.UserFeedback feedback = new FeedbackCollectionManager.UserFeedback();

        // Ratings (convert from 5-star to 5-point scale)
        feedback.setOverallSatisfaction((int) overallSatisfactionRating.getRating());
        feedback.setEaseOfUse((int) easeOfUseRating.getRating());
        feedback.setAccuracySatisfaction((int) accuracyRating.getRating());
        feedback.setSpeedSatisfaction((int) speedRating.getRating());

        // Text feedback
        feedback.setMostUsefulFeature(mostUsefulFeatureEdit.getText().toString().trim());
        feedback.setLeastUsefulFeature(leastUsefulFeatureEdit.getText().toString().trim());
        feedback.setImprovementSuggestions(improvementSuggestionsEdit.getText().toString().trim());
        feedback.setAdditionalComments(additionalCommentsEdit.getText().toString().trim());

        // Used features
        List<String> usedFeatures = new ArrayList<>();
        if (scanFeatureCheck.isChecked()) usedFeatures.add("OCR Scanning");
        if (historyFeatureCheck.isChecked()) usedFeatures.add("Medication History");
        if (schedulingFeatureCheck.isChecked()) usedFeatures.add("Medication Scheduling");
        if (notificationFeatureCheck.isChecked()) usedFeatures.add("Reminders/Notifications");
        if (safetyFeatureCheck.isChecked()) usedFeatures.add("Drug Safety Checks");
        if (accessibilityFeatureCheck.isChecked()) usedFeatures.add("Accessibility Features");
        feedback.setUsedFeatures(usedFeatures);

        // Recommendation
        int recommendationId = recommendationGroup.getCheckedRadioButtonId();
        boolean wouldRecommend = false;
        if (recommendationId != -1) {
            RadioButton selectedRecommendation = findViewById(recommendationId);
            wouldRecommend = selectedRecommendation.getText().toString().toLowerCase().contains("yes");
        }
        feedback.setWouldRecommend(wouldRecommend);

        // Disable submit button to prevent double submission
        submitFeedbackButton.setEnabled(false);
        submitFeedbackButton.setText("Submitting...");

        // Submit feedback
        feedbackManager.submitFeedback(feedback)
            .thenAccept(success -> {
                runOnUiThread(() -> {
                    if (success) {
                        Toast.makeText(this, "Thank you for your feedback! Your input helps us improve the app.", Toast.LENGTH_LONG).show();

                        // Calculate satisfaction percentage for logging
                        double satisfactionPercentage = (feedback.getOverallSatisfaction() / 5.0) * 100;
                        Log.d(TAG, String.format("User satisfaction: %.1f%%", satisfactionPercentage));

                        // Check if we're meeting the manuscript target of ≥95% satisfaction
                        if (satisfactionPercentage >= 95.0) {
                            Log.d(TAG, "Meeting manuscript satisfaction target");
                        } else {
                            Log.d(TAG, "Below manuscript satisfaction target");
                        }

                        finish(); // Close the feedback activity
                    } else {
                        Toast.makeText(this, "Error submitting feedback. Please try again.", Toast.LENGTH_SHORT).show();
                        submitFeedbackButton.setEnabled(true);
                        submitFeedbackButton.setText("Submit Feedback");
                    }
                });
            })
            .exceptionally(throwable -> {
                Log.e(TAG, "Error submitting feedback", throwable);
                runOnUiThread(() -> {
                    Toast.makeText(this, "Error submitting feedback. Please try again.", Toast.LENGTH_SHORT).show();
                    submitFeedbackButton.setEnabled(true);
                    submitFeedbackButton.setText("Submit Feedback");
                });
                return null;
            });
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Log that user opened feedback activity
        feedbackManager.logUsageAnalytics("feedback", "opened", 0, true, null);
    }

    @Override
    protected void onPause() {
        super.onPause();

        // Check if user filled out any fields (engagement tracking)
        boolean hasEngagement = overallSatisfactionRating.getRating() > 0 ||
                               !mostUsefulFeatureEdit.getText().toString().trim().isEmpty() ||
                               scanFeatureCheck.isChecked() ||
                               historyFeatureCheck.isChecked();

        if (hasEngagement) {
            feedbackManager.logUsageAnalytics("feedback", "engaged", 0, true, null);
        }
    }
}
