package com.example.med_sample;

import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CalendarView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.app.NotificationManager;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.example.med_sample.fragments.profile;
import com.example.med_sample.services.MedicationReminderService;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Collections;

import com.example.med_sample.data.repository.MedicationRepository;
import com.example.med_sample.data.model.Medication;
import com.example.med_sample.utils.TimeUtils;

public class MedicinescheduleActivity extends AppCompatActivity {
    private CalendarView calendarView;
    private MedicationRepository repository;
    private String selectedDate;
    private LinearLayout scheduleContainer;
    private List<Medication> medicineSchedules;
    private FrameLayout fragmentContainer;
    private View mainContent;
    private float startX;
    private static final float SWIPE_THRESHOLD = 100;

    // Handler for periodic medication checking
    private android.os.Handler medicationCheckHandler;
    private Runnable medicationCheckRunnable;
    private boolean isActivityActive = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_medicineschedule);

        // Sync trusted time (NTP/Firebase) on app launch
        TimeUtils.syncTrustedTime(getApplicationContext(), null);

        // Check authentication
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            Log.e("MedicineSchedule", "User not authenticated - redirecting to login");
            // Redirect to login screen
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        // Request notification permission for Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
            }
        }

        // Initialize repository
        repository = MedicationRepository.getInstance(this);

        // Auto-sync: clear all local medications, then sync from Firebase
        String userId = FirebaseAuth.getInstance().getCurrentUser().getUid();
        repository.deleteAllMedicationsForUser(userId);
        repository.syncFromFirebase();

        // Start the reminder service
        Intent serviceIntent = new Intent(this, MedicationReminderService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }

        // Initialize UI components
        initializeUI();

        // Set initial date to today
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(com.example.med_sample.utils.TimeUtils.getCorrectedTimeMillis());
        selectedDate = calendar.get(Calendar.YEAR) + "-" +
                String.format("%02d", (calendar.get(Calendar.MONTH) + 1)) + "-" +
                String.format("%02d", calendar.get(Calendar.DAY_OF_MONTH));

        // Load today's schedule initially
        loadMedicineSchedulesForDate(selectedDate);

        // Handle intent extras for notification actions
        handleNotificationIntents();

        // Add test button for quick medication entry
        // addTestMedicationButton(); // Disabled test medication adder
    }

    private void handleNotificationIntents() {
        Intent intent = getIntent();
        if (intent != null) {
            // Handle "Mark as Taken" action from notification
            String markAsTaken = intent.getStringExtra("mark_as_taken");
            if (markAsTaken != null) {
                String medicationName = intent.getStringExtra("medication_name");
                markMedicineAsTaken(markAsTaken);
                Toast.makeText(this, (medicationName != null ? medicationName : "Medication") + " marked as taken", Toast.LENGTH_LONG).show();
                return;
            }

            // Handle "Show Modal" action from notification
            String showModalFor = intent.getStringExtra("show_modal_for_medication");
            if (showModalFor != null) {
                String medicationName = intent.getStringExtra("medication_name");
                String medicationTime = intent.getStringExtra("medication_time");

                // Delay showing modal to ensure activity is fully loaded
                new android.os.Handler().postDelayed(() -> {
                    // Try to find the medication in loaded list first
                    Medication targetMedication = null;
                    for (Medication med : medicineSchedules) {
                        if (med.getId().equals(showModalFor)) {
                            targetMedication = med;
                            break;
                        }
                    }

                    if (targetMedication != null) {
                        showEnhancedMedicationModal(targetMedication);
                    } else if (medicationName != null && medicationTime != null) {
                        // Fallback to basic dialog if medication not found
                        showBasicMedicationDialog(medicationName, medicationTime, showModalFor);
                    }
                }, 1000);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        isActivityActive = true;
        startPeriodicMedicationCheck();
        Log.d("MedicationModal", "Activity resumed - starting periodic checks");
        android.util.Log.d("MedicinescheduleActivity", "=== ACTIVITY RESUMED - CHECKING UPCOMING MEDICATIONS ===");
        showUpcomingMedicationsModal();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleNotificationIntents();
    }

    @Override
    protected void onPause() {
        super.onPause();
        isActivityActive = false;
        stopPeriodicMedicationCheck();
        Log.d("MedicationModal", "Activity paused - stopping periodic checks");
    }

    private void initializeUI() {
        fragmentContainer = findViewById(R.id.fragment_container);
        mainContent = findViewById(R.id.header_layout_schedule_back);

        ImageView backButton = findViewById(R.id.backtodashboard_btn1h);
        backButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(MedicinescheduleActivity.this, Dashboard_main.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                finish();
            }
        });

        BottomNavigationView bottomNa = findViewById(R.id.bottom_navigation);
        bottomNa.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                // Go to Dashboard
                Intent intent = new Intent(this, Dashboard_main.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                finish();
                return true;
            } else if (itemId == R.id.nav_profile) {
                // Go to Profile
                Intent intent = new Intent(this, Dashboard_main.class);
                intent.putExtra("open_profile", true);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                finish();
                return true;
            } else if (itemId == R.id.nav_scan) {
                // Go to Scan
                Intent intent = new Intent(this, Dashboard_main.class);
                intent.putExtra("open_scan", true);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                finish();
                return true;
            }
            return false;
        });

        // Set the selected item to none since we're in the schedule activity
        bottomNa.setSelectedItemId(-1);

        calendarView = findViewById(R.id.calendarView);
        scheduleContainer = findViewById(R.id.schedule_container);

        // Add test button for modal dialog testing (DEBUG ONLY)
        android.widget.Button testButton = new android.widget.Button(this);
        testButton.setText("Create Test Medications");
        testButton.setOnClickListener(v -> {
            createTestMedications();
            // Refresh the current date after creating test data
            new android.os.Handler().postDelayed(() -> {
                loadMedicineSchedulesForDate(selectedDate);
            }, 2000);
        });

        // Add the test button to the schedule container
        LinearLayout testButtonContainer = new LinearLayout(this);
        testButtonContainer.setOrientation(LinearLayout.HORIZONTAL);
        testButtonContainer.setPadding(20, 10, 20, 10);
        testButtonContainer.addView(testButton);

        if (scheduleContainer instanceof LinearLayout) {
            ((LinearLayout) scheduleContainer).addView(testButtonContainer, 0);
        }

        medicineSchedules = new ArrayList<>();

        calendarView.setOnDateChangeListener((view, year, month, dayOfMonth) -> {
            selectedDate = year + "-" + String.format("%02d", (month + 1)) + "-" + String.format("%02d", dayOfMonth);
            loadMedicineSchedulesForDate(selectedDate);
        });
    }

    private void showMainContent() {
        fragmentContainer.setVisibility(View.GONE);
        mainContent.setVisibility(View.VISIBLE);
        calendarView.setVisibility(View.VISIBLE);
        scheduleContainer.setVisibility(View.VISIBLE);
    }

    private void loadMedicineSchedulesForDate(String date) {
        Log.d("Schedule", "=== LOADING SCHEDULES FOR DATE: " + date + " ===");

        // Clear existing schedules first
        scheduleContainer.removeAllViews();
        medicineSchedules.clear();

        // Load directly from Firebase to match our unified saving approach
        FirebaseDatabase database = FirebaseDatabase.getInstance();
        DatabaseReference medRef = database.getReference("users")
                .child(FirebaseAuth.getInstance().getCurrentUser().getUid())
                .child("medicine_schedule")
                .child(date);

        medRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                List<Medication> medications = new ArrayList<>();

                Log.d("Schedule", "Firebase response - exists: " + dataSnapshot.exists() +
                        ", children count: " + dataSnapshot.getChildrenCount());

                for (DataSnapshot medSnapshot : dataSnapshot.getChildren()) {
                    String medId = medSnapshot.getKey();

                    // Try both field names for compatibility
                    String medicineName = medSnapshot.child("medicineName").getValue(String.class);
                    if (medicineName == null) {
                        medicineName = medSnapshot.child("name").getValue(String.class);
                    }

                    String intakeSchedule = medSnapshot.child("intakeSchedule").getValue(String.class);
                    Object timeObj = medSnapshot.child("time").getValue();
                    Object durationObj = medSnapshot.child("durationInDays").getValue();
                    Boolean isDeleted = medSnapshot.child("isDeleted").getValue(Boolean.class);
                    Boolean isCompleted = medSnapshot.child("isCompleted").getValue(Boolean.class);

                    Log.d("Schedule", "Processing entry - ID: " + medId +
                            ", Name: " + medicineName +
                            ", Schedule: " + intakeSchedule +
                            ", Time: " + timeObj +
                            ", Duration: " + durationObj +
                            ", Deleted: " + isDeleted);

                    if (medicineName != null && intakeSchedule != null) {
                        long time = 0;
                        if (timeObj instanceof Long) {
                            time = (Long) timeObj;
                        } else if (timeObj instanceof String) {
                            try {
                                time = Long.parseLong((String) timeObj);
                            } catch (NumberFormatException e) {
                                time = TimeUtils.getCorrectedTimeMillis();
                            }
                        }

                        int duration = 7; // Default
                        if (durationObj instanceof Long) {
                            duration = ((Long) durationObj).intValue();
                        } else if (durationObj instanceof Integer) {
                            duration = (Integer) durationObj;
                        } else if (durationObj instanceof String) {
                            try {
                                duration = Integer.parseInt((String) durationObj);
                            } catch (NumberFormatException e) {
                                duration = 7;
                            }
                        }

                        // Create medication object
                        Medication medication = new Medication(medId, medicineName, intakeSchedule, time, duration);
                        medication.setDate(date);
                        medication.setDeleted(isDeleted != null ? isDeleted : false);
                        medication.setCompleted(isCompleted != null ? isCompleted : false);

                        // Only add if not deleted
                        if (!medication.isDeleted()) {
                            medications.add(medication);
                            Log.d("Schedule", "✓ Added medication: " + medicineName + " at " +
                                    new java.util.Date(time) + " for " + duration + " days");
                        }
                    }
                }

                Log.d("Schedule", "Total medications loaded: " + medications.size());

                runOnUiThread(() -> {
                    TextView emptyScheduleText = findViewById(R.id.empty_schedule_text);
                    androidx.core.widget.NestedScrollView scheduleScrollView = findViewById(R.id.schedule_scroll_view);

                    medicineSchedules.clear();
                    medicineSchedules.addAll(medications);

                    if (!medications.isEmpty()) {
                        Log.d("Schedule", "Showing " + medications.size() + " schedules");
                        emptyScheduleText.setVisibility(View.GONE);
                        scheduleScrollView.setVisibility(View.VISIBLE);

                        // Sort medications by time
                        Collections.sort(medications, (m1, m2) -> {
                            long time1 = m1.getTime();
                            long time2 = m2.getTime();
                            return Long.compare(time1, time2);
                        });

                        // Create cards for each medication
                        for (Medication medication : medications) {
                            createScheduleCard(medication);
                        }
                        // Call checkPendingMedications to show modal if needed
                        checkPendingMedications();
                    } else {
                        Log.d("Schedule", "No schedules to show");
                        emptyScheduleText.setVisibility(View.VISIBLE);
                        scheduleScrollView.setVisibility(View.GONE);
                    }
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError databaseError) {
                Log.e("Schedule", "Firebase cancelled: " + databaseError.getMessage());
                runOnUiThread(() -> {
                    Toast.makeText(MedicinescheduleActivity.this,
                            "Failed to load schedules: " + databaseError.getMessage(),
                            Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void createScheduleCard(Medication medication) {
        CardView card = new CardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        cardParams.setMargins(16, 8, 16, 8);
        card.setLayoutParams(cardParams);
        card.setRadius(8);
        card.setCardElevation(4);

        // Card content
        LinearLayout cardContent = new LinearLayout(this);
        cardContent.setOrientation(LinearLayout.HORIZONTAL);
        cardContent.setPadding(16, 16, 16, 16);
        card.addView(cardContent);

        // Time container
        LinearLayout timeContainer = new LinearLayout(this);
        timeContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams timeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        timeContainer.setLayoutParams(timeParams);

        // Time text - FIXED to show the actual scheduled time
        TextView timeText = new TextView(this);

        // Get the time from medication and format it properly
        long medicationTimeMillis = medication.getTime();
        Calendar scheduleTime = Calendar.getInstance();
        scheduleTime.setTimeInMillis(medicationTimeMillis);

        String timeString = String.format(Locale.US, "%02d:%02d",
                scheduleTime.get(Calendar.HOUR_OF_DAY),
                scheduleTime.get(Calendar.MINUTE));

        Log.d("CardCreation", "Medication: " + medication.getName() +
                ", Time millis: " + medicationTimeMillis +
                ", Formatted time: " + timeString +
                ", Date: " + new java.util.Date(medicationTimeMillis));

        timeText.setText(timeString);
        timeText.setTextSize(16);
        timeText.setTypeface(null, Typeface.BOLD);
        timeText.setOnClickListener(v -> showTimePickerDialog(medication));

        // Check if the time has passed TODAY
        Calendar currentTime = Calendar.getInstance();
        long trustedNow = com.example.med_sample.utils.TimeUtils.getCorrectedTimeMillis();
        currentTime.setTimeInMillis(trustedNow);
        boolean isMissed = false;
        boolean isTaken = medication.isCompleted();

        Log.d("MissedDebug", "trustedNow: " + trustedNow + " (" + new java.util.Date(trustedNow) + ")");
        Log.d("MissedDebug", "medicationTimeMillis: " + medicationTimeMillis + " (" + new java.util.Date(medicationTimeMillis) + ")");
        Log.d("MissedDebug", "selectedDate: " + selectedDate + ", medication.getDate(): " + medication.getDate());

        // Only check if missed if it's for today's date
        if (medication.getDate() != null && medication.getDate().equals(selectedDate)) {
            if (medicationTimeMillis < trustedNow) {
                isMissed = true;
            }
        }
        Log.d("MissedDebug", "isMissed: " + isMissed);

        timeContainer.removeAllViews(); // Ensure no duplicate views
        if (isTaken) {
            timeText.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
            TextView takenText = new TextView(this);
            takenText.setText("(Taken)");
            takenText.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
            takenText.setTextSize(12);
            timeContainer.addView(timeText);
            timeContainer.addView(takenText);
            Log.d("MissedDebug", "Added taken label and green color for: " + medication.getName() + ", time: " + timeString);
        } else if (isMissed) {
            timeText.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
            TextView missedText = new TextView(this);
            missedText.setText("(Missed)");
            missedText.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
            missedText.setTextSize(12);
            timeContainer.addView(timeText);
            timeContainer.addView(missedText);
            Log.d("MissedDebug", "Added missed label and red color for: " + medication.getName() + ", time: " + timeString);
        } else {
            timeContainer.addView(timeText);
            Log.d("MissedDebug", "Added normal time for: " + medication.getName() + ", time: " + timeString);
        }

        // Divider
        View divider = new View(this);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(2, ViewGroup.LayoutParams.MATCH_PARENT);
        dividerParams.setMargins(32, 0, 32, 0);
        divider.setLayoutParams(dividerParams);
        divider.setBackgroundColor(getResources().getColor(R.color.divider));

        // Medicine info container
        LinearLayout medicineInfo = new LinearLayout(this);
        medicineInfo.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1.0f
        );
        medicineInfo.setLayoutParams(infoParams);

        // Medicine name
        TextView nameText = new TextView(this);
        nameText.setText(medication.getName());
        nameText.setTextSize(18);
        nameText.setTypeface(null, Typeface.BOLD);

        // Schedule text
        TextView scheduleText = new TextView(this);
        scheduleText.setText(medication.getIntakeSchedule());
        scheduleText.setTextSize(14);

        // Duration text and edit button - FIXED to show actual duration
        LinearLayout durationContainer = new LinearLayout(this);
        durationContainer.setOrientation(LinearLayout.HORIZONTAL);
        TextView durationText = new TextView(this);

        int actualDuration = medication.getDurationInDays();
        if (actualDuration <= 0) {
            actualDuration = 7; // Default fallback
        }
        durationText.setText("Duration: " + actualDuration + " days");
        durationText.setTextSize(14);

        ImageView editDurationButton = new ImageView(this);
        editDurationButton.setImageResource(android.R.drawable.ic_menu_edit);
        editDurationButton.setPadding(16, 0, 0, 0);
        editDurationButton.setOnClickListener(v -> showDurationEditDialog(medication));

        durationContainer.addView(durationText);
        durationContainer.addView(editDurationButton);

        medicineInfo.addView(nameText);
        medicineInfo.addView(scheduleText);
        medicineInfo.addView(durationContainer);

        // COMPLETELY FIXED SWIPE-TO-DELETE - Simplified approach
        final boolean[] isSwipeDetected = {false};

        // Use a single OnTouchListener that handles both swipe and tap
        card.setOnTouchListener(new View.OnTouchListener() {
            private float startX, startY;
            private long startTime;
            private boolean isSwiping = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = event.getX();
                        startY = event.getY();
                        startTime = TimeUtils.getCorrectedTimeMillis();
                        isSwiping = false;
                        isSwipeDetected[0] = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        float deltaX = event.getX() - startX;
                        float deltaY = event.getY() - startY;

                        // Check if this looks like a horizontal swipe
                        if (Math.abs(deltaX) > Math.abs(deltaY) * 2 && Math.abs(deltaX) > 100) {
                            isSwiping = true;
                            // Visual feedback
                            if (deltaX < -100) { // Right to left
                                v.setAlpha(0.6f);
                            } else {
                                v.setAlpha(1.0f);
                            }
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.setAlpha(1.0f); // Reset alpha

                        float finalDeltaX = event.getX() - startX;
                        float finalDeltaY = event.getY() - startY;
                        long duration = TimeUtils.getCorrectedTimeMillis() - startTime;

                        // Check for swipe (right to left with sufficient distance)
                        if (isSwiping && finalDeltaX < -150 && Math.abs(finalDeltaX) > Math.abs(finalDeltaY) * 2 && duration < 1000) {
                            isSwipeDetected[0] = true;

                            Log.d("SwipeDelete", "Swipe detected for: " + medication.getName());

                            // Show delete confirmation
                            new AlertDialog.Builder(MedicinescheduleActivity.this)
                                    .setTitle("Delete Medication")
                                    .setMessage("Are you sure you want to delete " + medication.getName() + "?")
                                    .setPositiveButton("Delete", (dialog, which) -> {
                                        deleteScheduleFromDatabase(medication);
                                    })
                                    .setNegativeButton("Cancel", null)
                                    .show();
                            return true;
                        }

                        // If it's a short tap (not a swipe), handle as click
                        if (!isSwiping && duration < 500 && Math.abs(finalDeltaX) < 50 && Math.abs(finalDeltaY) < 50) {
                            // This is a tap - show "mark as taken" dialog
                            if (!medication.isDeleted() && !medication.isCompleted()) {
                                new AlertDialog.Builder(MedicinescheduleActivity.this)
                                        .setTitle("Mark as Taken")
                                        .setMessage("Have you taken " + medication.getName() + "?")
                                        .setPositiveButton("Yes", (dialog, which) -> {
                                            // Mark as taken using Firebase directly
                                            markMedicationAsTakenDirectly(medication, nameText);
                                        })
                                        .setNegativeButton("No", null)
                                        .show();
                            }
                            return true;
                        }

                        return true;
                }
                return false;
            }
        });

        // Add all views to card
        cardContent.addView(timeContainer);
        cardContent.addView(divider);
        cardContent.addView(medicineInfo);

        scheduleContainer.addView(card);

        Log.d("CardCreation", "Created card for: " + medication.getName() +
                ", Time: " + timeString +
                ", Duration: " + actualDuration + " days");
    }

    private void markMedicationAsTakenDirectly(Medication medication, TextView nameText) {
        FirebaseDatabase database = FirebaseDatabase.getInstance();
        DatabaseReference medRef = database.getReference("users")
                .child(FirebaseAuth.getInstance().getCurrentUser().getUid())
                .child("medicine_schedule")
                .child(medication.getDate())
                .child(medication.getId());

        medRef.child("isCompleted").setValue(true)
                .addOnSuccessListener(aVoid -> {
                    runOnUiThread(() -> {
                        nameText.setText(medication.getName() + " (Taken)");
                        nameText.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
                        Toast.makeText(MedicinescheduleActivity.this, "Marked as taken", Toast.LENGTH_SHORT).show();
                        // Update the medication object in the list so UI reflects immediately
                        medication.setCompleted(true);
                        // Optionally, refresh the card UI (e.g., by recreating the card or updating the timeContainer)
                        // For now, force a refresh of the scheduleContainer
                        scheduleContainer.removeAllViews();
                        for (Medication med : medicineSchedules) {
                            createScheduleCard(med);
                        }
                    });
                })
                .addOnFailureListener(e -> {
                    runOnUiThread(() -> {
                        Toast.makeText(MedicinescheduleActivity.this,
                                "Error marking as taken: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    });
                });
    }

    private void showTimePickerDialog(Medication medication) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(medication.getTime());
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        int minute = calendar.get(Calendar.MINUTE);

        final String medName = medication.getName();
        final String intakeSchedule = medication.getIntakeSchedule();

        // Enhanced time pattern detection for both test and scan medications
        final String timePattern;
        String medId = medication.getId();

        if (medId != null && medId.contains("_")) {
            // Extract time pattern from ID (works for both test and scan medications)
            String[] idParts = medId.split("_");
            if (idParts.length >= 2) {
                timePattern = idParts[idParts.length - 1]; // Last part should be time pattern
            } else {
                timePattern = "8am"; // Default
            }
        } else {
            // Fallback based on current time
            if (hour >= 12 && hour < 16) {
                timePattern = "2pm";
            } else if (hour >= 16) {
                timePattern = "8pm";
            } else {
                timePattern = "8am";
            }
        }

        Log.d("TimeUpdate", "=== TIME UPDATE DEBUG ===");
        Log.d("TimeUpdate", "Medicine: " + medName);
        Log.d("TimeUpdate", "Schedule: " + intakeSchedule);
        Log.d("TimeUpdate", "Current time pattern: " + timePattern);
        Log.d("TimeUpdate", "Medication ID: " + medId);

        TimePickerDialog timePickerDialog = new TimePickerDialog(
                this,
                (view, hourOfDay, minute1) -> {
                    calendar.set(Calendar.HOUR_OF_DAY, hourOfDay);
                    calendar.set(Calendar.MINUTE, minute1);
                    calendar.set(Calendar.SECOND, 0);
                    calendar.set(Calendar.MILLISECOND, 0);

                    Log.d("TimeUpdate", "New time selected: " + hourOfDay + ":" + minute1);
                    Log.d("TimeUpdate", "Searching for related medications...");

                    FirebaseDatabase database = FirebaseDatabase.getInstance();
                    DatabaseReference medRef = database.getReference("users")
                            .child(FirebaseAuth.getInstance().getCurrentUser().getUid())
                            .child("medicine_schedule");

                    medRef.addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                            final int[] updatedCount = {0}; // Use array for effectively final
                            java.util.List<String> updatedEntries = new java.util.ArrayList<>();

                            for (DataSnapshot dateSnapshot : dataSnapshot.getChildren()) {
                                String dateKey = dateSnapshot.getKey();
                                for (DataSnapshot medSnapshot : dateSnapshot.getChildren()) {
                                    String id = medSnapshot.getKey();

                                    // Try both field names for compatibility
                                    String n = medSnapshot.child("medicineName").getValue(String.class);
                                    if (n == null) {
                                        n = medSnapshot.child("name").getValue(String.class);
                                    }

                                    String s = medSnapshot.child("intakeSchedule").getValue(String.class);

                                    Log.d("TimeUpdate", "Checking: ID=" + id + ", Name=" + n + ", Schedule=" + s);

                                    // Match by medicine name, schedule, and time pattern
                                    boolean nameMatches = medName.equals(n);
                                    boolean scheduleMatches = intakeSchedule.equals(s);
                                    boolean timePatternMatches = (id != null && id.endsWith("_" + timePattern));

                                    Log.d("TimeUpdate", "  Name match: " + nameMatches +
                                            ", Schedule match: " + scheduleMatches +
                                            ", Time pattern match: " + timePatternMatches);

                                    if (nameMatches && scheduleMatches && timePatternMatches) {
                                        // Update the time for this specific dose time pattern
                                        Calendar doseCal = Calendar.getInstance();

                                        // Get the original date from the medication
                                        Object timeObj = medSnapshot.child("time").getValue();
                                        if (timeObj != null) {
                                            long originalTime = 0;
                                            if (timeObj instanceof Long) {
                                                originalTime = (Long) timeObj;
                                            } else if (timeObj instanceof String) {
                                                try {
                                                    originalTime = Long.parseLong((String) timeObj);
                                                } catch (NumberFormatException e) {
                                                    originalTime = TimeUtils.getCorrectedTimeMillis();
                                                }
                                            }

                                            doseCal.setTimeInMillis(originalTime);
                                            // Keep the same date, update only the time
                                            doseCal.set(Calendar.HOUR_OF_DAY, hourOfDay);
                                            doseCal.set(Calendar.MINUTE, minute1);
                                            doseCal.set(Calendar.SECOND, 0);
                                            doseCal.set(Calendar.MILLISECOND, 0);

                                            medSnapshot.getRef().child("time").setValue(doseCal.getTimeInMillis());
                                            updatedCount[0]++;
                                            updatedEntries.add(dateKey + "/" + id);

                                            Log.d("TimeUpdate", "✓ Updated: " + id + " to " +
                                                    hourOfDay + ":" + String.format("%02d", minute1));
                                        }
                                    }
                                }
                            }

                            Log.d("TimeUpdate", "=== UPDATE COMPLETE ===");
                            Log.d("TimeUpdate", "Total updated: " + updatedCount[0]);
                            Log.d("TimeUpdate", "Updated entries: " + updatedEntries);

                            runOnUiThread(() -> {
                                Toast.makeText(MedicinescheduleActivity.this,
                                        "Updated " + updatedCount[0] + " entries for " + timePattern + " to " +
                                                hourOfDay + ":" + String.format("%02d", minute1),
                                        Toast.LENGTH_SHORT).show();

                                // Refresh after delay
                                new android.os.Handler().postDelayed(() -> {
                                    loadMedicineSchedulesForDate(selectedDate);
                                }, 1000);
                            });
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError databaseError) {
                            runOnUiThread(() -> {
                                Toast.makeText(MedicinescheduleActivity.this,
                                        "Error updating time: " + databaseError.getMessage(),
                                        Toast.LENGTH_SHORT).show();
                            });
                        }
                    });
                },
                hour,
                minute,
                true
        );
        timePickerDialog.show();
    }

    private void showDurationEditDialog(Medication medication) {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_edit_duration, null);
        EditText durationInput = dialogView.findViewById(R.id.duration_input);
        durationInput.setText(String.valueOf(medication.getDurationInDays()));

        new AlertDialog.Builder(this)
                .setTitle("Edit Duration")
                .setMessage("Note: Duration cannot be reduced to less than 1 day from today")
                .setView(dialogView)
                .setPositiveButton("Save", (dialog, which) -> {
                    try {
                        int newDuration = Integer.parseInt(durationInput.getText().toString());

                        // Calculate minimum allowed duration (1 day from now)
                        Calendar today = Calendar.getInstance();
                        Calendar medicationStartDate = Calendar.getInstance();
                        String medDate = medication.getDate();
                        if (medDate != null) {
                            String[] dateParts = medDate.split("-");
                            medicationStartDate.set(Calendar.YEAR, Integer.parseInt(dateParts[0]));
                            medicationStartDate.set(Calendar.MONTH, Integer.parseInt(dateParts[1]) - 1);
                            medicationStartDate.set(Calendar.DAY_OF_MONTH, Integer.parseInt(dateParts[2]));
                        }

                        long diffInMillis = today.getTimeInMillis() - medicationStartDate.getTimeInMillis();
                        int daysPassed = (int) (diffInMillis / (1000 * 60 * 60 * 24));
                        int minimumDuration = Math.max(1, daysPassed + 1); // At least 1 day from now

                        Log.d("DurationEdit", "Days passed: " + daysPassed + ", Minimum duration: " + minimumDuration + ", Requested: " + newDuration);

                        if (newDuration < minimumDuration) {
                            Toast.makeText(this, "Duration cannot be less than " + minimumDuration + " days (1 day from today)", Toast.LENGTH_LONG).show();
                            return;
                        }

                        if (newDuration > 0) {
                            updateMedicationDuration(medication, newDuration);
                        } else {
                            Toast.makeText(this, "Duration must be greater than 0", Toast.LENGTH_SHORT).show();
                        }
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Please enter a valid number", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateMedicationDuration(Medication medication, int newDuration) {
        // Group by medicine name + intake schedule
        String medName = medication.getName();
        String intakeSchedule = medication.getIntakeSchedule();
        String lower = intakeSchedule.toLowerCase().trim();

        // Enhanced frequency detection with meal timing and hour intervals
        boolean beforeMeals = lower.contains("before meal") || lower.contains("before eating");
        boolean afterMeals = lower.contains("after meal") || lower.contains("after eating");
        boolean withFood = lower.contains("with food") || lower.contains("with meal");

        // Check for specific hour intervals
        boolean isEvery6Hours = lower.contains("every 6 hours") || lower.contains("6 hours");
        boolean isEvery8Hours = lower.contains("every 8 hours") || lower.contains("8 hours");
        boolean isEvery12Hours = lower.contains("every 12 hours") || lower.contains("12 hours");

        boolean isFourTimesDaily = lower.contains("four times") || lower.contains("4 times") ||
                                  lower.contains("4x") || lower.contains("qid") ||
                                  lower.contains("q.i.d") || lower.contains("four time") ||
                                  lower.contains("4 time") || lower.contains("4 daily") ||
                                  isEvery6Hours;

        boolean isThriceDaily = lower.contains("thrice") || lower.contains("three times") ||
                lower.contains("3 times") || lower.contains("3x") ||
                lower.contains("three time") || lower.contains("3 time") ||
                lower.contains("3 daily") || lower.contains("three daily") ||
                lower.contains("tid") || lower.contains("t.i.d") ||
                isEvery8Hours;

        boolean isTwiceDaily = lower.contains("twice") || lower.contains("two times") ||
                lower.contains("2 times") || lower.contains("2x") ||
                lower.contains("two time") || lower.contains("2 time") ||
                lower.contains("2 daily") || lower.contains("two daily") ||
                lower.contains("bid") || lower.contains("b.i.d") ||
                isEvery12Hours;

        boolean isOnceDaily = !isFourTimesDaily && !isThriceDaily && !isTwiceDaily;

        Log.d("DurationUpdate", "Updating duration for: " + medName);
        Log.d("DurationUpdate", "New duration: " + newDuration + " days");
        Log.d("DurationUpdate", "Frequency - Thrice: " + isThriceDaily + ", Twice: " + isTwiceDaily + ", Once: " + isOnceDaily);

        FirebaseDatabase database = FirebaseDatabase.getInstance();
        DatabaseReference medRef = database.getReference("users")
                .child(FirebaseAuth.getInstance().getCurrentUser().getUid())
                .child("medicine_schedule");

        medRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                // 1. Delete all related entries first
                int deletedCount = 0;
                for (DataSnapshot dateSnapshot : dataSnapshot.getChildren()) {
                    for (DataSnapshot medSnapshot : dateSnapshot.getChildren()) {
                        String n = medSnapshot.child("medicineName").getValue(String.class);
                        String s = medSnapshot.child("intakeSchedule").getValue(String.class);
                        if (medName.equals(n) && intakeSchedule.equals(s)) {
                            medSnapshot.getRef().removeValue();
                            deletedCount++;
                        }
                    }
                }

                Log.d("DurationUpdate", "Deleted " + deletedCount + " existing entries");

                // 2. Recreate entries with new duration using unified approach
                Calendar today = Calendar.getInstance();
                today.set(Calendar.HOUR_OF_DAY, 0);
                today.set(Calendar.MINUTE, 0);
                today.set(Calendar.SECOND, 0);
                today.set(Calendar.MILLISECOND, 0);

                final int[] totalCreated = {0}; // Use array for effectively final

                for (int day = 0; day < newDuration; day++) {
                    Calendar dayCal = (Calendar) today.clone();
                    dayCal.add(Calendar.DAY_OF_MONTH, day);
                    String dateKey = dayCal.get(Calendar.YEAR) + "-" +
                            String.format("%02d", (dayCal.get(Calendar.MONTH) + 1)) + "-" +
                            String.format("%02d", dayCal.get(Calendar.DAY_OF_MONTH));

                    if (isThriceDaily) {
                        createUnifiedMedicationEntry(medRef, dateKey, medName, intakeSchedule, newDuration, dayCal, 8, "8am");
                        createUnifiedMedicationEntry(medRef, dateKey, medName, intakeSchedule, newDuration, dayCal, 14, "2pm");
                        createUnifiedMedicationEntry(medRef, dateKey, medName, intakeSchedule, newDuration, dayCal, 20, "8pm");
                        totalCreated[0] += 3;
                    } else if (isTwiceDaily) {
                        createUnifiedMedicationEntry(medRef, dateKey, medName, intakeSchedule, newDuration, dayCal, 8, "8am");
                        createUnifiedMedicationEntry(medRef, dateKey, medName, intakeSchedule, newDuration, dayCal, 20, "8pm");
                        totalCreated[0] += 2;
                    } else {
                        createUnifiedMedicationEntry(medRef, dateKey, medName, intakeSchedule, newDuration, dayCal, 8, "8am");
                        totalCreated[0] += 1;
                    }
                }

                Log.d("DurationUpdate", "Created " + totalCreated[0] + " new entries with updated duration");

                runOnUiThread(() -> {
                    Toast.makeText(MedicinescheduleActivity.this,
                            "Updated duration: " + totalCreated[0] + " doses for " + newDuration + " days",
                            Toast.LENGTH_SHORT).show();

                    // Refresh after delay to ensure Firebase writes complete
                    new android.os.Handler().postDelayed(() -> {
                        loadMedicineSchedulesForDate(selectedDate);
                    }, 1000);
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError databaseError) {
                runOnUiThread(() -> {
                    Toast.makeText(MedicinescheduleActivity.this,
                            "Error updating medication: " + databaseError.getMessage(),
                            Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    public void saveMedicineScheduleToDatabase(String medicineName, String intakeSchedule) {
        // Parse duration from intake schedule or use default 7 days
        int durationInDays = 7; // Default duration
        String lower = intakeSchedule.toLowerCase().trim();

        Log.d("DurationParsing", "=== DURATION PARSING DEBUG ===");
        Log.d("DurationParsing", "Original schedule: '" + intakeSchedule + "'");
        Log.d("DurationParsing", "Lower case: '" + lower + "'");

        if (lower.contains("for")) {
            String[] parts = lower.split("for");
            Log.d("DurationParsing", "Split parts: " + java.util.Arrays.toString(parts));
            if (parts.length > 1) {
                String durationPart = parts[1].trim();
                Log.d("DurationParsing", "Duration part: '" + durationPart + "'");
                try {
                    // Enhanced parsing - look for number followed by days/weeks
                    java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("(\\d+)\\s*(day|week)");
                    java.util.regex.Matcher matcher = pattern.matcher(durationPart);

                    if (matcher.find()) {
                        int parsedDuration = Integer.parseInt(matcher.group(1));
                        String unit = matcher.group(2);

                        Log.d("DurationParsing", "Found: " + parsedDuration + " " + unit);

                        if (unit.startsWith("week")) {
                            durationInDays = parsedDuration * 7;
                            Log.d("DurationParsing", "Converted weeks to days: " + durationInDays);
                        } else {
                            durationInDays = parsedDuration;
                            Log.d("DurationParsing", "Using days directly: " + durationInDays);
                        }
                    } else {
                        // Fallback to old method
                        String numberStr = durationPart.replaceAll("[^0-9]", "");
                        Log.d("DurationParsing", "Fallback number string: '" + numberStr + "'");
                        if (!numberStr.isEmpty()) {
                            int parsedDuration = Integer.parseInt(numberStr);
                            if (durationPart.contains("week")) {
                                durationInDays = parsedDuration * 7;
                            } else {
                                durationInDays = parsedDuration;
                            }
                        }
                    }
                } catch (Exception e) {
                    Log.e("DurationParsing", "Error parsing duration: " + e.getMessage());
                    durationInDays = 7; // Fallback to default
                }
            }
        }

        Log.d("DurationParsing", "Final parsed duration: " + durationInDays + " days");
        Log.d("DurationParsing", "=============================");

        saveMedicineScheduleWithDuration(medicineName, intakeSchedule, durationInDays);
    }

    public void saveMedicineScheduleWithDuration(String medicineName, String intakeSchedule, int durationInDays) {
        Log.d("MedicationSchedule", "=== STARTING UNIFIED MEDICATION SCHEDULING ===");
        Log.d("MedicationSchedule", "Medicine: " + medicineName);
        Log.d("MedicationSchedule", "Schedule: " + intakeSchedule);
        Log.d("MedicationSchedule", "Duration: " + durationInDays + " days");

        String lower = intakeSchedule.toLowerCase().trim();

        // Enhanced frequency detection with meal timing and hour intervals
        boolean beforeMeals = lower.contains("before meal") || lower.contains("before eating");
        boolean afterMeals = lower.contains("after meal") || lower.contains("after eating");
        boolean withFood = lower.contains("with food") || lower.contains("with meal");

        // Check for specific hour intervals
        boolean isEvery6Hours = lower.contains("every 6 hours") || lower.contains("6 hours");
        boolean isEvery8Hours = lower.contains("every 8 hours") || lower.contains("8 hours");
        boolean isEvery12Hours = lower.contains("every 12 hours") || lower.contains("12 hours");

        boolean isFourTimesDaily = lower.contains("four times") || lower.contains("4 times") ||
                                  lower.contains("4x") || lower.contains("qid") ||
                                  lower.contains("q.i.d") || lower.contains("four time") ||
                                  lower.contains("4 time") || lower.contains("4 daily") ||
                                  isEvery6Hours;

        boolean isThriceDaily = lower.contains("thrice") || lower.contains("three times") ||
                lower.contains("3 times") || lower.contains("3x") ||
                lower.contains("three time") || lower.contains("3 time") ||
                lower.contains("3 daily") || lower.contains("three daily") ||
                lower.contains("tid") || lower.contains("t.i.d") ||
                isEvery8Hours;

        boolean isTwiceDaily = lower.contains("twice") || lower.contains("two times") ||
                lower.contains("2 times") || lower.contains("2x") ||
                lower.contains("two time") || lower.contains("2 time") ||
                lower.contains("2 daily") || lower.contains("two daily") ||
                lower.contains("bid") || lower.contains("b.i.d") ||
                isEvery12Hours;

        boolean isOnceDaily = !isFourTimesDaily && !isThriceDaily && !isTwiceDaily;

        Log.d("FrequencyDetection", "=== ENHANCED FREQUENCY DETECTION RESULTS ===");
        Log.d("FrequencyDetection", "Schedule text: '" + lower + "'");
        Log.d("FrequencyDetection", "Four times daily: " + isFourTimesDaily + " (every 6 hours: " + isEvery6Hours + ")");
        Log.d("FrequencyDetection", "Thrice daily: " + isThriceDaily + " (every 8 hours: " + isEvery8Hours + ")");
        Log.d("FrequencyDetection", "Twice daily: " + isTwiceDaily + " (every 12 hours: " + isEvery12Hours + ")");
        Log.d("FrequencyDetection", "Once daily: " + isOnceDaily);
        Log.d("FrequencyDetection", "Meal timing - Before: " + beforeMeals + ", After: " + afterMeals + ", With food: " + withFood);

        int expectedTotalDoses = durationInDays * (isFourTimesDaily ? 4 : isThriceDaily ? 3 : isTwiceDaily ? 2 : 1);
        Log.d("MedicationSchedule", "Expected total doses: " + expectedTotalDoses);

        // Create all medications with smart scheduling that skips past times
        Calendar today = Calendar.getInstance();
        Calendar currentTime = Calendar.getInstance(); // Keep current time for comparison

        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);

        FirebaseDatabase database = FirebaseDatabase.getInstance();
        DatabaseReference medRef = database.getReference("users")
                .child(FirebaseAuth.getInstance().getCurrentUser().getUid())
                .child("medicine_schedule");

        final int[] totalCreated = {0}; // Use array for effectively final

        Log.d("MedicationSchedule", "=== STARTING SMART DAILY LOOP ===");
        Log.d("MedicationSchedule", "Current time: " + currentTime.get(Calendar.HOUR_OF_DAY) + ":" +
                String.format("%02d", currentTime.get(Calendar.MINUTE)));

        for (int day = 0; day < durationInDays; day++) {
            Calendar dayCal = (Calendar) today.clone();
            dayCal.add(Calendar.DAY_OF_MONTH, day);
            String dateKey = dayCal.get(Calendar.YEAR) + "-" +
                    String.format("%02d", (dayCal.get(Calendar.MONTH) + 1)) + "-" +
                    String.format("%02d", dayCal.get(Calendar.DAY_OF_MONTH));

            boolean isToday = (day == 0); // First day is today
            int currentHour = currentTime.get(Calendar.HOUR_OF_DAY);

            Log.d("MedicationSchedule", "=== DAY " + (day + 1) + " of " + durationInDays + " ===");
            Log.d("MedicationSchedule", "Date: " + dateKey + (isToday ? " (TODAY)" : ""));
            Log.d("MedicationSchedule", "Current hour: " + currentHour);

            if (isFourTimesDaily) {
                Log.d("MedicationSchedule", "Creating FOUR TIMES daily medications:");

                // 4 times daily: 6am, 12pm, 6pm, 12am (or every 6 hours)
                if (!isToday || currentHour < 6) {
                    Log.d("MedicationSchedule", "  ✓ Creating 6am dose" + (isToday ? " (not past)" : ""));
                    createUnifiedMedicationEntry(medRef, dateKey, medicineName, intakeSchedule, durationInDays, dayCal, 6, "6am");
                    totalCreated[0]++;
                } else {
                    Log.d("MedicationSchedule", "  ✗ Skipping 6am dose (already past)");
                }
                if (!isToday || currentHour < 12) {
                    Log.d("MedicationSchedule", "  ✓ Creating 12pm dose" + (isToday ? " (not past)" : ""));
                    createUnifiedMedicationEntry(medRef, dateKey, medicineName, intakeSchedule, durationInDays, dayCal, 12, "12pm");
                    totalCreated[0]++;
                } else {
                    Log.d("MedicationSchedule", "  ✗ Skipping 12pm dose (already past)");
                }
                if (!isToday || currentHour < 18) {
                    Log.d("MedicationSchedule", "  ✓ Creating 6pm dose" + (isToday ? " (not past)" : ""));
                    createUnifiedMedicationEntry(medRef, dateKey, medicineName, intakeSchedule, durationInDays, dayCal, 18, "6pm");
                    totalCreated[0]++;
                } else {
                    Log.d("MedicationSchedule", "  ✗ Skipping 6pm dose (already past)");
                }
                if (!isToday || currentHour < 24) {
                    Log.d("MedicationSchedule", "  ✓ Creating 12am dose" + (isToday ? " (not past)" : ""));
                    createUnifiedMedicationEntry(medRef, dateKey, medicineName, intakeSchedule, durationInDays, dayCal, 0, "12am");
                    totalCreated[0]++;
                } else {
                    Log.d("MedicationSchedule", "  ✗ Skipping 12am dose (already past)");
                }

            } else if (isThriceDaily) {
                Log.d("MedicationSchedule", "Creating THRICE daily medications:");

                // 3 times daily: 8am, 2pm, 8pm (or every 8 hours)
                if (!isToday || currentHour < 8) {
                    Log.d("MedicationSchedule", "  ✓ Creating 8am dose" + (isToday ? " (not past)" : ""));
                    createUnifiedMedicationEntry(medRef, dateKey, medicineName, intakeSchedule, durationInDays, dayCal, 8, "8am");
                    totalCreated[0]++;
                } else {
                    Log.d("MedicationSchedule", "  ✗ Skipping 8am dose (already past)");
                }

                if (!isToday || currentHour < 14) {
                    Log.d("MedicationSchedule", "  ✓ Creating 2pm dose" + (isToday ? " (not past)" : ""));
                    createUnifiedMedicationEntry(medRef, dateKey, medicineName, intakeSchedule, durationInDays, dayCal, 14, "2pm");
                    totalCreated[0]++;
                } else {
                    Log.d("MedicationSchedule", "  ✗ Skipping 2pm dose (already past)");
                }

                if (!isToday || currentHour < 20) {
                    Log.d("MedicationSchedule", "  ✓ Creating 8pm dose" + (isToday ? " (not past)" : ""));
                    createUnifiedMedicationEntry(medRef, dateKey, medicineName, intakeSchedule, durationInDays, dayCal, 20, "8pm");
                    totalCreated[0]++;
                } else {
                    Log.d("MedicationSchedule", "  ✗ Skipping 8pm dose (already past)");
                }

            } else if (isTwiceDaily) {
                Log.d("MedicationSchedule", "Creating TWICE daily medications:");

                // 2 times daily: 8am, 8pm (or every 12 hours)
                if (!isToday || currentHour < 8) {
                    Log.d("MedicationSchedule", "  ✓ Creating 8am dose" + (isToday ? " (not past)" : ""));
                    createUnifiedMedicationEntry(medRef, dateKey, medicineName, intakeSchedule, durationInDays, dayCal, 8, "8am");
                    totalCreated[0]++;
                } else {
                    Log.d("MedicationSchedule", "  ✗ Skipping 8am dose (already past)");
                }

                if (!isToday || currentHour < 20) {
                    Log.d("MedicationSchedule", "  ✓ Creating 8pm dose" + (isToday ? " (not past)" : ""));
                    createUnifiedMedicationEntry(medRef, dateKey, medicineName, intakeSchedule, durationInDays, dayCal, 20, "8pm");
                    totalCreated[0]++;
                } else {
                    Log.d("MedicationSchedule", "  ✗ Skipping 8pm dose (already past)");
                }

            } else {
                Log.d("MedicationSchedule", "Creating ONCE daily medication:");

                // Once daily: adjust based on meal timing
                int morningHour = 8;
                if (beforeMeals) {
                    morningHour = 7; // 7am before breakfast
                } else if (afterMeals) {
                    morningHour = 9; // 9am after breakfast
                } else if (withFood) {
                    morningHour = 8; // 8am with breakfast
                }

                if (!isToday || currentHour < morningHour) {
                    Log.d("MedicationSchedule", "  ✓ Creating " + morningHour + "am dose" + (isToday ? " (not past)" : ""));
                    createUnifiedMedicationEntry(medRef, dateKey, medicineName, intakeSchedule, durationInDays, dayCal, morningHour, morningHour + "am");
                    totalCreated[0]++;
                } else {
                    Log.d("MedicationSchedule", "  ✗ Skipping " + morningHour + "am dose (already past)");
                }
            }

            Log.d("MedicationSchedule", "  Day " + (day + 1) + " running total: " + totalCreated[0]);
        }

        Log.d("MedicationSchedule", "=== SCHEDULING COMPLETE ===");
        Log.d("MedicationSchedule", "Total medications created: " + totalCreated[0]);
        Log.d("MedicationSchedule", "Expected: " + expectedTotalDoses + " (before smart filtering)");
        Log.d("MedicationSchedule", "Smart scheduling applied: Skipped past times for today");
        Log.d("MedicationSchedule", "===========================");

        runOnUiThread(() -> {
            String message = "Scheduled " + totalCreated[0] + " doses of " + medicineName +
                    " for " + durationInDays + " days" +
                    (isFourTimesDaily ? " (4 times daily)" :
                            isThriceDaily ? " (3 times daily)" :
                            isTwiceDaily ? " (2 times daily)" : " (once daily)") +
                    " - Enhanced scheduling applied";
            Toast.makeText(MedicinescheduleActivity.this, message, Toast.LENGTH_LONG).show();

            // Refresh the current view after a short delay to ensure Firebase writes complete
            new android.os.Handler().postDelayed(() -> {
                loadMedicineSchedulesForDate(selectedDate);
            }, 2000); // Increased delay to ensure all Firebase operations complete
        });
    }

    private void createUnifiedMedicationEntry(DatabaseReference medRef, String dateKey, String medName,
                                              String intakeSchedule, int duration, Calendar dayCal, int hour, String timeLabel) {
        // Create a proper calendar for time calculation - DON'T use clear()
        Calendar medicationTime = Calendar.getInstance();

        // Set the date from dayCal properly
        medicationTime.set(Calendar.YEAR, dayCal.get(Calendar.YEAR));
        medicationTime.set(Calendar.MONTH, dayCal.get(Calendar.MONTH));
        medicationTime.set(Calendar.DAY_OF_MONTH, dayCal.get(Calendar.DAY_OF_MONTH));

        // Set the specific time
        medicationTime.set(Calendar.HOUR_OF_DAY, hour);
        medicationTime.set(Calendar.MINUTE, 0);
        medicationTime.set(Calendar.SECOND, 0);
        medicationTime.set(Calendar.MILLISECOND, 0);

        String uniqueId = java.util.UUID.randomUUID().toString() + "_" + timeLabel;

        Log.d("UnifiedMedicationEntry", "=== CREATING UNIFIED ENTRY ===");
        Log.d("UnifiedMedicationEntry", "Medicine: " + medName);
        Log.d("UnifiedMedicationEntry", "Date: " + dateKey + " at " + hour + ":00");
        Log.d("UnifiedMedicationEntry", "Duration: " + duration + " days");
        Log.d("UnifiedMedicationEntry", "Time millis: " + medicationTime.getTimeInMillis());
        Log.d("UnifiedMedicationEntry", "Formatted time: " + new java.util.Date(medicationTime.getTimeInMillis()));

        // Create the medication entry using Firebase's MedicineSchedule structure
        java.util.Map<String, Object> medicationData = new java.util.HashMap<>();
        medicationData.put("id", uniqueId);
        medicationData.put("medicineName", medName);
        medicationData.put("intakeSchedule", intakeSchedule);
        medicationData.put("time", medicationTime.getTimeInMillis());
        medicationData.put("durationInDays", duration);
        medicationData.put("isDeleted", false);
        medicationData.put("isCompleted", false);
        medicationData.put("completionDate", "");
        medicationData.put("userId", com.example.med_sample.utils.PasswordHasher.hashUserId(
                FirebaseAuth.getInstance().getCurrentUser().getUid()));

        // Save to Firebase first
        medRef.child(dateKey).child(uniqueId).setValue(medicationData)
                .addOnSuccessListener(aVoid -> {
                    Log.d("UnifiedMedicationEntry", "✓ Saved to Firebase: " + uniqueId + " at " + hour + ":00 for " + dateKey);

                    // Save to SQLite repository on background thread to avoid main thread error
                    new Thread(() -> {
                        try {
                            Medication medication = new Medication(uniqueId, medName, intakeSchedule, medicationTime.getTimeInMillis(), duration);
                            medication.setDate(dateKey);

                            // Run repository operation on background thread
                            repository.saveMedication(medication, dateKey, new MedicationRepository.MedicationOperationCallback() {
                                @Override
                                public void onSuccess() {
                                    Log.d("UnifiedMedicationEntry", "✓ Saved to SQLite: " + uniqueId);
                                }

                                @Override
                                public void onError(Exception e) {
                                    Log.w("UnifiedMedicationEntry", "Failed to save to SQLite: " + uniqueId + " - " + e.getMessage());
                                }
                            });
                        } catch (Exception e) {
                            Log.e("UnifiedMedicationEntry", "Error saving to SQLite: " + e.getMessage());
                        }
                    }).start();
                })
                .addOnFailureListener(e -> {
                    Log.e("UnifiedMedicationEntry", "✗ Failed to save to Firebase: " + uniqueId + " - " + e.getMessage());
                });
    }

    private void updateScheduleInDatabase(Medication schedule) {
        String dateKey = Calendar.getInstance().get(Calendar.YEAR) + "-" +
                String.format("%02d", (Calendar.getInstance().get(Calendar.MONTH) + 1)) + "-" +
                String.format("%02d", Calendar.getInstance().get(Calendar.DAY_OF_MONTH));

        repository.updateMedication(schedule, dateKey, new MedicationRepository.MedicationOperationCallback() {
            @Override
            public void onSuccess() {
                runOnUiThread(() -> {
                    Toast.makeText(MedicinescheduleActivity.this, "Schedule updated successfully", Toast.LENGTH_SHORT).show();
                    loadMedicineSchedulesForDate(dateKey);
                });
            }

            @Override
            public void onError(Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(MedicinescheduleActivity.this, "Error updating schedule: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private String formatTimeFromTimestamp(long timestamp) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(timestamp);
        return String.format(Locale.US, "%02d:%02d", calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE));
    }

    private long getTimestampFromTimeString(String timeStr) {
        String[] parts = timeStr.split(":");
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, Integer.parseInt(parts[0]));
        calendar.set(Calendar.MINUTE, Integer.parseInt(parts[1]));
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    private Calendar parseTimeToCalendar(String time) {
        String[] parts = time.split(":");
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, Integer.parseInt(parts[0]));
        calendar.set(Calendar.MINUTE, Integer.parseInt(parts[1]));
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar;
    }

    private void deleteScheduleFromDatabase(Medication schedule) {
        final String dateKey = schedule.getDate() != null ? schedule.getDate() :
                Calendar.getInstance().get(Calendar.YEAR) + "-" +
                        String.format("%02d", (Calendar.getInstance().get(Calendar.MONTH) + 1)) + "-" +
                        String.format("%02d", Calendar.getInstance().get(Calendar.DAY_OF_MONTH));

        Log.d("DeleteMedication", "Deleting medication: " + schedule.getName() + " for date: " + dateKey);

        // First, ask if user wants to delete all related entries or just this one
        new AlertDialog.Builder(this)
                .setTitle("Delete Options")
                .setMessage("Do you want to delete all future doses of " + schedule.getName() + " or just this one?")
                .setPositiveButton("All Future Doses", (dialog, which) -> {
                    deleteAllRelatedMedications(schedule);
                })
                .setNegativeButton("Just This Dose", (dialog, which) -> {
                    deleteSingleMedication(schedule, dateKey);
                })
                .setNeutralButton("Cancel", null)
                .show();
    }

    private void deleteAllRelatedMedications(Medication schedule) {
        String medName = schedule.getName();
        String intakeSchedule = schedule.getIntakeSchedule();

        Log.d("DeleteMedication", "=== DELETING ALL RELATED MEDICATIONS ===");
        Log.d("DeleteMedication", "Medicine name: " + medName);
        Log.d("DeleteMedication", "Intake schedule: " + intakeSchedule);

        FirebaseDatabase database = FirebaseDatabase.getInstance();
        DatabaseReference medRef = database.getReference("users")
                .child(FirebaseAuth.getInstance().getCurrentUser().getUid())
                .child("medicine_schedule");

        medRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                final int[] deletedCount = {0};
                final List<String> deletedEntries = new ArrayList<>();

                Log.d("DeleteMedication", "Searching through Firebase data...");

                for (DataSnapshot dateSnapshot : dataSnapshot.getChildren()) {
                    String dateKey = dateSnapshot.getKey();
                    Log.d("DeleteMedication", "Checking date: " + dateKey);

                    for (DataSnapshot medSnapshot : dateSnapshot.getChildren()) {
                        String medId = medSnapshot.getKey();

                        // Try both field names for compatibility
                        String n = medSnapshot.child("medicineName").getValue(String.class);
                        if (n == null) {
                            n = medSnapshot.child("name").getValue(String.class);
                        }

                        String s = medSnapshot.child("intakeSchedule").getValue(String.class);

                        Log.d("DeleteMedication", "  Found entry - ID: " + medId +
                                ", Name: " + n + ", Schedule: " + s);

                        if (medName.equals(n) && intakeSchedule.equals(s)) {
                            Log.d("DeleteMedication", "  ✓ MATCH FOUND - Deleting: " + medId);
                            medSnapshot.getRef().removeValue()
                                    .addOnSuccessListener(aVoid -> {
                                        Log.d("DeleteMedication", "✓ Successfully deleted: " + medId);
                                    })
                                    .addOnFailureListener(e -> {
                                        Log.e("DeleteMedication", "✗ Failed to delete: " + medId + " - " + e.getMessage());
                                    });
                            deletedCount[0]++;
                            deletedEntries.add(dateKey + "/" + medId);
                        }
                    }
                }

                Log.d("DeleteMedication", "=== DELETE SUMMARY ===");
                Log.d("DeleteMedication", "Total deleted: " + deletedCount[0]);
                Log.d("DeleteMedication", "Deleted entries: " + deletedEntries);
                Log.d("DeleteMedication", "=====================");

                runOnUiThread(() -> {
                    if (deletedCount[0] > 0) {
                        Toast.makeText(MedicinescheduleActivity.this,
                                "Deleted " + deletedCount[0] + " doses of " + medName, Toast.LENGTH_SHORT).show();

                        // Refresh after a delay to ensure Firebase deletes complete
                        new android.os.Handler().postDelayed(() -> {
                            loadMedicineSchedulesForDate(selectedDate);
                        }, 1500);
                    } else {
                        Toast.makeText(MedicinescheduleActivity.this,
                                "No matching entries found to delete", Toast.LENGTH_SHORT).show();
                    }
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError databaseError) {
                Log.e("DeleteMedication", "Firebase delete cancelled: " + databaseError.getMessage());
                runOnUiThread(() -> {
                    Toast.makeText(MedicinescheduleActivity.this,
                            "Error deleting medication: " + databaseError.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void deleteSingleMedication(Medication schedule, String dateKey) {
        Log.d("DeleteMedication", "Deleting single medication: " + schedule.getId());

        repository.deleteMedication(schedule.getId(), dateKey, new MedicationRepository.MedicationOperationCallback() {
            @Override
            public void onSuccess() {
                runOnUiThread(() -> {
                    Toast.makeText(MedicinescheduleActivity.this,
                            "Deleted " + schedule.getName() + " for " + dateKey, Toast.LENGTH_SHORT).show();
                    loadMedicineSchedulesForDate(selectedDate);
                });
            }

            @Override
            public void onError(Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(MedicinescheduleActivity.this,
                            "Error deleting medication: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void checkPendingMedications() {
        String currentDate = Calendar.getInstance().get(Calendar.YEAR) + "-" +
                String.format("%02d", (Calendar.getInstance().get(Calendar.MONTH) + 1)) + "-" +
                String.format("%02d", Calendar.getInstance().get(Calendar.DAY_OF_MONTH));

        repository.getPendingMedications(currentDate, new MedicationRepository.MedicationScheduleCallback() {
            @Override
            public void onScheduleLoaded(List<Medication> medications) {
                runOnUiThread(() -> {
                    for (Medication medication : medications) {
                        if (!medication.isDeleted() && !medication.isTaken() && isTimeToTakeMedicine(medication)) {
                            // Check if we haven't already shown a dialog for this medication recently
                            if (!hasRecentlyShownDialog(medication.getId())) {
                                showMedicationReminderDialog(medication.getName(), formatTimeFromTimestamp(medication.getTime()), medication.getId());
                                markDialogAsShown(medication.getId());
                            }
                        }
                    }
                });
            }

            @Override
            public void onError(Exception e) {
                Log.e("Database", "Error checking pending medications: " + e.getMessage());
            }
        });
    }

    // Track recently shown dialogs to prevent spam
    private java.util.Set<String> recentlyShownDialogs = new java.util.HashSet<>();
    private java.util.Map<String, Long> dialogTimestamps = new java.util.HashMap<>();

    private boolean hasRecentlyShownDialog(String medicationId) {
        Long lastShown = dialogTimestamps.get(medicationId);
        if (lastShown == null) return false;

        long now = com.example.med_sample.utils.TimeUtils.getCorrectedTimeMillis();
        // Don't show again within 10 minutes
        return (now - lastShown) < 10 * 60 * 1000;
    }

    private void markDialogAsShown(String medicationId) {
        long now = com.example.med_sample.utils.TimeUtils.getCorrectedTimeMillis();
        dialogTimestamps.put(medicationId, now);
        recentlyShownDialogs.add(medicationId);
    }

    // Clear dialog tracking when medication is taken
    private void clearDialogTracking(String medicationId) {
        recentlyShownDialogs.remove(medicationId);
        dialogTimestamps.remove(medicationId);
    }

    private boolean isTimeToTakeMedicine(Medication medication) {
        long trustedNow = com.example.med_sample.utils.TimeUtils.getCorrectedTimeMillis();
        long medicationTime = medication.getTime();
        long timeDifference = medicationTime - trustedNow;

        // Show dialog if:
        // - Within 15 minutes before scheduled time (early reminder)
        // - At exact time (±2 minutes for precision)
        // - Up to 30 minutes after scheduled time (late reminder)
        return (timeDifference >= -30 * 60 * 1000) && (timeDifference <= 15 * 60 * 1000);
    }

    private String getMedicationTimingState(Medication medication) {
        long trustedNow = com.example.med_sample.utils.TimeUtils.getCorrectedTimeMillis();
        long medicationTime = medication.getTime();
        long timeDifference = medicationTime - trustedNow;

        if (timeDifference > 2 * 60 * 1000) {
            return "EARLY"; // More than 2 minutes early
        } else if (Math.abs(timeDifference) <= 2 * 60 * 1000) {
            return "EXACT"; // Within 2 minutes of exact time
        } else {
            return "LATE"; // Past the scheduled time
        }
    }

    private void showMedicationReminderDialog(String medicineName, String time, String scheduleId) {
        // Check if medicine is already taken
        String currentDate = Calendar.getInstance().get(Calendar.YEAR) + "-" +
                String.format("%02d", (Calendar.getInstance().get(Calendar.MONTH) + 1)) + "-" +
                String.format("%02d", Calendar.getInstance().get(Calendar.DAY_OF_MONTH));

        repository.isMedicationTaken(scheduleId, currentDate, new MedicationRepository.MedicationTakenCallback() {
            @Override
            public void onTaken(boolean isTaken) {
                if (!isTaken) {
                    // Find the medication to get timing state
                    Medication targetMedication = null;
                    for (Medication med : medicineSchedules) {
                        if (med.getId().equals(scheduleId)) {
                            targetMedication = med;
                            break;
                        }
                    }

                    if (targetMedication != null) {
                        showEnhancedMedicationModal(targetMedication);
                    } else {
                        // Fallback to basic dialog if medication not found in current list
                        showBasicMedicationDialog(medicineName, time, scheduleId);
                    }
                }
            }

            @Override
            public void onError(Exception e) {
                Log.e("Database", "Error checking if medicine is taken: " + e.getMessage());
            }
        });
    }

    private void showBasicMedicationDialog(String medicineName, String time, String scheduleId) {
        new AlertDialog.Builder(MedicinescheduleActivity.this)
                .setTitle("Medication Reminder")
                .setMessage("Time to take " + medicineName + " at " + time)
                .setPositiveButton("Done", (dialog, which) -> markMedicineAsTaken(scheduleId))
                .setNegativeButton("Later", (dialog, which) -> scheduleLaterReminder(medicineName, time, scheduleId))
                .setCancelable(false)
                .show();
    }

    private void showEnhancedMedicationModal(Medication medication) {
        String medicineName = medication.getName();
        String time = formatTimeFromTimestamp(medication.getTime());
        String scheduleId = medication.getId();
        String timingState = getMedicationTimingState(medication);

        // Create custom dialog layout programmatically for better control
        AlertDialog.Builder builder = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog);

        // Create custom view
        LinearLayout dialogView = new LinearLayout(this);
        dialogView.setOrientation(LinearLayout.VERTICAL);
        dialogView.setPadding(60, 40, 60, 20);
        dialogView.setBackgroundColor(getResources().getColor(android.R.color.white));

        // Title
        TextView titleView = new TextView(this);
        titleView.setText("Medication Reminder");
        titleView.setTextSize(20);
        titleView.setTypeface(null, android.graphics.Typeface.BOLD);
        titleView.setTextColor(getResources().getColor(android.R.color.black));
        titleView.setGravity(android.view.Gravity.CENTER);
        titleView.setPadding(0, 0, 0, 20);
        dialogView.addView(titleView);

        // Message based on timing state
        TextView messageView = new TextView(this);
        messageView.setTextSize(16);
        messageView.setTextColor(getResources().getColor(android.R.color.black));
        messageView.setGravity(android.view.Gravity.CENTER);
        messageView.setPadding(0, 0, 0, 30);

        String message;
        int messageColor;
        switch (timingState) {
            case "EARLY":
                message = "📅 Get ready!\n\n" + medicineName + " is scheduled for " + time +
                        "\n\nYou can take it now or wait until the scheduled time.";
                messageColor = getResources().getColor(android.R.color.holo_blue_dark);
                break;
            case "EXACT":
                message = "⏰ It's time!\n\n" + medicineName + " is scheduled for " + time +
                        "\n\nPlease take your medication now.";
                messageColor = getResources().getColor(android.R.color.holo_green_dark);
                break;
            case "LATE":
                message = "Don't forget!\n\n" + medicineName + " was scheduled for " + time +
                        "\n\nPlease take your medication as soon as possible.";
                messageColor = getResources().getColor(android.R.color.holo_orange_dark);
                break;
            default:
                message = "Time to take " + medicineName + " at " + time;
                messageColor = getResources().getColor(android.R.color.black);
                break;
        }

        messageView.setText(message);
        messageView.setTextColor(messageColor);
        dialogView.addView(messageView);

        // Medication name highlight
        TextView medNameView = new TextView(this);
        medNameView.setText(medicineName);
        medNameView.setTextSize(18);
        medNameView.setTypeface(null, android.graphics.Typeface.BOLD);
        medNameView.setTextColor(getResources().getColor(android.R.color.holo_blue_dark));
        medNameView.setGravity(android.view.Gravity.CENTER);
        medNameView.setPadding(20, 10, 20, 30);
        medNameView.setBackgroundColor(getResources().getColor(android.R.color.holo_blue_bright));
        dialogView.addView(medNameView);

        // Button container
        LinearLayout buttonContainer = new LinearLayout(this);
        buttonContainer.setOrientation(LinearLayout.HORIZONTAL);
        buttonContainer.setGravity(android.view.Gravity.CENTER);
        buttonContainer.setPadding(0, 20, 0, 0);

        // Later button
        android.widget.Button laterButton = new android.widget.Button(this);
        laterButton.setText("Later");
        laterButton.setTextColor(getResources().getColor(android.R.color.white));
        laterButton.setBackgroundColor(getResources().getColor(android.R.color.holo_orange_dark));
        laterButton.setPadding(40, 20, 40, 20);
        LinearLayout.LayoutParams laterParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        laterParams.setMargins(0, 0, 20, 0);
        laterButton.setLayoutParams(laterParams);

        // Done button
        android.widget.Button doneButton = new android.widget.Button(this);
        doneButton.setText("Done");
        doneButton.setTextColor(getResources().getColor(android.R.color.white));
        doneButton.setBackgroundColor(getResources().getColor(android.R.color.holo_green_dark));
        doneButton.setPadding(40, 20, 40, 20);
        LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        doneParams.setMargins(20, 0, 0, 0);
        doneButton.setLayoutParams(doneParams);

        buttonContainer.addView(laterButton);
        buttonContainer.addView(doneButton);
        dialogView.addView(buttonContainer);

        // Create and show dialog
        AlertDialog dialog = builder.setView(dialogView)
                .setCancelable(false)
                .create();

        // Set button click listeners
        laterButton.setOnClickListener(v -> {
            dialog.dismiss();
            scheduleLaterReminder(medicineName, time, scheduleId);
        });

        doneButton.setOnClickListener(v -> {
            dialog.dismiss();
            markMedicineAsTaken(scheduleId);
        });

        dialog.show();

        // Make dialog full-width and add some styling
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    (int)(getResources().getDisplayMetrics().widthPixels * 0.9),
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            dialog.getWindow().setBackgroundDrawableResource(android.R.drawable.dialog_holo_light_frame);
        }
    }

    private void markMedicineAsTaken(String scheduleId) {
        String currentDate = Calendar.getInstance().get(Calendar.YEAR) + "-" +
                String.format("%02d", (Calendar.getInstance().get(Calendar.MONTH) + 1)) + "-" +
                String.format("%02d", Calendar.getInstance().get(Calendar.DAY_OF_MONTH));

        repository.markMedicationAsTaken(scheduleId, new MedicationRepository.MedicationOperationCallback() {
            @Override
            public void onSuccess() {
                runOnUiThread(() -> {
                    Toast.makeText(MedicinescheduleActivity.this, "Medication marked as taken", Toast.LENGTH_SHORT).show();
                    // Cancel any pending reminders for this medication
                    cancelPendingReminders(scheduleId);
                    // Clear dialog tracking
                    clearDialogTracking(scheduleId);
                    // Refresh the view to update UI
                    loadMedicineSchedulesForDate(selectedDate);
                });
            }

            @Override
            public void onError(Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(MedicinescheduleActivity.this, "Error marking medication: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void cancelPendingReminders(String scheduleId) {
        // Cancel any pending notifications for this medication
        NotificationManager notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (notificationManager != null) {
            notificationManager.cancel(scheduleId.hashCode());
        }
    }

    private void scheduleLaterReminder(String medicineName, String time, String scheduleId) {
        // Show options for how long to wait
        String[] options = {"15 minutes", "30 minutes", "1 hour"};
        int[] delays = {15, 30, 60}; // minutes

        new AlertDialog.Builder(this)
                .setTitle("Remind Me Later")
                .setMessage("When would you like to be reminded about " + medicineName + "?")
                .setItems(options, (dialog, which) -> {
                    int delayMinutes = delays[which];
                    scheduleDelayedReminder(medicineName, time, scheduleId, delayMinutes);

                    new AlertDialog.Builder(this)
                            .setTitle("Reminder Scheduled")
                            .setMessage("You will be reminded to take " + medicineName + " in " + options[which] + ".")
                            .setPositiveButton("OK", null)
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void scheduleDelayedReminder(String medicineName, String time, String scheduleId, int delayMinutes) {
        // Create a delayed reminder using AlarmManager
        Calendar reminderTime = Calendar.getInstance();
        reminderTime.setTimeInMillis(com.example.med_sample.utils.TimeUtils.getCorrectedTimeMillis());
        reminderTime.add(Calendar.MINUTE, delayMinutes);

        // Use NotificationScheduler to create the delayed reminder
        com.example.med_sample.utils.NotificationScheduler.scheduleNotification(
                this,
                medicineName,
                "Delayed reminder",
                reminderTime.getTimeInMillis()
        );

        Log.d("DelayedReminder", "Scheduled delayed reminder for " + medicineName +
                " in " + delayMinutes + " minutes at " +
                formatTimeFromTimestamp(reminderTime.getTimeInMillis()));
    }

    private Calendar getNextAvailableTime(String intakeSchedule, Calendar currentTime) {
        Calendar nextTime = Calendar.getInstance();
        nextTime.setTimeInMillis(currentTime.getTimeInMillis());

        if (intakeSchedule.equalsIgnoreCase("Twice a day")) {
            // For twice a day, set to next available time (morning or evening)
            int currentHour = currentTime.get(Calendar.HOUR_OF_DAY);
            if (currentHour < 8) {
                nextTime.set(Calendar.HOUR_OF_DAY, 8);
                nextTime.set(Calendar.MINUTE, 0);
            } else if (currentHour < 20) {
                nextTime.set(Calendar.HOUR_OF_DAY, 20);
                nextTime.set(Calendar.MINUTE, 0);
            } else {
                // If it's past 8 PM, schedule for next day morning
                nextTime.add(Calendar.DAY_OF_MONTH, 1);
                nextTime.set(Calendar.HOUR_OF_DAY, 8);
                nextTime.set(Calendar.MINUTE, 0);
            }
        } else {
            // For once a day, set to next day at 8 AM
            nextTime.add(Calendar.DAY_OF_MONTH, 1);
            nextTime.set(Calendar.HOUR_OF_DAY, 8);
            nextTime.set(Calendar.MINUTE, 0);
        }

        nextTime.set(Calendar.SECOND, 0);
        nextTime.set(Calendar.MILLISECOND, 0);
        return nextTime;
    }

    // Utility method to clear all local medications for a user
    private void clearLocalMedicationsForUser(String userId) {
        repository.deleteAllMedicationsForUser(userId);
    }

    // Example usage: call this method where appropriate (e.g., after login, or via a debug button)
    private void clearAllRelevantLocalMedications() {
        clearLocalMedicationsForUser("iEM2VZZPoOc4opHSGOeUlXlNNc03"); // old user
        clearLocalMedicationsForUser("OgxXuPzrRQcqiBNA3g3Y2jp7mPW2"); // new user
    }

    private void showUpcomingMedicationsModal() {
        // Get all medications for today from the loaded medicineSchedules list
        List<Medication> upcoming = new ArrayList<>();
        long now = com.example.med_sample.utils.TimeUtils.getCorrectedTimeMillis();
        long oneHourLater = now + 60 * 60 * 1000;
        for (Medication med : medicineSchedules) {
            long medTime = med.getTime();
            if (!med.isDeleted() && !med.isTaken() && medTime >= now && medTime <= oneHourLater) {
                upcoming.add(med);
            }
        }
        if (!upcoming.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (Medication med : upcoming) {
                sb.append("- ")
                        .append(med.getName())
                        .append(" at ")
                        .append(formatTimeFromTimestamp(med.getTime()))
                        .append("\n");
            }
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Upcoming Medications")
                    .setMessage("You have the following medications due within the next hour:\n\n" + sb.toString())
                    .setPositiveButton("OK", null)
                    .show();
        }
    }

    // Test method to demonstrate modal dialog functionality
    private void testModalDialog() {
        // Create a test medication for demonstration
        Medication testMed = new Medication();
        testMed.setId("test_modal_" + System.currentTimeMillis());
        testMed.setName("Test Medication");
        testMed.setTime(System.currentTimeMillis() + 5 * 60 * 1000); // 5 minutes from now
        testMed.setIntakeSchedule("Once daily");
        testMed.setDate(selectedDate);
        testMed.setTaken(false);
        testMed.setDeleted(false);

        // Show the enhanced modal
        showEnhancedMedicationModal(testMed);
    }

    // Method to manually trigger modal for testing
    public void showTestModal() {
        runOnUiThread(() -> testModalDialog());
    }

    private void startPeriodicMedicationCheck() {
        if (medicationCheckHandler == null) {
            medicationCheckHandler = new android.os.Handler();
        }

        if (medicationCheckRunnable == null) {
            medicationCheckRunnable = new Runnable() {
                @Override
                public void run() {
                    if (isActivityActive) {
                        checkPendingMedications();
                        // Check every 2 minutes for responsive modal dialogs
                        medicationCheckHandler.postDelayed(this, 2 * 60 * 1000);
                    }
                }
            };
        }

        // Start checking immediately, then every 2 minutes
        medicationCheckHandler.post(medicationCheckRunnable);
    }

    private void stopPeriodicMedicationCheck() {
        if (medicationCheckHandler != null && medicationCheckRunnable != null) {
            medicationCheckHandler.removeCallbacks(medicationCheckRunnable);
        }
    }

    /**
     * Creates test medications for modal dialog testing
     */
    private void createTestMedications() {
        Calendar trustedNow = Calendar.getInstance();
        trustedNow.setTimeInMillis(com.example.med_sample.utils.TimeUtils.getCorrectedTimeMillis());

        String currentDate = String.format("%d-%02d-%02d",
                trustedNow.get(Calendar.YEAR),
                trustedNow.get(Calendar.MONTH) + 1,
                trustedNow.get(Calendar.DAY_OF_MONTH));

        Log.d("TestData", "Creating test medications for date: " + currentDate);

        // Test scenario 1: Medication due in 5 minutes (should show EARLY dialog)
        Calendar futureTime = (Calendar) trustedNow.clone();
        futureTime.add(Calendar.MINUTE, 5);
        createTestMedication("Aspirin", "once a day", futureTime.getTimeInMillis(), currentDate);

        // Test scenario 2: Medication due now (should show EXACT dialog)
        Calendar exactTime = (Calendar) trustedNow.clone();
        createTestMedication("Vitamin D", "twice a day", exactTime.getTimeInMillis(), currentDate);

        // Test scenario 3: Medication overdue by 10 minutes (should show LATE dialog)
        Calendar pastTime = (Calendar) trustedNow.clone();
        pastTime.add(Calendar.MINUTE, -10);
        createTestMedication("Blood Pressure Med", "once a day", pastTime.getTimeInMillis(), currentDate);

        // Test scenario 4: Medication due in 20 minutes (should show EARLY dialog)
        Calendar futureTime2 = (Calendar) trustedNow.clone();
        futureTime2.add(Calendar.MINUTE, 20);
        createTestMedication("Multivitamin", "once a day", futureTime2.getTimeInMillis(), currentDate);

        // Test scenario 5: Medication overdue by 25 minutes (should show LATE dialog)
        Calendar pastTime2 = (Calendar) trustedNow.clone();
        pastTime2.add(Calendar.MINUTE, -25);
        createTestMedication("Omega 3", "twice a day", pastTime2.getTimeInMillis(), currentDate);

        Toast.makeText(this, "Test medications created! They will appear in 2 seconds.", Toast.LENGTH_LONG).show();
        Log.d("TestData", "Test medications created successfully");
    }

    private void createTestMedication(String name, String intakeSchedule, long timeInMillis, String date) {
        String medId = "test_" + name.toLowerCase().replace(" ", "_") + "_" + System.currentTimeMillis();

        com.example.med_sample.data.model.Medication medication =
                new com.example.med_sample.data.model.Medication(medId, name, intakeSchedule, timeInMillis, 7);
        medication.setDate(date);
        medication.setUserId(FirebaseAuth.getInstance().getCurrentUser().getUid());
        medication.setTaken(false);
        medication.setDeleted(false);
        medication.setCompleted(false);

        // Save to both local database and Firebase
        repository.saveMedication(medication, date, new com.example.med_sample.data.repository.MedicationRepository.MedicationOperationCallback() {
            @Override
            public void onSuccess() {
                Log.d("TestData", "Test medication saved: " + name + " at " + new java.util.Date(timeInMillis));
            }

            @Override
            public void onError(Exception e) {
                Log.e("TestData", "Error saving test medication " + name + ": " + e.getMessage());
            }
        });
    }

    /**
     * Returns the next scheduled time (in millis) from a list of scheduled times.
     * If all times for today have passed, returns the first scheduled time for tomorrow.
     * @param scheduledTimes List of scheduled times in millis (should include today and tomorrow)
     * @param currentTimeMillis Current time in millis
     * @return Next scheduled time in millis
     */
    private Long getNextScheduledTime(List<Long> scheduledTimes, long currentTimeMillis) {
        if (scheduledTimes == null || scheduledTimes.isEmpty()) return null;
        Collections.sort(scheduledTimes);
        for (Long time : scheduledTimes) {
            if (time > currentTimeMillis) {
                return time;
            }
        }
        // If all times for today have passed, return the first scheduled time for tomorrow
        // (Assumes scheduledTimes contains tomorrow's times as well)
        return scheduledTimes.get(0);
    }
}