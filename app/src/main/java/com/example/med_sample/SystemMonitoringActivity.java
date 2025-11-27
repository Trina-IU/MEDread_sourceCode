package com.example.med_sample;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.adapters.SystemLogAdapter;
import com.example.med_sample.models.SystemLogEntry;
import com.example.med_sample.utils.AdminUtils;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

public class SystemMonitoringActivity extends AppCompatActivity {
    private static final String TAG = "SystemMonitoring";

    private ImageButton backButton;
    private TextView totalLogsText, errorCountText, warningCountText, systemStatusText;
    private RecyclerView systemLogsRecycler, errorReportsRecycler;

    private FirebaseFirestore db;
    private SystemLogAdapter logsAdapter, errorsAdapter;
    private List<SystemLogEntry> systemLogs, errorReports;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_system_monitoring);

        db = FirebaseFirestore.getInstance();

        initializeViews();
        checkAdminAccess();
        setupRecyclerViews();
        loadSystemData();
        setupClickListeners();
    }

    private void initializeViews() {
        backButton = findViewById(R.id.backButton);
        totalLogsText = findViewById(R.id.totalLogsText);
        errorCountText = findViewById(R.id.errorCountText);
        warningCountText = findViewById(R.id.warningCountText);
        systemStatusText = findViewById(R.id.systemStatusText);
        systemLogsRecycler = findViewById(R.id.systemLogsRecycler);
        errorReportsRecycler = findViewById(R.id.errorReportsRecycler);
    }

    private void checkAdminAccess() {
        AdminUtils.checkAdminStatus(new AdminUtils.AdminStatusCallback() {
            @Override
            public void onAdminStatusResult(boolean isAdmin) {
                if (!isAdmin) {
                    Toast.makeText(SystemMonitoringActivity.this,
                        "Access denied. Admin privileges required.", Toast.LENGTH_LONG).show();
                    finish();
                } else {
                    Log.d(TAG, "Admin access confirmed for system monitoring");
                }
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Error checking admin status: " + error);
                Toast.makeText(SystemMonitoringActivity.this,
                    "Error verifying admin access: " + error, Toast.LENGTH_LONG).show();
                finish();
            }
        });
    }

    private void setupRecyclerViews() {
        systemLogs = new ArrayList<>();
        errorReports = new ArrayList<>();

        logsAdapter = new SystemLogAdapter(systemLogs);
        errorsAdapter = new SystemLogAdapter(errorReports);

        systemLogsRecycler.setLayoutManager(new LinearLayoutManager(this));
        systemLogsRecycler.setAdapter(logsAdapter);

        errorReportsRecycler.setLayoutManager(new LinearLayoutManager(this));
        errorReportsRecycler.setAdapter(errorsAdapter);
    }

    private void loadSystemData() {
        loadSystemLogs();
        loadErrorReports();
        updateSystemStatus();
    }

    private void loadSystemLogs() {
        db.collection("system_logs")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(50)
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                systemLogs.clear();
                int totalLogs = 0;
                int warnings = 0;

                for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                    Map<String, Object> data = doc.getData();
                    SystemLogEntry entry = new SystemLogEntry(
                        doc.getId(),
                        (String) data.get("level"),
                        (String) data.get("message"),
                        (String) data.get("component"),
                        data.get("timestamp") != null ? ((com.google.firebase.Timestamp) data.get("timestamp")).toDate() : new Date(),
                        (String) data.get("userId")
                    );
                    systemLogs.add(entry);
                    totalLogs++;

                    if ("WARNING".equals(entry.getLevel())) {
                        warnings++;
                    }
                }

                totalLogsText.setText(String.valueOf(totalLogs));
                warningCountText.setText(String.valueOf(warnings));
                logsAdapter.notifyDataSetChanged();
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error loading system logs", e);
                Toast.makeText(this, "Error loading system logs", Toast.LENGTH_SHORT).show();
            });
    }

    private void loadErrorReports() {
        db.collection("error_reports")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(30)
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                errorReports.clear();
                int errorCount = 0;

                for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                    Map<String, Object> data = doc.getData();
                    SystemLogEntry entry = new SystemLogEntry(
                        doc.getId(),
                        "ERROR",
                        (String) data.get("error_message"),
                        (String) data.get("component"),
                        data.get("timestamp") != null ? ((com.google.firebase.Timestamp) data.get("timestamp")).toDate() : new Date(),
                        (String) data.get("userId")
                    );
                    entry.setStackTrace((String) data.get("stack_trace"));
                    entry.setErrorCode((String) data.get("error_code"));
                    errorReports.add(entry);
                    errorCount++;
                }

                errorCountText.setText(String.valueOf(errorCount));
                errorsAdapter.notifyDataSetChanged();
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error loading error reports", e);
                Toast.makeText(this, "Error loading error reports", Toast.LENGTH_SHORT).show();
            });
    }

    private void updateSystemStatus() {
        // Check system health based on recent errors
        db.collection("error_reports")
            .whereGreaterThan("timestamp", new com.google.firebase.Timestamp(new Date(System.currentTimeMillis() - 3600000))) // Last hour
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                int recentErrors = queryDocumentSnapshots.size();
                String status;
                int statusColor;

                if (recentErrors == 0) {
                    status = "🟢 System Healthy";
                    statusColor = getResources().getColor(android.R.color.holo_green_dark);
                } else if (recentErrors <= 5) {
                    status = "🟡 Minor Issues";
                    statusColor = getResources().getColor(android.R.color.holo_orange_dark);
                } else {
                    status = "🔴 Critical Issues";
                    statusColor = getResources().getColor(android.R.color.holo_red_dark);
                }

                systemStatusText.setText(status);
                systemStatusText.setTextColor(statusColor);
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error checking system status", e);
                systemStatusText.setText("❓ Status Unknown");
                systemStatusText.setTextColor(getResources().getColor(android.R.color.darker_gray));
            });
    }

    private void setupClickListeners() {
        backButton.setOnClickListener(v -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadSystemData(); // Refresh data when activity resumes
    }
}