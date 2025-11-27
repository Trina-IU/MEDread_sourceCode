package com.example.med_sample;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.adapters.AdminFeedbackAdapter;
import com.example.med_sample.models.FeedbackModel;
import com.example.med_sample.utils.AdminUtils;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.ArrayList;
import java.util.List;

public class AdminFeedbackActivity extends AppCompatActivity {
    private static final String TAG = "AdminFeedbackActivity";

    private RecyclerView feedbackRecyclerView;
    private ProgressBar progressBar;
    private TextView avgRatingText, totalFeedbackText, positiveRatingText;

    private AdminFeedbackAdapter feedbackAdapter;
    private List<FeedbackModel> feedbackList;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_feedback);

        // Check admin access
        checkAdminAccess();

        initializeComponents();
        setupRecyclerView();
        loadFeedbackData();
        loadFeedbackStatistics();
    }

    private void checkAdminAccess() {
        AdminUtils.checkAdminStatus(new AdminUtils.AdminStatusCallback() {
            @Override
            public void onAdminStatusResult(boolean isAdmin) {
                if (!isAdmin) {
                    Toast.makeText(AdminFeedbackActivity.this,
                        "Access denied. Admin privileges required.", Toast.LENGTH_LONG).show();
                    finish();
                }
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Error checking admin status: " + error);
                Toast.makeText(AdminFeedbackActivity.this,
                    "Error verifying admin access", Toast.LENGTH_SHORT).show();
                finish();
            }
        });
    }

    private void initializeComponents() {
        db = FirebaseFirestore.getInstance();
        feedbackList = new ArrayList<>();

        feedbackRecyclerView = findViewById(R.id.feedbackRecyclerView);
        progressBar = findViewById(R.id.progressBar);
        avgRatingText = findViewById(R.id.avgRatingText);
        totalFeedbackText = findViewById(R.id.totalFeedbackText);
        positiveRatingText = findViewById(R.id.positiveRatingText);

        // Setup back button
        findViewById(R.id.backButton).setOnClickListener(v -> finish());
    }

    private void setupRecyclerView() {
        feedbackAdapter = new AdminFeedbackAdapter(feedbackList);
        feedbackRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        feedbackRecyclerView.setAdapter(feedbackAdapter);
    }

    private void loadFeedbackData() {
        progressBar.setVisibility(View.VISIBLE);

        db.collection("user_feedback")
            .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(50) // Load recent 50 feedback entries
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                feedbackList.clear();
                for (DocumentSnapshot document : queryDocumentSnapshots) {
                    try {
                        FeedbackModel feedback = createFeedbackFromDocument(document);
                        feedbackList.add(feedback);
                    } catch (Exception e) {
                        Log.e(TAG, "Error parsing feedback document: " + document.getId(), e);
                    }
                }
                feedbackAdapter.notifyDataSetChanged();
                progressBar.setVisibility(View.GONE);
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error loading feedback", e);
                Toast.makeText(this, "Failed to load feedback: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                progressBar.setVisibility(View.GONE);
            });
    }

    private void loadFeedbackStatistics() {
        db.collection("user_feedback")
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                if (queryDocumentSnapshots.isEmpty()) {
                    updateStatisticsUI(0, 0.0, 0);
                    return;
                }

                int totalFeedback = queryDocumentSnapshots.size();
                double totalRating = 0;
                int positiveRatings = 0;

                for (DocumentSnapshot document : queryDocumentSnapshots) {
                    try {
                        Double rating = document.getDouble("rating");
                        if (rating != null) {
                            totalRating += rating;
                            if (rating >= 4.0) {
                                positiveRatings++;
                            }
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error processing feedback statistics", e);
                    }
                }

                double avgRating = totalFeedback > 0 ? totalRating / totalFeedback : 0;
                updateStatisticsUI(totalFeedback, avgRating, positiveRatings);
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error loading feedback statistics", e);
                updateStatisticsUI(0, 0.0, 0);
            });
    }

    private void updateStatisticsUI(int totalFeedback, double avgRating, int positiveRatings) {
        totalFeedbackText.setText(String.valueOf(totalFeedback));
        avgRatingText.setText(String.format("%.1f", avgRating));
        positiveRatingText.setText(String.valueOf(positiveRatings));
    }

    private FeedbackModel createFeedbackFromDocument(DocumentSnapshot document) {
        String feedbackId = document.getId();
        String userId = document.getString("userId");
        String userEmail = document.getString("userEmail");
        String feedbackText = document.getString("feedback");
        String category = document.getString("category");

        Double rating = document.getDouble("rating");
        if (rating == null) rating = 0.0;

        // Get timestamp
        Object timestampObj = document.get("timestamp");
        long timestamp = 0;
        if (timestampObj instanceof Long) {
            timestamp = (Long) timestampObj;
        } else if (timestampObj instanceof com.google.firebase.Timestamp) {
            timestamp = ((com.google.firebase.Timestamp) timestampObj).getSeconds() * 1000;
        }

        return new FeedbackModel(feedbackId, userId, userEmail, feedbackText,
                                rating.floatValue(), category, timestamp);
    }
}
