package com.example.med_sample;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.med_sample.data.repository.MedicationRepository;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.DatabaseError;

import java.util.ArrayList;
import java.util.List;

import android.app.AlertDialog;
import android.widget.EditText;

import java.util.Calendar;

// Add HistoryItem model
class HistoryItem {
    String id;
    String text;
    HistoryItem(String id, String text) {
        this.id = id;
        this.text = text;
    }
    @Override
    public String toString() { return text; }
}

public class HistoryActivity extends AppCompatActivity {

    private androidx.recyclerview.widget.RecyclerView historyListView;
    private HistoryRecyclerAdapter historyAdapter;
    private List<HistoryItem> historyList;
    // NEW: Active prescriptions list and adapter
    private androidx.recyclerview.widget.RecyclerView activePrescriptionsListView;
    private HistoryRecyclerAdapter activePrescriptionsAdapter;
    private List<HistoryItem> activePrescriptionsList;
    private MedicationRepository repository;
    private DatabaseReference dbRef;
    private String userId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        // Initialize repository
        repository = MedicationRepository.getInstance(this);

        // Setup bottom navigation
        BottomNavigationView bottomNa = findViewById(R.id.bottom_navigation);
        bottomNa.setOnItemSelectedListener(BottomNavigationUtil.getNavListener(this));

        // Setup back button
        View backButton = findViewById(R.id.backtodashboard_btn1h);
        backButton.setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        // Initialize ListViews and Adapters
        historyListView = findViewById(R.id.history_list_view);
        historyList = new ArrayList<>();
        historyAdapter = new HistoryRecyclerAdapter(this, historyList, new HistoryRecyclerAdapter.OnHistoryActionListener() {
            @Override
            public void onDelete(HistoryItem item, int position) {
                deleteHistoryItem(item, position);
            }
        });
        historyListView.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(this));
        historyListView.setAdapter(historyAdapter);

        // NEW: Active prescriptions ListView and Adapter
        activePrescriptionsListView = findViewById(R.id.active_prescriptions_list_view);
        activePrescriptionsList = new ArrayList<>();
        activePrescriptionsAdapter = new HistoryRecyclerAdapter(this, activePrescriptionsList, new HistoryRecyclerAdapter.OnHistoryActionListener() {
            @Override
            public void onDelete(HistoryItem item, int position) {
                deleteHistoryItem(item, position);
            }
        });
        activePrescriptionsListView.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(this));
        activePrescriptionsListView.setAdapter(activePrescriptionsAdapter);

        // Long-click on list items handled via adapter button actions; RecyclerView doesn't
        // support setOnItemLongClickListener directly.
        // Optionally, you can add a click/long-click for activePrescriptionsListView if needed

        // Initialize Firebase with enhanced debugging
        String extraUid = getIntent().getStringExtra("user_uid");
        if (extraUid != null && !extraUid.isEmpty()) {
            userId = extraUid;
        } else {
            if (FirebaseAuth.getInstance().getCurrentUser() != null) {
                userId = FirebaseAuth.getInstance().getCurrentUser().getUid();
            } else {
                userId = null;
            }
        }

        if (userId != null) {
            dbRef = FirebaseDatabase.getInstance().getReference("users").child(userId).child("history");
        } else {
            dbRef = null;
        }

        android.util.Log.d("HistoryActivity", "=== FIREBASE INITIALIZATION ===");
        android.util.Log.d("HistoryActivity", "User ID: " + userId);
        android.util.Log.d("HistoryActivity", "Database reference path: users/" + userId + "/history");
        android.util.Log.d("HistoryActivity", "Database reference: " + dbRef.toString());

        // Load history
        loadHistory();
    }

    private void loadHistory() {
        android.util.Log.d("HistoryActivity", "=== LOADING HISTORY ===");

        // Use repository to load history
        repository.getMedicationHistory(new MedicationRepository.MedicationHistoryCallback() {
            @Override
            public void onHistoryLoaded(List<String> historyItems) {
                android.util.Log.d("HistoryActivity", "Repository returned " + historyItems.size() + " history items");

                historyList.clear();

                // Create history items from the loaded strings
                for (String text : historyItems) {
                    String id = String.valueOf(text.hashCode()); // Generate an ID based on text hash
                    historyList.add(new HistoryItem(id, text));
                    android.util.Log.d("HistoryActivity", "Added repository history: " + text + " (ID: " + id + ")");
                }

                // Load from Firebase directly as well to ensure we get all history
                loadHistoryFromFirebase();
            }

            @Override
            public void onError(Exception e) {
                android.util.Log.e("HistoryActivity", "Repository error: " + e.getMessage());
                runOnUiThread(() -> {
                    Toast.makeText(HistoryActivity.this,
                        "Error loading history: " + e.getMessage(),
                        Toast.LENGTH_SHORT).show();
                    loadHistoryFromFirebase(); // Fall back to direct access
                });
            }
        });
    }

    // Enhanced: Load from Firebase and show active prescriptions separately
    private void loadHistoryFromFirebase() {
        android.util.Log.d("HistoryActivity", "Loading history from Firebase...");

        // Only load history into historyList (active prescriptions are handled separately)
        if (dbRef == null) {
            Toast.makeText(HistoryActivity.this, "No user selected and no authenticated user available.", Toast.LENGTH_LONG).show();
            return;
        }

        dbRef.get().addOnSuccessListener(snapshot -> {
            android.util.Log.d("HistoryActivity", "Firebase history snapshot exists: " + snapshot.exists());
            android.util.Log.d("HistoryActivity", "Firebase history children count: " + snapshot.getChildrenCount());

            // Load active prescriptions at the top (separate ListView)
            loadActivePrescriptions(() -> {
                historyList.clear();
                historyAdapter.notifyDataSetChanged();

                for (DataSnapshot child : snapshot.getChildren()) {
                    String id = child.getKey();
                    android.util.Log.d("HistoryActivity", "Processing Firebase history entry with key: " + id);

                    // Try to get text from different paths
                    String text = null;
                    if (child.hasChild("text")) {
                        text = child.child("text").getValue(String.class);
                        android.util.Log.d("HistoryActivity", "Found text in 'text' field: " + text);
                    } else {
                        text = child.getValue(String.class);
                        android.util.Log.d("HistoryActivity", "Found text as direct value: " + text);
                    }

                    if (id != null && text != null) {
                        // Check if this history item already exists (avoid duplicates)
                        boolean exists = false;
                        for (HistoryItem existing : historyList) {
                            if (existing.text.equals(text) || existing.id.equals(id)) {
                                exists = true;
                                android.util.Log.d("HistoryActivity", "Duplicate found, skipping: " + text);
                                break;
                            }
                        }

                        if (!exists) {
                            historyList.add(new HistoryItem(id, text));
                            android.util.Log.d("HistoryActivity", "Added Firebase history: " + text + " (ID: " + id + ")");
                        }
                    }
                }

                // Finally load medicine schedule entries as history
                loadMedicineScheduleAsHistory();
            });
        }).addOnFailureListener(e -> {
            android.util.Log.e("HistoryActivity", "Firebase history load failed: " + e.getMessage());
            String msg = e.getMessage() != null ? e.getMessage() : "Unknown error";
            if (msg.toLowerCase().contains("permission") || msg.toLowerCase().contains("denied")) {
                Toast.makeText(HistoryActivity.this,
                    "Failed to load history: Permission denied. Make sure you're signed in as an admin or update your Realtime Database rules.",
                    Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(HistoryActivity.this,
                    "Failed to load history: " + msg,
                    Toast.LENGTH_LONG).show();
            }

            // Still try to load active prescriptions
            loadActivePrescriptions(() -> {
                loadMedicineScheduleAsHistory();
            });
        });
    }

    // NEW: Load active prescriptions (medications still being taken)
    private void loadActivePrescriptions(Runnable onComplete) {
        android.util.Log.d("HistoryActivity", "loadActivePrescriptions CALLED");
        // Clear the active prescriptions list before loading
        activePrescriptionsList.clear();
        activePrescriptionsAdapter.notifyDataSetChanged();
        android.util.Log.d("HistoryActivity", "Cleared activePrescriptionsList, size now: " + activePrescriptionsList.size());

        DatabaseReference medRef = FirebaseDatabase.getInstance()
            .getReference("users").child(userId).child("medicine_schedule");

        // Get today's date
        Calendar today = Calendar.getInstance();
        String todayKey = today.get(Calendar.YEAR) + "-" +
                String.format("%02d", (today.get(Calendar.MONTH) + 1)) + "-" +
                String.format("%02d", today.get(Calendar.DAY_OF_MONTH));

        android.util.Log.d("HistoryActivity", "Today's date key: " + todayKey);

        medRef.addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
            @Override
            public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                // Use a Set to keep only one entry per unique medication name (case-insensitive, trimmed)
                java.util.HashSet<String> seenNames = new java.util.HashSet<>();
                java.util.List<HistoryItem> uniqueActiveList = new java.util.ArrayList<>();

                android.util.Log.d("HistoryActivity", "Medicine schedule snapshot exists: " + snapshot.exists());
                android.util.Log.d("HistoryActivity", "Medicine schedule children count: " + snapshot.getChildrenCount());

                // Look for medications that still have future doses (including today)
                for (com.google.firebase.database.DataSnapshot dateSnapshot : snapshot.getChildren()) {
                    String dateKey = dateSnapshot.getKey();
                    android.util.Log.d("HistoryActivity", "Checking date: " + dateKey);

                    // Check if this date is today or in the future (still active)
                    if (dateKey != null && dateKey.compareTo(todayKey) >= 0) {
                        android.util.Log.d("HistoryActivity", "Date " + dateKey + " is today or future");

                        for (com.google.firebase.database.DataSnapshot medSnapshot : dateSnapshot.getChildren()) {
                            String medId = medSnapshot.getKey();

                            // Try both field names for compatibility
                            String medName = medSnapshot.child("medicineName").getValue(String.class);
                            if (medName == null) {
                                medName = medSnapshot.child("name").getValue(String.class);
                            }

                            String intakeSchedule = medSnapshot.child("intakeSchedule").getValue(String.class);
                            Boolean isDeleted = medSnapshot.child("isDeleted").getValue(Boolean.class);
                            Boolean isCompleted = medSnapshot.child("isCompleted").getValue(Boolean.class);

                            android.util.Log.d("HistoryActivity", "Processing med: " + medName +
                                  ", Schedule: " + intakeSchedule +
                                  ", Deleted: " + isDeleted +
                                  ", Completed: " + isCompleted);

                            if (medName != null && intakeSchedule != null &&
                                (isDeleted == null || !isDeleted) &&
                                (isCompleted == null || !isCompleted)) {

                                // Normalize the full medication name: trim, collapse whitespace, lowercase
                                String normalizedMedName = medName.trim().replaceAll("\\s+", " ").toLowerCase();
                                android.util.Log.d("HistoryActivity", "Processing med: " + medName + " | Normalized: " + normalizedMedName);
                                if (!seenNames.contains(normalizedMedName)) {
                                    seenNames.add(normalizedMedName);
                                    String id = "active_" + normalizedMedName.hashCode();
                                    uniqueActiveList.add(new HistoryItem(id, medName.trim()));
                                    android.util.Log.d("HistoryActivity", "Added unique active: " + medName.trim());
                                } else {
                                    android.util.Log.d("HistoryActivity", "Duplicate active skipped: " + medName.trim());
                                }
                            }
                        }
                    } else {
                        android.util.Log.d("HistoryActivity", "Date " + dateKey + " is in the past, skipping");
                    }
                }

                android.util.Log.d("HistoryActivity", "Found " + uniqueActiveList.size() + " unique active prescriptions");

                // Add unique active prescriptions to the activePrescriptionsList
                android.util.Log.d("HistoryActivity", "About to add to activePrescriptionsList, current size: " + activePrescriptionsList.size());
                activePrescriptionsList.clear(); // Clear again, just in case
                if (uniqueActiveList.isEmpty()) {
                    activePrescriptionsList.add(new HistoryItem("no_active", "No medications should be taken"));
                    android.util.Log.d("HistoryActivity", "No active prescriptions found");
                } else {
                    activePrescriptionsList.addAll(uniqueActiveList);
                }
                android.util.Log.d("HistoryActivity", "After add, activePrescriptionsList size: " + activePrescriptionsList.size());
                activePrescriptionsAdapter.notifyDataSetChanged();
                // Log the final list contents
                StringBuilder sb = new StringBuilder();
                for (HistoryItem item : activePrescriptionsList) {
                    sb.append(item.text).append(", ");
                }
                android.util.Log.d("HistoryActivity", "Final activePrescriptionsList: [" + sb.toString() + "]");
                android.util.Log.d("HistoryActivity", "loadActivePrescriptions END");

                // Continue with loading other history
                if (onComplete != null) {
                    onComplete.run();
                }
            }

            @Override
            public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                android.util.Log.e("HistoryActivity", "Error loading active prescriptions: " + error.getMessage());
                if (onComplete != null) {
                    onComplete.run();
                }
            }
        });
    }

    // NEW: Load medicine schedule entries as history items
    private void loadMedicineScheduleAsHistory() {
        android.util.Log.d("HistoryActivity", "Loading medicine schedule as history...");

        DatabaseReference medRef = FirebaseDatabase.getInstance()
            .getReference("users").child(userId).child("medicine_schedule");

        medRef.addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
            @Override
            public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                // Use a set to avoid duplicates
                java.util.Set<String> uniqueSchedules = new java.util.HashSet<>();

                for (com.google.firebase.database.DataSnapshot dateSnapshot : snapshot.getChildren()) {
                    for (com.google.firebase.database.DataSnapshot medSnapshot : dateSnapshot.getChildren()) {
                        // Try both field names for compatibility
                        String medName = medSnapshot.child("medicineName").getValue(String.class);
                        if (medName == null) {
                            medName = medSnapshot.child("name").getValue(String.class);
                        }

                        String intakeSchedule = medSnapshot.child("intakeSchedule").getValue(String.class);
                        Boolean isDeleted = medSnapshot.child("isDeleted").getValue(Boolean.class);

                        if (medName != null && intakeSchedule != null &&
                            (isDeleted == null || !isDeleted)) {
                            String scheduleText = medName + " " + intakeSchedule;
                            uniqueSchedules.add(scheduleText);
                        }
                    }
                }

                android.util.Log.d("HistoryActivity", "Found " + uniqueSchedules.size() + " unique schedule entries");
                android.util.Log.d("HistoryActivity", "Current history list size before adding schedules: " + historyList.size());

                // Only add schedule entries that don't already exist as active prescriptions or history
                int addedCount = 0;
                for (String scheduleText : uniqueSchedules) {
                    String id = "schedule_" + scheduleText.hashCode();

                    // Check if this schedule already exists in any form
                    boolean alreadyExists = false;
                    for (HistoryItem item : historyList) {
                        String itemTextClean = item.text
                            .replace(" (From Schedule)", "")
                            .replace(" (ACTIVE)", "")
                            .trim();

                        if (item.text.equals(scheduleText) ||
                            item.text.equals(scheduleText + " (From Schedule)") ||
                            item.text.equals(scheduleText + " (ACTIVE)") ||
                            itemTextClean.equals(scheduleText)) {
                            alreadyExists = true;
                            android.util.Log.d("HistoryActivity", "Schedule already exists in some form: " + scheduleText);
                            break;
                        }
                    }

                    // SKIP adding (From Schedule) entries to avoid duplicates
                    // if (!alreadyExists) {
                    //     android.util.Log.d("HistoryActivity", "Adding schedule entry: " + scheduleText);
                    //     historyList.add(new HistoryItem(id, scheduleText + " (From Schedule)"));
                    //     addedCount++;
                    // }
                }

                android.util.Log.d("HistoryActivity", "Added " + addedCount + " new schedule entries");
                android.util.Log.d("HistoryActivity", "Final history list size: " + historyList.size());

                runOnUiThread(() -> {
                    historyAdapter.notifyDataSetChanged();
                });
            }

            @Override
            public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                android.util.Log.e("HistoryActivity", "Error loading medicine schedule: " + error.getMessage());
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        android.util.Log.d("HistoryActivity", "=== ACTIVITY RESUMED - RELOADING HISTORY ===");

        // Clear the list completely and reload everything
        historyList.clear();
        historyAdapter.notifyDataSetChanged();

        // Reload history completely
        loadHistory();
    }

    private void showHistoryOptionsDialog(HistoryItem historyItem, int position) {
        String[] options = {"Edit", "Delete"};
        new AlertDialog.Builder(this)
            .setTitle("History Options")
            .setItems(options, (dialog, which) -> {
                if (which == 0) {
                    showEditHistoryDialog(historyItem, position);
                } else if (which == 1) {
                    deleteHistoryItem(historyItem, position);
                }
            })
            .show();
    }

    private void showEditHistoryDialog(HistoryItem historyItem, int position) {
        EditText input = new EditText(this);
        input.setText(historyItem.text);
        new AlertDialog.Builder(this)
            .setTitle("Edit History")
            .setView(input)
            .setPositiveButton("Save", (dialog, which) -> {
                String newText = input.getText().toString();
                if (!newText.isEmpty()) {
                    updateHistoryItem(historyItem, newText, position);
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void updateHistoryItem(HistoryItem historyItem, String newText, int position) {
        dbRef.child(historyItem.id).child("text").setValue(newText).addOnSuccessListener(aVoid -> {
            historyItem.text = newText;
            historyAdapter.notifyDataSetChanged();
        });
    }

    private void deleteHistoryItem(HistoryItem historyItem, int position) {
        try {
            // * Validate input
            if (historyItem == null) {
                Toast.makeText(this, "Error: Invalid item to delete", Toast.LENGTH_LONG).show();
                return;
            }

            // Check entry type first
            if (historyItem.id.startsWith("header_") || historyItem.id.equals("no_active")) {
                // Don't allow deletion of headers
                Toast.makeText(this, "Cannot delete header items", Toast.LENGTH_SHORT).show();
                return;
            }

            // * Determine which list this item belongs to by checking both lists
            // Since adapters might pass different object instances, check by content
            boolean isFromActiveList = false;
            int activeListIndex = -1;
            if (activePrescriptionsList != null) {
                for (int i = 0; i < activePrescriptionsList.size(); i++) {
                    HistoryItem item = activePrescriptionsList.get(i);
                    if (item != null && (item == historyItem || 
                        (item.id.equals(historyItem.id) && item.text.equals(historyItem.text)))) {
                        isFromActiveList = true;
                        activeListIndex = i;
                        break;
                    }
                }
            }
            
            boolean isFromHistoryList = false;
            int historyListIndex = -1;
            if (historyList != null) {
                for (int i = 0; i < historyList.size(); i++) {
                    HistoryItem item = historyList.get(i);
                    if (item != null && (item == historyItem || 
                        (item.id.equals(historyItem.id) && item.text.equals(historyItem.text)))) {
                        isFromHistoryList = true;
                        historyListIndex = i;
                        break;
                    }
                }
            }
            
            // * Use the correct position based on which list contains the item
            // Priority: if in active list, use active list position; otherwise use provided position
            int actualActivePosition = isFromActiveList && activeListIndex >= 0 ? activeListIndex : -1;
            int actualHistoryPosition = isFromHistoryList && historyListIndex >= 0 ? historyListIndex : position;

            // Check if this is a virtual entry from schedule or a real history entry
            boolean isScheduleEntry = historyItem.text.contains("(From Schedule)");
            boolean isScheduleGeneratedId = historyItem.id.startsWith("schedule_");
            boolean isActiveEntry = historyItem.text.contains("(ACTIVE)") || historyItem.id.startsWith("active_");

            // * Show toast for debugging
            Toast.makeText(this, "Deleting: " + historyItem.text.substring(0, Math.min(20, historyItem.text.length())) + "...", Toast.LENGTH_SHORT).show();

            if (isActiveEntry || isFromActiveList) {
                // This is an active prescription - ask if user wants to stop the medication
                String cleanText = historyItem.text.replace(" (ACTIVE)", "").trim();
                
                // * Make final copies for use in lambda expressions
                final boolean finalIsFromHistoryList = isFromHistoryList;
                final int finalActualHistoryPosition = actualHistoryPosition;

                new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Stop Active Medication")
                    .setMessage("Do you want to stop taking " + cleanText + "?")
                    .setPositiveButton("Stop Medication", (dialog, which) -> {
                        try {
                            // * Delete from schedule - will reload active prescriptions when done
                            deleteSchedulesByHistoryTextAndReload(cleanText, () -> {
                                // * Also remove from historyList if it exists there
                                runOnUiThread(() -> {
                                    try {
                                        if (finalIsFromHistoryList && finalActualHistoryPosition >= 0 && 
                                            finalActualHistoryPosition < historyList.size()) {
                                            historyList.remove(finalActualHistoryPosition);
                                            if (historyAdapter != null) {
                                                historyAdapter.notifyDataSetChanged();
                                            }
                                        } else if (finalIsFromHistoryList && historyList != null) {
                                            // Try to remove by object/content match
                                            for (int i = historyList.size() - 1; i >= 0; i--) {
                                                HistoryItem item = historyList.get(i);
                                                if (item != null && item.id.equals(historyItem.id) && 
                                                    item.text.equals(historyItem.text)) {
                                                    historyList.remove(i);
                                                    if (historyAdapter != null) {
                                                        historyAdapter.notifyDataSetChanged();
                                                    }
                                                    break;
                                                }
                                            }
                                        }
                                        Toast.makeText(this, "Active medication stopped", Toast.LENGTH_SHORT).show();
                                    } catch (Exception e) {
                                        Toast.makeText(this, "Error updating history list: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                    }
                                });
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> {
                                Toast.makeText(this, "Error deleting active medication: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            });
                            android.util.Log.e("HistoryDelete", "Error deleting active medication", e);
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();

        } else if (isScheduleEntry || isScheduleGeneratedId) {
            // This is a virtual entry generated from medicine schedule
            // Only delete from medicine schedule, not from history database
            Toast.makeText(this, "Deleting schedule entry...", Toast.LENGTH_SHORT).show();

            // * Make final copies for use in lambda expressions
            final boolean finalIsFromHistoryList2 = isFromHistoryList;
            final int finalActualHistoryPosition2 = actualHistoryPosition;

            try {
                deleteSchedulesByHistoryText(historyItem.text);

                // * Remove from local list with bounds checking using correct position
                runOnUiThread(() -> {
                    try {
                        boolean removed = false;
                        // Try removing from historyList first
                        if (finalIsFromHistoryList2 && finalActualHistoryPosition2 >= 0 && 
                            finalActualHistoryPosition2 < historyList.size()) {
                            historyList.remove(finalActualHistoryPosition2);
                            removed = true;
                            if (historyAdapter != null) {
                                historyAdapter.notifyDataSetChanged();
                            }
                        } else if (historyList != null) {
                            // Try to remove by object/content match
                            for (int i = historyList.size() - 1; i >= 0; i--) {
                                HistoryItem item = historyList.get(i);
                                if (item != null && item.id.equals(historyItem.id) && 
                                    item.text.equals(historyItem.text)) {
                                    historyList.remove(i);
                                    removed = true;
                                    if (historyAdapter != null) {
                                        historyAdapter.notifyDataSetChanged();
                                    }
                                    break;
                                }
                            }
                        }
                        
                        if (removed) {
                            Toast.makeText(this, "Medicine schedule deleted", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(this, "Error: Item not found in list", Toast.LENGTH_LONG).show();
                        }
                    } catch (Exception e) {
                        Toast.makeText(this, "Error updating list: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        android.util.Log.e("HistoryDelete", "Error removing from list", e);
                    }
                });
            } catch (Exception e) {
                Toast.makeText(this, "Error deleting schedule: " + e.getMessage(), Toast.LENGTH_LONG).show();
                android.util.Log.e("HistoryDelete", "Error deleting schedule entry", e);
            }

        } else {
            // This is a real history entry stored in Firebase history database
            Toast.makeText(this, "Checking history entry...", Toast.LENGTH_SHORT).show();

            // * Validate Firebase reference
            if (dbRef == null) {
                Toast.makeText(this, "Error: Database not available", Toast.LENGTH_LONG).show();
                return;
            }

            // First test if we can read from Firebase to verify connectivity
            dbRef.child(historyItem.id).get().addOnSuccessListener(dataSnapshot -> {
                boolean exists = dataSnapshot.exists();
                Toast.makeText(this, "Entry " + (exists ? "found" : "not found") + " in database", Toast.LENGTH_SHORT).show();

                // Ask user if they want to also delete corresponding medication schedule
                new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Delete History Entry")
                    .setMessage("Do you also want to delete the corresponding medication schedule?")
                    .setPositiveButton("Delete Both", (dialog, which) -> {
                        Toast.makeText(this, "Deleting history and schedule...", Toast.LENGTH_SHORT).show();
                        performFirebaseDeletion(historyItem, position, true);
                    })
                    .setNegativeButton("History Only", (dialog, which) -> {
                        Toast.makeText(this, "Deleting history only...", Toast.LENGTH_SHORT).show();
                        performFirebaseDeletion(historyItem, position, false);
                    })
                    .setNeutralButton("Cancel", null)
                    .show();

            }).addOnFailureListener(e -> {
                runOnUiThread(() -> {
                    Toast.makeText(this, "Cannot access Firebase: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
                android.util.Log.e("HistoryDelete", "Cannot read from Firebase: " + e.getMessage());
            });
        }
        } catch (Exception e) {
            Toast.makeText(this, "Error in deletion: " + e.getMessage(), Toast.LENGTH_LONG).show();
            android.util.Log.e("HistoryDelete", "Error in deleteHistoryItem", e);
        }
    }

    // * Separate method for Firebase deletion with enhanced error handling
    private void performFirebaseDeletion(HistoryItem historyItem, int position, boolean alsoDeleteSchedule) {
        try {
            // * Validate inputs
            if (historyItem == null) {
                Toast.makeText(this, "Error: Invalid item", Toast.LENGTH_LONG).show();
                return;
            }

            if (dbRef == null) {
                Toast.makeText(this, "Error: Database not available", Toast.LENGTH_LONG).show();
                return;
            }

            Toast.makeText(this, "Deleting from Firebase...", Toast.LENGTH_SHORT).show();

            // Try to delete from Firebase
            dbRef.child(historyItem.id).removeValue()
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Firebase deletion successful", Toast.LENGTH_SHORT).show();

                    if (alsoDeleteSchedule) {
                        try {
                            deleteSchedulesByHistoryText(historyItem.text);
                        } catch (Exception e) {
                            runOnUiThread(() -> {
                                Toast.makeText(this, "Schedule deletion error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            });
                            android.util.Log.e("HistoryDelete", "Error deleting schedule", e);
                        }
                    }

                    // * Remove from local list with bounds checking
                    runOnUiThread(() -> {
                        try {
                            if (historyList != null && position >= 0 && position < historyList.size()) {
                                historyList.remove(position);
                                if (historyAdapter != null) {
                                    historyAdapter.notifyDataSetChanged();
                                }

                                String message = alsoDeleteSchedule ?
                                    "History entry and medication schedule deleted" :
                                    "History entry deleted";
                                Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                            } else if (historyList != null) {
                                // Try to remove by object reference
                                if (historyList.remove(historyItem)) {
                                    if (historyAdapter != null) {
                                        historyAdapter.notifyDataSetChanged();
                                    }
                                    String message = alsoDeleteSchedule ?
                                        "History entry and medication schedule deleted" :
                                        "History entry deleted";
                                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                                } else {
                                    Toast.makeText(this, "Error: Item not found in list", Toast.LENGTH_LONG).show();
                                }
                            }
                        } catch (Exception e) {
                            Toast.makeText(this, "Error updating list: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            android.util.Log.e("HistoryDelete", "Error removing from list", e);
                        }
                    });
                })
                .addOnFailureListener(e -> {
                    runOnUiThread(() -> {
                        Toast.makeText(this, "Failed to delete from Firebase: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
                    android.util.Log.e("HistoryDelete", "Firebase deletion failed", e);
                });
        } catch (Exception e) {
            Toast.makeText(this, "Error in Firebase deletion: " + e.getMessage(), Toast.LENGTH_LONG).show();
            android.util.Log.e("HistoryDelete", "Error in performFirebaseDeletion", e);
        }
    }

    // * Wrapper method that deletes and reloads active prescriptions
    private void deleteSchedulesByHistoryTextAndReload(String historyText, Runnable onComplete) {
        deleteSchedulesByHistoryText(historyText);
        // * Reload active prescriptions after a short delay to allow Firebase to update
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            loadActivePrescriptions(() -> {
                if (onComplete != null) {
                    onComplete.run();
                }
            });
        }, 500); // 500ms delay to allow Firebase operations to complete
    }

    private void deleteSchedulesByHistoryText(String historyText) {
        android.util.Log.d("HistoryDelete", "=== DELETING FROM HISTORY ===");
        android.util.Log.d("HistoryDelete", "History text: " + historyText);

        // Clean the history text (remove "(From Schedule)" suffix if present)
        String cleanText = historyText.replace(" (From Schedule)", "").trim();
        android.util.Log.d("HistoryDelete", "Cleaned text: " + cleanText);

        // * ENHANCED PARSING: Extract medications from various history formats
        java.util.List<String> medicineNames = new java.util.ArrayList<>();
        String intakeSchedule = "";

        // * Format 1: "medications:" field (e.g., "Name: ... medications: fe sorp, tab ascorbic acid, 500mg")
        if (cleanText.toLowerCase().contains("medications:")) {
            String lowerText = cleanText.toLowerCase();
            int medIndex = lowerText.indexOf("medications:");
            String medsSection = cleanText.substring(medIndex + "medications:".length()).trim();
            
            // Extract schedule info if present
            if (medsSection.contains(" twice a day") || medsSection.contains(" thrice a day") || 
                medsSection.contains(" once a day") || medsSection.contains(" three times a day")) {
                java.util.regex.Pattern schedulePattern = java.util.regex.Pattern.compile(
                    "(twice|thrice|three times|once|\\d+x|\\d+ times?)\\s+(a\\s+)?day.*?for\\s+(\\d+)\\s+(day|days|week|weeks)");
                java.util.regex.Matcher schedMatcher = schedulePattern.matcher(medsSection);
                if (schedMatcher.find()) {
                    intakeSchedule = schedMatcher.group(0).trim();
                    medsSection = medsSection.substring(0, schedMatcher.start()).trim();
                }
            }
            
            // Split medications by comma and clean each one
            String[] medParts = medsSection.split(",");
            for (String med : medParts) {
                med = med.trim();
                if (!med.isEmpty()) {
                    // Remove prefixes like "tab", "cap", "drops", etc. but keep dosage
                    med = med.replaceAll("^(tab|tablet|capsule|cap|drop|drops)\\s+", "");
                    
                    // * Skip if this is ONLY a dosage amount (like "500mg" or "100mg/ml") without medication name
                    if (med.matches("^\\d+\\s*(mg|ml|g|mcg|microgram|gram|tablet|tablets|capsule|capsules)(\\/\\d+\\s*(mg|ml))?$")) {
                        android.util.Log.d("HistoryDelete", "Skipping dosage-only token: '" + med + "'");
                        continue;
                    }
                    
                    // Extract medication name (remove dosage if at end, but keep it if integrated)
                    med = med.replaceAll("\\s+(\\d+\\s*(mg|ml|g|tablet|tablets|capsule|capsules))$", " $1");
                    
                    // * Final check: skip if it's still just numbers/units
                    if (med.matches("^\\d+.*")) {
                        android.util.Log.d("HistoryDelete", "Skipping numeric-only token: '" + med + "'");
                        continue;
                    }
                    
                    medicineNames.add(med);
                }
            }
        }
        
        // * Format 2: Direct medication format "MedicineName schedule info"
        if (medicineNames.isEmpty()) {
            if (cleanText.contains(" twice a day") || cleanText.contains(" thrice a day") || 
                cleanText.contains(" once a day") || cleanText.contains(" three times a day")) {
                java.util.regex.Pattern medPattern = java.util.regex.Pattern.compile(
                    "^([^:]+?)\\s+(twice|thrice|three times|once|\\d+x|\\d+ times?)\\s+(a\\s+)?day.*");
                java.util.regex.Matcher medMatcher = medPattern.matcher(cleanText);
                if (medMatcher.find()) {
                    String medName = medMatcher.group(1).trim();
                    // Remove metadata prefixes
                    medName = medName.replaceAll("(?i)^(name|age|gender|weight|date|patient|medications?)\\s*:?\\s*", "");
                    if (!medName.isEmpty()) {
                        medicineNames.add(medName);
                    }
                    intakeSchedule = medMatcher.group(0).substring(medMatcher.group(1).length()).trim();
                }
            } else {
                // Fallback: try to extract first meaningful word(s) before metadata
                String[] words = cleanText.split("\\s+");
                java.util.List<String> nameWords = new java.util.ArrayList<>();
                for (String word : words) {
                    String lowerWord = word.toLowerCase().replaceAll("[:;]", "");
                    if (!lowerWord.matches("^(name|age|gender|weight|date|patient|medications?|no|fe)$")) {
                        nameWords.add(word.replaceAll("[:;]", ""));
                    } else if (lowerWord.equals("medications") || lowerWord.equals("medication")) {
                        break; // Stop at medications marker
                    }
                }
                if (!nameWords.isEmpty()) {
                    medicineNames.add(String.join(" ", nameWords));
                }
            }
        }

        android.util.Log.d("HistoryDelete", "Parsed medicine names: " + medicineNames);
        android.util.Log.d("HistoryDelete", "Parsed schedule: '" + intakeSchedule + "'");

        if (medicineNames.isEmpty()) {
            android.util.Log.e("HistoryDelete", "Could not parse medicine names from: " + cleanText);
            return;
        }

        // Make variables final for use in Firebase callback
        final java.util.List<String> finalMedicineNames = medicineNames;
        final String finalIntakeSchedule = intakeSchedule;

        DatabaseReference medRef = FirebaseDatabase.getInstance().getReference("users").child(userId).child("medicine_schedule");
        medRef.addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
            @Override
            public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                final int[] deletedCount = {0}; // Use array for effectively final
                java.util.List<String> deletedEntries = new java.util.ArrayList<>();

                for (com.google.firebase.database.DataSnapshot dateSnapshot : snapshot.getChildren()) {
                    String dateKey = dateSnapshot.getKey();
                    for (com.google.firebase.database.DataSnapshot medSnapshot : dateSnapshot.getChildren()) {
                        String medId = medSnapshot.getKey();

                        // Try both field names for compatibility
                        String medName = medSnapshot.child("medicineName").getValue(String.class);
                        if (medName == null) {
                            medName = medSnapshot.child("name").getValue(String.class);
                        }

                        String medIntake = medSnapshot.child("intakeSchedule").getValue(String.class);

                        // * Enhanced matching: Check if schedule medicine name matches ANY parsed medication name
                        boolean nameMatches = false;
                        if (medName != null) {
                            String medNameLower = medName.toLowerCase().trim();
                            for (String parsedName : finalMedicineNames) {
                                String parsedLower = parsedName.toLowerCase().trim();
                                
                                // * Skip if parsed name is just a dosage (safety check)
                                if (parsedLower.matches("^\\d+\\s*(mg|ml|g|mcg).*")) {
                                    android.util.Log.d("HistoryDelete", "Skipping dosage-only match: '" + parsedLower + "'");
                                    continue;
                                }
                                
                                // * Flexible matching: exact match, contains, or medication token match
                                // But be stricter: don't match if parsed name is just a number/unit
                                boolean isExactMatch = medNameLower.equals(parsedLower);
                                boolean isContainsMatch = medNameLower.contains(parsedLower) && parsedLower.length() > 3; // At least 4 chars
                                boolean isTokenMatch = matchesMedicationToken(medNameLower, parsedLower);
                                
                                if (isExactMatch || isContainsMatch || isTokenMatch) {
                                    nameMatches = true;
                                    android.util.Log.d("HistoryDelete", "✓ Name match: '" + medName + "' matches '" + parsedName + "' (exact: " + isExactMatch + ", contains: " + isContainsMatch + ", token: " + isTokenMatch + ")");
                                    break;
                                }
                            }
                        }
                        
                        // * Schedule matching: more flexible
                        boolean scheduleMatches = finalIntakeSchedule.isEmpty();
                        if (!finalIntakeSchedule.isEmpty() && medIntake != null) {
                            String medIntakeLower = medIntake.toLowerCase();
                            String schedLower = finalIntakeSchedule.toLowerCase();
                            scheduleMatches = medIntakeLower.contains(schedLower) || schedLower.contains(medIntakeLower) ||
                                // Match frequency patterns
                                (medIntakeLower.contains("thrice") && schedLower.contains("three")) ||
                                (medIntakeLower.contains("three times") && schedLower.contains("thrice"));
                        }

                        android.util.Log.d("HistoryDelete", "Checking: '" + medName + "' vs " + finalMedicineNames + 
                            " (match: " + nameMatches + ") AND '" + medIntake + "' vs '" + finalIntakeSchedule + 
                            "' (match: " + scheduleMatches + ")");

                        if (nameMatches && scheduleMatches) {
                            android.util.Log.d("HistoryDelete", "✓ Deleting: " + medId + " (" + medName + " - " + medIntake + ")");
                            medSnapshot.getRef().child("isDeleted").setValue(true);
                            deletedCount[0]++;
                            deletedEntries.add(dateKey + "/" + medId);
                        }
                    }
                }
                android.util.Log.d("HistoryDelete", "Total deleted from schedule: " + deletedCount[0]);
                android.util.Log.d("HistoryDelete", "Deleted entries: " + deletedEntries);

                if (deletedCount[0] > 0) {
                    runOnUiThread(() -> {
                        Toast.makeText(HistoryActivity.this,
                            "Deleted " + deletedCount[0] + " medicine schedule entries",
                            Toast.LENGTH_SHORT).show();
                    });
                }
            }
            @Override
            public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                android.util.Log.e("HistoryDelete", "Error deleting from schedule: " + error.getMessage());
            }
        });
    }

    /**
     * * Helper method to match medication names using common medication tokens
     * Handles cases like "fe sorp" matching "Ferrous", "ascorbic acid" matching "Ascorbic Acid", etc.
     */
    private boolean matchesMedicationToken(String scheduleName, String historyName) {
        // Common medication abbreviations and their full names
        java.util.Map<String, String> medAbbrevs = new java.util.HashMap<>();
        medAbbrevs.put("fe", "ferrous");
        medAbbrevs.put("ascorbic", "vitamin c");
        medAbbrevs.put("tab", "");
        medAbbrevs.put("cap", "");
        medAbbrevs.put("drops", "");
        
        // Normalize both names
        String schedule = scheduleName.replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\s+", " ");
        String history = historyName.replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\s+", " ");
        
        // Check if key tokens match
        String[] scheduleWords = schedule.split("\\s+");
        String[] historyWords = history.split("\\s+");
        
        for (String sWord : scheduleWords) {
            if (sWord.length() < 3) continue; // Skip short words
            for (String hWord : historyWords) {
                if (hWord.length() < 3) continue;
                // Check if words match or one contains the other
                if (sWord.equals(hWord) || sWord.startsWith(hWord) || hWord.startsWith(sWord)) {
                    return true;
                }
                // Check abbreviations
                String expanded = medAbbrevs.get(sWord);
                if (expanded != null && !expanded.isEmpty() && hWord.contains(expanded)) {
                    return true;
                }
                expanded = medAbbrevs.get(hWord);
                if (expanded != null && !expanded.isEmpty() && sWord.contains(expanded)) {
                    return true;
                }
            }
        }
        return false;
    }
}