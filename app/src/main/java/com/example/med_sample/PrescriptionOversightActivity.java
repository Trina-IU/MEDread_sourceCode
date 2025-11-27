package com.example.med_sample;

import android.app.AlertDialog;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.adapters.PrescriptionHistoryAdapter;
import com.example.med_sample.models.PrescriptionRecord;
import com.example.med_sample.utils.AdminUtils;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

public class PrescriptionOversightActivity extends AppCompatActivity {
    private static final String TAG = "PrescriptionOversight";

    private ImageButton backButton;
    private TextView totalPrescriptionsText, flaggedCountText, recentScansText;
    private Button flaggedPrescriptionsButton, allHistoryButton, clearFlaggedButton;
    private RecyclerView prescriptionHistoryRecycler;

    private FirebaseFirestore db;
    private PrescriptionHistoryAdapter historyAdapter;
    private List<PrescriptionRecord> prescriptionHistory;
    private List<PrescriptionRecord> flaggedPrescriptions;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_prescription_oversight);

        db = FirebaseFirestore.getInstance();

        initializeViews();
        checkAdminAccess();
        setupRecyclerView();
        loadPrescriptionData();
        setupClickListeners();
    }

    private void initializeViews() {
        backButton = findViewById(R.id.backButton);
        totalPrescriptionsText = findViewById(R.id.totalPrescriptionsText);
        flaggedCountText = findViewById(R.id.flaggedCountText);
        recentScansText = findViewById(R.id.recentScansText);
        flaggedPrescriptionsButton = findViewById(R.id.flaggedPrescriptionsButton);
        allHistoryButton = findViewById(R.id.allHistoryButton);
        clearFlaggedButton = findViewById(R.id.clearFlaggedButton);
        prescriptionHistoryRecycler = findViewById(R.id.prescriptionHistoryRecycler);
    }

    private void checkAdminAccess() {
        AdminUtils.checkAdminStatus(new AdminUtils.AdminStatusCallback() {
            @Override
            public void onAdminStatusResult(boolean isAdmin) {
                if (!isAdmin) {
                    Toast.makeText(PrescriptionOversightActivity.this,
                        "Access denied. Admin privileges required.", Toast.LENGTH_LONG).show();
                    finish();
                } else {
                    Log.d(TAG, "Admin access confirmed for prescription oversight");
                }
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Error checking admin status: " + error);
                Toast.makeText(PrescriptionOversightActivity.this,
                    "Error verifying admin access: " + error, Toast.LENGTH_LONG).show();
                finish();
            }
        });
    }

    private void setupRecyclerView() {
        prescriptionHistory = new ArrayList<>();
        flaggedPrescriptions = new ArrayList<>();

        historyAdapter = new PrescriptionHistoryAdapter(prescriptionHistory, new PrescriptionHistoryAdapter.OnPrescriptionActionListener() {
            @Override
            public void onFlagPrescription(PrescriptionRecord prescription) {
                flagPrescription(prescription);
            }

            @Override
            public void onDeletePrescription(PrescriptionRecord prescription) {
                showDeleteConfirmation(prescription);
            }

            @Override
            public void onViewDetails(PrescriptionRecord prescription) {
                showPrescriptionDetails(prescription);
            }
        });

        prescriptionHistoryRecycler.setLayoutManager(new LinearLayoutManager(this));
        prescriptionHistoryRecycler.setAdapter(historyAdapter);
    }

    private void loadPrescriptionData() {
        loadAllPrescriptions();
        loadFlaggedPrescriptions();
        updateStatistics();
    }

    private void loadAllPrescriptions() {
        db.collection("prescription_scans")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(100)
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                prescriptionHistory.clear();

                for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                    Map<String, Object> data = doc.getData();
                    PrescriptionRecord record = new PrescriptionRecord(
                        doc.getId(),
                        (String) data.get("userId"),
                        (String) data.get("originalText"),
                        (String) data.get("extractedMedications"),
                        data.get("timestamp") != null ? ((com.google.firebase.Timestamp) data.get("timestamp")).toDate() : new Date(),
                        (Boolean) data.get("isFlagged"),
                        (String) data.get("flagReason"),
                        (String) data.get("ocrAccuracy")
                    );
                    prescriptionHistory.add(record);
                }

                historyAdapter.notifyDataSetChanged();
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error loading prescription history", e);
                Toast.makeText(this, "Error loading prescription data", Toast.LENGTH_SHORT).show();
            });
    }

    private void loadFlaggedPrescriptions() {
        db.collection("prescription_scans")
            .whereEqualTo("isFlagged", true)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                flaggedPrescriptions.clear();

                for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                    Map<String, Object> data = doc.getData();
                    PrescriptionRecord record = new PrescriptionRecord(
                        doc.getId(),
                        (String) data.get("userId"),
                        (String) data.get("originalText"),
                        (String) data.get("extractedMedications"),
                        data.get("timestamp") != null ? ((com.google.firebase.Timestamp) data.get("timestamp")).toDate() : new Date(),
                        (Boolean) data.get("isFlagged"),
                        (String) data.get("flagReason"),
                        (String) data.get("ocrAccuracy")
                    );
                    flaggedPrescriptions.add(record);
                }

                flaggedCountText.setText(String.valueOf(flaggedPrescriptions.size()));
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error loading flagged prescriptions", e);
            });
    }

    private void updateStatistics() {
        // Get total prescriptions count
        db.collection("prescription_scans")
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                totalPrescriptionsText.setText(String.valueOf(queryDocumentSnapshots.size()));
            });

        // Get recent scans (last 24 hours)
        long oneDayAgo = System.currentTimeMillis() - (24 * 60 * 60 * 1000);
        db.collection("prescription_scans")
            .whereGreaterThan("timestamp", new com.google.firebase.Timestamp(new Date(oneDayAgo)))
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                recentScansText.setText(String.valueOf(queryDocumentSnapshots.size()));
            });
    }

    private void showFlaggedOnly() {
        historyAdapter.updateData(flaggedPrescriptions);
        flaggedPrescriptionsButton.setBackgroundColor(getResources().getColor(android.R.color.holo_blue_dark));
        allHistoryButton.setBackgroundColor(getResources().getColor(android.R.color.darker_gray));
    }

    private void showAllHistory() {
        historyAdapter.updateData(prescriptionHistory);
        allHistoryButton.setBackgroundColor(getResources().getColor(android.R.color.holo_blue_dark));
        flaggedPrescriptionsButton.setBackgroundColor(getResources().getColor(android.R.color.darker_gray));
    }

    private void flagPrescription(PrescriptionRecord prescription) {
        // Show dialog to select flag reason
        String[] flagReasons = {
            "Suspicious medication combination",
            "Unclear handwriting",
            "Potential dosage error",
            "Expired prescription",
            "Duplicate prescription",
            "Other safety concern"
        };

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Flag Prescription - Select Reason")
                .setItems(flagReasons, (dialog, which) -> {
                    String reason = flagReasons[which];

                    // Update in database
                    db.collection("prescription_scans")
                        .document(prescription.getId())
                        .update(
                            "isFlagged", true,
                            "flagReason", reason,
                            "flaggedBy", "admin", // You can get current admin ID
                            "flaggedTimestamp", new com.google.firebase.Timestamp(new Date())
                        )
                        .addOnSuccessListener(aVoid -> {
                            Toast.makeText(this, "Prescription flagged: " + reason, Toast.LENGTH_SHORT).show();
                            loadPrescriptionData(); // Refresh data
                        })
                        .addOnFailureListener(e -> {
                            Log.e(TAG, "Error flagging prescription", e);
                            Toast.makeText(this, "Error flagging prescription", Toast.LENGTH_SHORT).show();
                        });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showDeleteConfirmation(PrescriptionRecord prescription) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Delete Prescription Record")
                .setMessage("Are you sure you want to permanently delete this prescription record?\n\nThis action cannot be undone.")
                .setPositiveButton("Delete", (dialog, which) -> {
                    deletePrescription(prescription);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deletePrescription(PrescriptionRecord prescription) {
        db.collection("prescription_scans")
            .document(prescription.getId())
            .delete()
            .addOnSuccessListener(aVoid -> {
                Toast.makeText(this, "Prescription record deleted", Toast.LENGTH_SHORT).show();

                // Log the deletion for audit trail
                logAdminAction("DELETE_PRESCRIPTION", prescription.getId(), "Prescription record deleted by admin");

                loadPrescriptionData(); // Refresh data
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error deleting prescription", e);
                Toast.makeText(this, "Error deleting prescription", Toast.LENGTH_SHORT).show();
            });
    }

    private void showPrescriptionDetails(PrescriptionRecord prescription) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);

        String details = "Prescription Details\n\n" +
                "🆔 ID: " + prescription.getId() + "\n" +
                "👤 User: " + prescription.getUserId() + "\n" +
                "📅 Date: " + prescription.getTimestamp() + "\n" +
                "Medications: " + prescription.getExtractedMedications() + "\n" +
                "OCR Accuracy: " + prescription.getOcrAccuracy() + "\n" +
                (prescription.isFlagged() ? "Flag Reason: " + prescription.getFlagReason() : "Not Flagged");

        builder.setTitle("Prescription Details")
                .setMessage(details)
                .setPositiveButton("Close", null)
                .show();
    }

    private void clearAllFlagged() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Clear All Flagged Prescriptions")
                .setMessage("Are you sure you want to unflag all flagged prescriptions?\n\nThis will remove all flags but keep the records.")
                .setPositiveButton("Clear All", (dialog, which) -> {
                    // Update all flagged prescriptions
                    for (PrescriptionRecord record : flaggedPrescriptions) {
                        db.collection("prescription_scans")
                            .document(record.getId())
                            .update("isFlagged", false, "flagReason", "");
                    }

                    Toast.makeText(this, "All flags cleared", Toast.LENGTH_SHORT).show();
                    loadPrescriptionData(); // Refresh data
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void logAdminAction(String action, String prescriptionId, String details) {
        Map<String, Object> logEntry = new java.util.HashMap<>();
        logEntry.put("action", action);
        logEntry.put("prescriptionId", prescriptionId);
        logEntry.put("details", details);
        logEntry.put("timestamp", new com.google.firebase.Timestamp(new Date()));
        logEntry.put("adminId", "current_admin_id"); // Get from FirebaseAuth

        db.collection("admin_audit_log").add(logEntry);
    }

    private void setupClickListeners() {
        backButton.setOnClickListener(v -> finish());

        flaggedPrescriptionsButton.setOnClickListener(v -> showFlaggedOnly());
        allHistoryButton.setOnClickListener(v -> showAllHistory());
        clearFlaggedButton.setOnClickListener(v -> clearAllFlagged());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadPrescriptionData(); // Refresh data when activity resumes
    }
}