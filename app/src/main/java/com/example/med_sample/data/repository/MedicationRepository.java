package com.example.med_sample.data.repository;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import com.example.med_sample.data.database.MedicationDatabase;
import com.example.med_sample.data.model.Medication;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.example.med_sample.utils.PasswordHasher;
import com.example.med_sample.utils.TimeUtils;
import com.example.med_sample.utils.NotificationScheduler;
import com.example.med_sample.ml.VocabularyManager;

public class MedicationRepository {
    private static final String TAG = "MedicationRepository";

    private final MedicationDatabase database;
    private DatabaseReference remoteDb;
    private final Context context;
    private String userId;
    private final ExecutorService executor;
    private final Handler mainHandler;
    private VocabularyManager vocabularyManager;

    // Singleton instance
    private static MedicationRepository INSTANCE;

    private MedicationRepository(Context context) {
        this.context = context.getApplicationContext();
        this.database = MedicationDatabase.getDatabase(context);
        this.executor = Executors.newFixedThreadPool(4);
        this.mainHandler = new Handler(Looper.getMainLooper());

        // Initialize vocabulary manager for automatic learning
        try {
            this.vocabularyManager = VocabularyManager.getInstance(context);
        } catch (Exception e) {
            Log.w(TAG, "Could not initialize VocabularyManager for auto-learning", e);
            this.vocabularyManager = null;
        }

        // Initialize Firebase
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Log.e(TAG, "No authenticated user found");
            this.userId = "";
            this.remoteDb = null;
            return;
        }

        this.userId = user.getUid();
        DatabaseReference dbRef = null;
        try {
            // Ensure the path matches the security rules exactly
            dbRef = FirebaseDatabase.getInstance()
                    .getReference("users")
                .child(userId)
                .child("medicine_schedule");

            Log.d(TAG, "Firebase reference initialized for user: " + userId);
        } catch (Exception e) {
            Log.e(TAG, "Error initializing Firebase references", e);
        }

        // Set remoteDb once, either to the initialized reference or null if initialization failed
        this.remoteDb = dbRef;

        // Now that remoteDb is initialized, sync if network is available
        if (this.remoteDb != null && isNetworkAvailable()) {
            // Run sync on background thread
            executor.execute(() -> {
                try {
                    // Now safe to call because remoteDb is initialized
            syncFromFirebase();
                } catch (Exception e) {
                    Log.e(TAG, "Error during initial sync", e);
                }
            });
        }
    }

    private void ensureUserAuthenticated() {
        // Defensive: don't throw here. Many operations can work in local-only mode.
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Log.w(TAG, "User not authenticated; proceeding with local-only operations");
            return;
        }

        String currentUid = currentUser.getUid();

        // If we don't have a userId or remoteDb (constructed before login), try to initialize lazily
        if (this.userId == null || this.userId.isEmpty() || this.remoteDb == null) {
            try {
                this.userId = currentUid;
                this.remoteDb = FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(this.userId)
                        .child("medicine_schedule");
                Log.d(TAG, "Firebase reference lazily initialized for user: " + this.userId);
            } catch (Exception e) {
                Log.e(TAG, "Error lazily initializing Firebase reference", e);
                // keep remoteDb as null and allow local-only operations
                this.remoteDb = null;
            }
        } else if (!currentUid.equals(this.userId)) {
            // User changed (re-login), reinitialize
            try {
                this.userId = currentUid;
                this.remoteDb = FirebaseDatabase.getInstance()
                        .getReference("users")
                        .child(this.userId)
                        .child("medicine_schedule");
                Log.d(TAG, "Firebase reference re-initialized for new user: " + this.userId);
            } catch (Exception e) {
                Log.e(TAG, "Error re-initializing Firebase reference for new user", e);
                this.remoteDb = null;
            }
        }

        Log.d(TAG, "ensureUserAuthenticated completed. remoteDb=" + (this.remoteDb != null) + ", userId=" + this.userId);
    }

    public static MedicationRepository getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (MedicationRepository.class) {
                if (INSTANCE == null) {
                    INSTANCE = new MedicationRepository(context);
                }
            }
        }
        return INSTANCE;
    }

    // Search medications - first check local, then remote if needed
    public void searchMedications(String query, MedicationCallback callback) {
        executor.execute(() -> {
            // Format the query for SQL LIKE
            String formattedQuery = "%" + query + "%";

            // First try local database - only get active (non-deleted) medications
            List<Medication> localResults = database.medicationDao().searchActiveMedications(formattedQuery);

            if (!localResults.isEmpty()) {
                // We have local results
                mainHandler.post(() -> callback.onMedicationsLoaded(localResults));
            } else {
                // If no local results, try Firebase (when online)
                mainHandler.post(() -> {
                    if (isNetworkAvailable()) {
                        searchFirebase(query, callback);
                    } else {
                        callback.onMedicationsLoaded(new ArrayList<>());
                    }
                });
            }
        });
    }

    // Search in Firebase
    private void searchFirebase(String query, MedicationCallback callback) {
        String formattedQuery = query.toLowerCase();

        if (remoteDb == null) {
            Log.w(TAG, "searchFirebase called but remoteDb is null; returning empty results (local-only mode)");
            mainHandler.post(() -> callback.onMedicationsLoaded(new ArrayList<>()));
            return;
        }

        remoteDb.orderByChild("medicineName")
                .startAt(formattedQuery)
                .endAt(formattedQuery + "\uf8ff")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        List<Medication> medications = new ArrayList<>();

                        for (DataSnapshot dateSnapshot : snapshot.getChildren()) {
                            String dateKey = dateSnapshot.getKey();
                            for (DataSnapshot medSnapshot : dateSnapshot.getChildren()) {
                                MedicineSchedule schedule = medSnapshot.getValue(MedicineSchedule.class);
                                if (schedule != null) {
                                    Medication medication = new Medication(
                                        schedule.getId(),
                                        schedule.getMedicineName(),
                                        schedule.getIntakeSchedule(),
                                        schedule.getTime(),
                                        schedule.getDurationInDays()  // Use duration from schedule
                                    );
                                    medication.setDate(dateKey);
                                    medication.setDeleted(schedule.isDeleted());
                                    medication.setCompleted(schedule.isCompleted());
                                    medication.setCompletionDate(schedule.getCompletionDate());
                                    medication.setUserId(schedule.getUserId());
                                medications.add(medication);

                                // Save to local database
                                executor.execute(() -> {
                                    medication.setSynced(true);
                                    database.medicationDao().insertMedication(medication);
                                });
                                }
                            }
                        }

                        callback.onMedicationsLoaded(medications);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.e(TAG, "Firebase search failed", error.toException());
                        callback.onError(error.toException());
                    }
                });
    }

    // Robust: Sync medications from Firebase to local SQLite without full wipe
    public void syncFromFirebase() {
        if (remoteDb == null) {
            Log.e(TAG, "Cannot sync: remoteDb is null (user not authenticated)");
            return;
        }
        try {
            ensureUserAuthenticated();
        } catch (Exception e) {
            Log.e(TAG, "Authentication check failed during sync", e);
            return;
        }
        Log.d(TAG, "Starting robust sync from Firebase...");
        remoteDb.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                executor.execute(() -> {
                    try {
                        // 1. Collect all non-deleted medications from Firebase
                        java.util.Set<String> firebaseMedIds = new java.util.HashSet<>();
                        java.util.Set<String> firebaseDeletedMedIds = new java.util.HashSet<>();
                        java.util.List<Medication> firebaseMedications = new ArrayList<>();
                        for (DataSnapshot dateSnapshot : snapshot.getChildren()) {
                            String date = dateSnapshot.getKey();
                            for (DataSnapshot medSnapshot : dateSnapshot.getChildren()) {
                                try {
                                    MedicineSchedule schedule = medSnapshot.getValue(MedicineSchedule.class);
                                    if (schedule != null) {
                                        if (schedule.getUserId() != null && PasswordHasher.verifyPassword(userId, schedule.getUserId())) {
                                            if (schedule.isDeleted()) {
                                                firebaseDeletedMedIds.add(schedule.getId());
                                                continue;
                                            }
                                            firebaseMedIds.add(schedule.getId());
                                            Medication medication = new Medication(
                                                schedule.getId(),
                                                schedule.getMedicineName(),
                                                schedule.getIntakeSchedule(),
                                                schedule.getTime(),
                                                schedule.getDurationInDays()
                                            );
                                            medication.setDate(date);
                                            medication.setDeleted(false);
                                            medication.setCompleted(schedule.isCompleted());
                                            medication.setCompletionDate(schedule.getCompletionDate());
                                            medication.setUserId(schedule.getUserId());
                                            medication.setSynced(true);
                                            firebaseMedications.add(medication);
                                        }
                                    }
                                } catch (Exception e) {
                                    Log.e(TAG, "Error processing medication: " + medSnapshot.getKey(), e);
                                }
                            }
                        }
                        // 2. Insert/update all non-deleted medications from Firebase
                        for (Medication firebaseMed : firebaseMedications) {
                            database.medicationDao().insertMedication(firebaseMed);
                        }
                        // 3. Remove any local medication not present in Firebase or marked as deleted in Firebase
                        List<Medication> allLocalMeds = database.medicationDao().getAllMedications();
                        for (Medication localMed : allLocalMeds) {
                            if (!firebaseMedIds.contains(localMed.getId()) || firebaseDeletedMedIds.contains(localMed.getId())) {
                                database.medicationDao().deleteMedication(localMed.getId());
                                Log.d(TAG, "SYNC: Hard deleted local medication not in Firebase or marked deleted: " + localMed.getId());
                            }
                        }
                        // 4. Log final state
                        List<Medication> finalLocalMeds = database.medicationDao().getAllActiveMedications();
                        StringBuilder localIds = new StringBuilder();
                        for (Medication med : finalLocalMeds) {
                            localIds.append(med.getId()).append(" (").append(med.getName()).append("), ");
                        }
                        Log.d(TAG, "SYNC COMPLETE: Final local medications: " + localIds.toString());
                        // 5. Clean up old soft-deleted medications
                        cleanupOldDeletedMedications(7, new MedicationOperationCallback() {
                            @Override
                            public void onSuccess() {
                                Log.d(TAG, "Cleanup completed after sync");
                            }
                            @Override
                            public void onError(Exception e) {
                                Log.e(TAG, "Error during cleanup: " + e.getMessage());
                            }
                        });
                    } catch (Exception e) {
                        Log.e(TAG, "Error during robust sync from Firebase", e);
                    }
                });
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Firebase sync failed", error.toException());
            }
        });
    }

    // Upload any local changes to Firebase
    public void syncToFirebase() {
        try {
            ensureUserAuthenticated();
            if (remoteDb == null) {
                Log.w(TAG, "syncToFirebase called but remoteDb is null; skipping sync (local-only mode)");
                return;
            }
        if (!isNetworkAvailable()) {
                Log.d(TAG, "Network not available, skipping sync to Firebase");
            return;
        }

            Log.d(TAG, "Starting sync to Firebase...");

        executor.execute(() -> {
            List<Medication> unsyncedMedications = database.medicationDao().getUnsyncedMedications();
                Log.d(TAG, "Found " + unsyncedMedications.size() + " unsynced medications");

            for (Medication medication : unsyncedMedications) {
                    String dateKey = medication.getDate();
                    if (dateKey == null || dateKey.isEmpty()) {
                        Log.w(TAG, "Skipping medication without date: " + medication.getId());
                        continue;
                    }

                    Log.d(TAG, "Syncing medication: " + medication.getId() + " for date: " + dateKey);

                    try {
                        // Hash the user ID if it's not already hashed
                        String userIdToUse = medication.getUserId();
                        if (userIdToUse == null || userIdToUse.isEmpty()) {
                            userIdToUse = PasswordHasher.hashUserId(userId);
                            medication.setUserId(userIdToUse);
                            Log.d(TAG, "Using hashed user ID: " + userIdToUse);
                        }

                        MedicineSchedule schedule = new MedicineSchedule(
                            medication.getId(),
                            medication.getName(),
                            medication.getIntakeSchedule(),
                            medication.getTime(),
                            medication.getDurationInDays()
                        );
                        schedule.setDeleted(medication.isDeleted());
                        schedule.setCompleted(medication.isCompleted());
                        schedule.setCompletionDate(medication.getCompletionDate());
                        schedule.setUserId(userIdToUse);

                        if (remoteDb == null) {
                            Log.w(TAG, "Remote DB is null while attempting to sync medication: " + medication.getId() + "; skipping this item");
                            continue;
                        }

                        DatabaseReference medRef = remoteDb.child(dateKey).child(medication.getId());
                        Log.d(TAG, "Firebase path: " + medRef.toString());

                        medRef.setValue(schedule)
                        .addOnSuccessListener(aVoid -> {
                            // Mark as synced in local DB
                            executor.execute(() -> database.medicationDao().markAsSynced(medication.getId()));
                            Log.d(TAG, "Medication synced to Firebase: " + medication.getName());
                        })
                              .addOnFailureListener(e -> {
                                  Log.e(TAG, "Failed to sync medication to Firebase: " + e.getMessage(), e);
                                  // Try to get more detailed error information
                                  if (e.getCause() != null) {
                                      Log.e(TAG, "Cause: " + e.getCause().getMessage());
            }
        });
                    } catch (Exception e) {
                        Log.e(TAG, "Error during sync of medication " + medication.getId(), e);
                    }
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error in syncToFirebase", e);
        }
    }

    // Add a new medication (to both local and Firebase if connected)
    public void addMedication(Medication medication, MedicationOperationCallback callback) {
        ensureUserAuthenticated();
        if (medication.getId() == null || medication.getId().isEmpty()) {
            medication.setId(UUID.randomUUID().toString());
        }

        medication.setLastUpdated(System.currentTimeMillis());
        String dateKey = medication.getDate();

        // Schedule notifications for this medication
        com.example.med_sample.utils.NotificationScheduler.scheduleNotification(
            context,
            medication.getName(),
            medication.getIntakeSchedule(),
            medication.getTime()
        );

        // First add to local database
        executor.execute(() -> {
            database.medicationDao().insertMedication(medication);

            // Then try to sync to Firebase if online
            if (isNetworkAvailable()) {
                MedicineSchedule schedule = new MedicineSchedule(
                    medication.getId(),
                    medication.getName(),
                    medication.getIntakeSchedule(),
                    medication.getTime(),
                    medication.getDurationInDays()
                );
                schedule.setDeleted(medication.isDeleted());
                schedule.setCompleted(medication.isCompleted());
                schedule.setCompletionDate(medication.getCompletionDate());
                schedule.setUserId(medication.getUserId());

        if (remoteDb == null) {
            Log.w(TAG, "Remote DB is null while attempting to add medication: " + medication.getId() + "; will remain unsynced");
            mainHandler.post(() -> callback.onSuccess());
            return;
        }

        remoteDb.child(dateKey)
            .child(medication.getId())
            .setValue(schedule)
                        .addOnSuccessListener(aVoid -> {
                            medication.setSynced(true);
                            database.medicationDao().updateMedication(medication);
                            mainHandler.post(() -> callback.onSuccess());
                        })
                        .addOnFailureListener(e -> {
                            mainHandler.post(() -> callback.onError(e));
                        });
            } else {
                // Successfully added locally, but not synced
                mainHandler.post(() -> callback.onSuccess());
            }
        });
    }

    // Get a medication by ID
    public void getMedicationById(String medicationId, MedicationItemCallback callback) {
        ensureUserAuthenticated();
        executor.execute(() -> {
            Medication medication = database.medicationDao().getMedicationById(medicationId);

            if (medication != null) {
                mainHandler.post(() -> callback.onMedicationLoaded(medication));
            } else if (isNetworkAvailable()) {
                // Try from Firebase if remoteDb is available
                if (remoteDb == null) {
                    Log.w(TAG, "Remote DB is null but network is available; cannot fetch from Firebase");
                    mainHandler.post(() -> callback.onMedicationNotFound());
                    return;
                }

                // Try from Firebase
                remoteDb.child(medicationId).get()
                        .addOnSuccessListener(dataSnapshot -> {
                            Medication remoteMed = dataSnapshot.getValue(Medication.class);
                            if (remoteMed != null) {
                                executor.execute(() -> database.medicationDao().insertMedication(remoteMed));
                                mainHandler.post(() -> callback.onMedicationLoaded(remoteMed));
                            } else {
                                mainHandler.post(() -> callback.onMedicationNotFound());
                            }
                        })
                        .addOnFailureListener(e -> mainHandler.post(() -> callback.onError(e)));
            } else {
                mainHandler.post(() -> callback.onMedicationNotFound());
            }
        });
    }

    // Add method to mark medication as taken
    public void markMedicationAsTaken(String medicationId, MedicationOperationCallback callback) {
        ensureUserAuthenticated();
        executor.execute(() -> {
            // Get the medication to get its date
            Medication medication = database.medicationDao().getMedicationById(medicationId);
            if (medication == null) {
                mainHandler.post(() -> callback.onError(new Exception("Medication not found")));
                return;
            }

            String dateKey = medication.getDate();
            if (dateKey == null || dateKey.isEmpty()) {
                mainHandler.post(() -> callback.onError(new Exception("Medication has no date")));
                return;
            }

            // Update local database
            database.medicationDao().markMedicationAsTaken(medicationId);

            // If online, update Firebase
            if (isNetworkAvailable()) {
                if (remoteDb == null) {
                    Log.w(TAG, "Remote DB is null while attempting to mark medication as taken: " + medicationId + "; marking locally only");
                    mainHandler.post(() -> callback.onSuccess());
                    return;
                }

                remoteDb.child(dateKey)
                        .child(medicationId)
                        .child("isCompleted")
                        .setValue(true)
                    .addOnSuccessListener(aVoid -> {
                        database.medicationDao().markAsSynced(medicationId);
                        mainHandler.post(() -> callback.onSuccess());
                    })
                    .addOnFailureListener(e -> {
                        mainHandler.post(() -> callback.onError(e));
                    });
            } else {
                mainHandler.post(() -> callback.onSuccess());
            }
        });
    }

    // Add method to get medication schedule
    public void getMedicationSchedule(String date, MedicationScheduleCallback callback) {
        ensureUserAuthenticated();
        executor.execute(() -> {
            // First try local database - filter out deleted medications
            List<Medication> localSchedules = database.medicationDao().getMedicationsForDate(date);
            // Additional filter to exclude deleted medications that might not be caught by SQL query
            List<Medication> nonDeletedSchedules = new ArrayList<>();
            for (Medication med : localSchedules) {
                if (!med.isDeleted()) {
                    nonDeletedSchedules.add(med);
                }
            }

            // Always return local data first
            mainHandler.post(() -> callback.onScheduleLoaded(nonDeletedSchedules));

            // If online and authenticated, sync with Firebase
            if (isNetworkAvailable() && remoteDb != null) {
                remoteDb.child(date).addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        List<Medication> medications = new ArrayList<>();
                        for (DataSnapshot dataSnapshot : snapshot.getChildren()) {
                            // Check if this medication is marked as deleted in Firebase
                            Boolean isDeleted = dataSnapshot.child("isDeleted").getValue(Boolean.class);
                            if (isDeleted != null && isDeleted) {
                                Log.d(TAG, "Skipping deleted medication from Firebase: " + dataSnapshot.child("medicineName").getValue(String.class));
                                continue; // Skip deleted medications
                            }

                            String medicineName = dataSnapshot.child("medicineName").getValue(String.class);
                            String intakeSchedule = dataSnapshot.child("intakeSchedule").getValue(String.class);
                            Object timeObj = dataSnapshot.child("time").getValue();
                            long time;

                            // Handle different time value types
                            if (timeObj instanceof Long) {
                                time = (Long) timeObj;
                            } else if (timeObj instanceof String) {
                                try {
                                    time = Long.parseLong((String) timeObj);
                                } catch (NumberFormatException e) {
                                    time = System.currentTimeMillis();
                                }
                            } else {
                                time = System.currentTimeMillis();
                            }

                            if (medicineName != null && intakeSchedule != null) {
                                // Get duration from Firebase data
                                Object durationObj = dataSnapshot.child("durationInDays").getValue();
                                int duration = 0;
                                if (durationObj instanceof Long) {
                                    duration = ((Long) durationObj).intValue();
                                } else if (durationObj instanceof Integer) {
                                    duration = (Integer) durationObj;
                                } else if (durationObj instanceof String) {
                                    try {
                                        duration = Integer.parseInt((String) durationObj);
                                    } catch (NumberFormatException e) {
                                        duration = 7; // Default duration
                                    }
                                }

                                Log.d(TAG, "Loading medication: " + medicineName + " with duration: " + duration + " days");

                                Medication medication = new Medication(
                                    dataSnapshot.getKey(), // Use the Firebase key as ID
                                    medicineName,
                                    intakeSchedule,
                                    time,
                                    duration
                                );
                                medication.setDate(date);
                                medication.setDeleted(false); // Ensure it's marked as not deleted
                                medications.add(medication);

                                // Save to local database
                                executor.execute(() -> {
                                    medication.setSynced(true);
                                    database.medicationDao().insertMedication(medication);
                                });
                            }
                        }
                        // Update UI with latest data
                        mainHandler.post(() -> callback.onScheduleLoaded(medications));
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.e(TAG, "Error loading from Firebase: " + error.getMessage());
                        // If Firebase fails, we still have local data
                        mainHandler.post(() -> callback.onScheduleLoaded(nonDeletedSchedules));
                    }
                });
            }
        });
    }

    // Add new methods for medication management
    public void updateMedication(Medication medication, String dateKey, MedicationOperationCallback callback) {
        ensureUserAuthenticated();
        executor.execute(() -> {
            // Schedule notifications for this medication
            com.example.med_sample.utils.NotificationScheduler.scheduleNotification(
                context,
                medication.getName(),
                medication.getIntakeSchedule(),
                medication.getTime()
            );
            // Update local database
            database.medicationDao().updateMedication(medication);

            // If online, update Firebase
            if (isNetworkAvailable()) {
                MedicineSchedule schedule = new MedicineSchedule(
                    medication.getId(),
                    medication.getName(),
                    medication.getIntakeSchedule(),
                    medication.getTime(),
                    medication.getDurationInDays()
                );
                schedule.setDeleted(medication.isDeleted());
                schedule.setCompleted(medication.isCompleted());
                schedule.setCompletionDate(medication.getCompletionDate());
                schedule.setUserId(medication.getUserId());

                remoteDb.child(dateKey)
                        .child(medication.getId())
                        .setValue(schedule)
                    .addOnSuccessListener(aVoid -> {
                        medication.setSynced(true);
                        database.medicationDao().updateMedication(medication);
                        mainHandler.post(() -> callback.onSuccess());
                    })
                    .addOnFailureListener(e -> {
                        mainHandler.post(() -> callback.onError(e));
                    });
            } else {
                mainHandler.post(() -> callback.onSuccess());
            }
        });
    }

    public void deleteMedication(String medicationId, String dateKey, MedicationOperationCallback callback) {
        ensureUserAuthenticated();
        executor.execute(() -> {
            // Delete from local database
            database.medicationDao().deleteMedication(medicationId);
            Log.d("DELETE", "Deleted medication locally: " + medicationId);

            // If online, delete from Firebase
            if (isNetworkAvailable()) {
                remoteDb.child(dateKey)
                        .child(medicationId)
                        .removeValue()
                    .addOnSuccessListener(aVoid -> {
                        Log.d("DELETE", "Deleted medication from Firebase: " + medicationId);
                        mainHandler.post(() -> callback.onSuccess());
                    })
                    .addOnFailureListener(e -> {
                        Log.e("DELETE", "Failed to delete medication from Firebase: " + medicationId + ", error: " + e.getMessage());
                        mainHandler.post(() -> callback.onError(e));
                    });
            } else {
                mainHandler.post(() -> callback.onSuccess());
            }
        });
    }

    public void saveMedication(Medication medication, String dateKey, MedicationOperationCallback callback) {
        ensureUserAuthenticated();
        executor.execute(() -> {
            try {
                // Set the date field
                medication.setDate(dateKey);
                // Hash the user ID for security
                String hashedUserId = PasswordHasher.hashUserId(userId);
                medication.setUserId(hashedUserId);

                // 🤖 Automatic Learning: Learn medication names for improved OCR
                learnFromMedicationName(medication.getName());
                // Save to local database first
                database.medicationDao().insertMedication(medication);
                // If online, save to Firebase
                if (isNetworkAvailable()) {
                    // Create MedicineSchedule object
                    MedicineSchedule schedule = new MedicineSchedule(
                        medication.getId(),
                        medication.getName(),
                        medication.getIntakeSchedule(),
                        medication.getTime(),
                        medication.getDurationInDays()
                    );
                    schedule.setDeleted(medication.isDeleted());
                    schedule.setCompleted(medication.isCompleted());
                    schedule.setCompletionDate(medication.getCompletionDate());
                    schedule.setUserId(hashedUserId);
                    // Save to Firebase under the date key (guard remoteDb)
                    if (remoteDb == null) {
                        Log.w(TAG, "Remote DB is null while attempting to save medication: " + medication.getId() + "; will remain unsynced");
                        medication.setSynced(false);
                        database.medicationDao().updateMedication(medication);
                        mainHandler.post(callback::onSuccess);
                    } else {
                        remoteDb.child(dateKey)
                            .child(medication.getId())
                            .setValue(schedule)
                            .addOnSuccessListener(aVoid -> {
                                medication.setSynced(true);
                                database.medicationDao().updateMedication(medication);
                                mainHandler.post(callback::onSuccess);
                            })
                            .addOnFailureListener(e -> {
                                Log.e(TAG, "Error saving to Firebase: " + e.getMessage());
                                // If Firebase fails, mark as unsynced and update local DB
                                medication.setSynced(false);
                                database.medicationDao().updateMedication(medication);
                                mainHandler.post(() -> callback.onError(e));
                            });
                        }
                } else {
                    // If offline, just save locally
                    medication.setSynced(false);
                    database.medicationDao().updateMedication(medication);
                    mainHandler.post(callback::onSuccess);
                }
                // If it's a long-term prescription, schedule future dates
                if (medication.getDurationInDays() > 0) {
                    scheduleLongTermPrescription(medication, dateKey);
                }
            } catch (Exception e) {
                Log.e(TAG, "Error saving medication: " + e.getMessage());
                mainHandler.post(() -> callback.onError(e));
            }
        });
    }

    private void scheduleLongTermPrescription(Medication medication, String startDateKey) {
        try {
        // Parse the start date
        String[] dateParts = startDateKey.split("-");
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(TimeUtils.getCorrectedTimeMillis());
        calendar.set(Calendar.YEAR, Integer.parseInt(dateParts[0]));
        calendar.set(Calendar.MONTH, Integer.parseInt(dateParts[1]) - 1);
        calendar.set(Calendar.DAY_OF_MONTH, Integer.parseInt(dateParts[2]));

        // Calculate end date
        calendar.add(Calendar.DAY_OF_MONTH, medication.getDurationInDays());
        String endDateKey = String.format("%d-%02d-%02d",
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.DAY_OF_MONTH));

        // Reset calendar to start date
        calendar.set(Calendar.YEAR, Integer.parseInt(dateParts[0]));
        calendar.set(Calendar.MONTH, Integer.parseInt(dateParts[1]) - 1);
        calendar.set(Calendar.DAY_OF_MONTH, Integer.parseInt(dateParts[2]));

            // Hash the user ID for security
            String hashedUserId = PasswordHasher.hashUserId(userId);

        // Schedule for each day until end date
        Calendar trustedNow = Calendar.getInstance();
        trustedNow.setTimeInMillis(TimeUtils.getCorrectedTimeMillis());
        while (!calendar.getTime().after(trustedNow.getTime())) {
            calendar.add(Calendar.DAY_OF_MONTH, 1);
        }

        while (calendar.getTime().before(trustedNow.getTime())) {
            String dateKey = String.format("%d-%02d-%02d",
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH) + 1,
                    calendar.get(Calendar.DAY_OF_MONTH));

            Medication dailyMedication = new Medication(
                    medication.getId() + "_" + dateKey,
                    medication.getName(),
                    medication.getIntakeSchedule(),
                    medication.getTime(),
                    medication.getDurationInDays()
            );
                dailyMedication.setDate(dateKey);
                dailyMedication.setUserId(hashedUserId);

            // Save to local database
            database.medicationDao().insertMedication(dailyMedication);

            // If online, save to Firebase
                if (isNetworkAvailable() && remoteDb != null) {
                    MedicineSchedule schedule = new MedicineSchedule(
                        dailyMedication.getId(),
                        dailyMedication.getName(),
                        dailyMedication.getIntakeSchedule(),
                        dailyMedication.getTime(),
                        dailyMedication.getDurationInDays()
                    );
                    schedule.setDeleted(dailyMedication.isDeleted());
                    schedule.setCompleted(dailyMedication.isCompleted());
                    schedule.setCompletionDate(dailyMedication.getCompletionDate());
                    schedule.setUserId(hashedUserId);

                    remoteDb.child(dateKey).child(dailyMedication.getId()).setValue(schedule)
                            .addOnFailureListener(e -> {
                                Log.e(TAG, "Error saving future schedule to Firebase: " + e.getMessage());
                                dailyMedication.setSynced(false);
                                database.medicationDao().updateMedication(dailyMedication);
                            });
            }

            calendar.add(Calendar.DAY_OF_MONTH, 1);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error scheduling long-term prescription: " + e.getMessage());
        }
    }

    public void completeMedication(String medicationId, String dateKey, MedicationOperationCallback callback) {
        ensureUserAuthenticated();
        executor.execute(() -> {
            try {
                // Get the medication
                Medication medication = database.medicationDao().getMedicationById(medicationId);
                if (medication != null) {
                    // Mark as completed
                    medication.setCompleted(true);
                    medication.setCompletionDate(dateKey);

                    // Update local database
                    database.medicationDao().updateMedication(medication);

                    // If online, update Firebase
                    if (isNetworkAvailable()) {
                        MedicineSchedule schedule = new MedicineSchedule(
                            medication.getId(),
                            medication.getName(),
                            medication.getIntakeSchedule(),
                            medication.getTime(),
                            medication.getDurationInDays()
                        );
                        schedule.setDeleted(medication.isDeleted());
                        schedule.setCompleted(true);
                        schedule.setCompletionDate(dateKey);
                        schedule.setUserId(medication.getUserId());

                        if (remoteDb == null) {
                            Log.w(TAG, "Remote DB is null while attempting to complete medication: " + medicationId + "; updating locally only");
                            medication.setSynced(false);
                            database.medicationDao().updateMedication(medication);
                            mainHandler.post(callback::onSuccess);
                        } else {
                            remoteDb.child(dateKey)
                                .child(medicationId)
                                .setValue(schedule)
                                .addOnSuccessListener(aVoid -> {
                                    medication.setSynced(true);
                                    database.medicationDao().updateMedication(medication);
                                    mainHandler.post(callback::onSuccess);
                                })
                                .addOnFailureListener(e -> mainHandler.post(() -> callback.onError(e)));
                        }
                    } else {
                        mainHandler.post(callback::onSuccess);
                    }
                } else {
                    mainHandler.post(() -> callback.onError(new Exception("Medication not found")));
                }
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError(e));
            }
        });
    }

    public void getActivePrescriptions(MedicationScheduleCallback callback) {
        ensureUserAuthenticated();
        executor.execute(() -> {
            try {
                List<Medication> activePrescriptions = database.medicationDao().getActivePrescriptions();
                mainHandler.post(() -> callback.onScheduleLoaded(activePrescriptions));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError(e));
            }
        });
    }

    public void getPendingMedications(String date, MedicationScheduleCallback callback) {
        ensureUserAuthenticated();
        executor.execute(() -> {
            List<Medication> medications = database.medicationDao().getPendingMedicationsForDate(date);
            mainHandler.post(() -> callback.onScheduleLoaded(medications));
        });
    }

    public void isMedicationTaken(String medicationId, String date, MedicationTakenCallback callback) {
        ensureUserAuthenticated();
        executor.execute(() -> {
            Medication medication = database.medicationDao().getMedicationById(medicationId);
            mainHandler.post(() -> {
                if (medication != null) {
                    callback.onTaken(medication.isTaken());
                } else {
                    callback.onError(new Exception("Medication not found"));
                }
            });
        });
    }

    public DatabaseReference pushMedication() {
        ensureUserAuthenticated();
        if (remoteDb == null) {
            Log.w(TAG, "pushMedication called but remoteDb is null; returning null (local-only mode)");
            return null;
        }
        return remoteDb.push();
    }

    private boolean isNetworkAvailable() {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo activeNetworkInfo = cm.getActiveNetworkInfo();
        return activeNetworkInfo != null && activeNetworkInfo.isConnected();
    }

    // Callbacks
    public interface MedicationCallback {
        void onMedicationsLoaded(List<Medication> medications);
        void onError(Exception e);
    }

    public interface MedicationItemCallback {
        void onMedicationLoaded(Medication medication);
        void onMedicationNotFound();
        void onError(Exception e);
    }

    public interface MedicationOperationCallback {
        void onSuccess();
        void onError(Exception e);
    }

    // Add new callback interface for schedule operations
    public interface MedicationScheduleCallback {
        void onScheduleLoaded(List<Medication> medications);
        void onError(Exception e);
    }

    // Add new callback interface
    public interface MedicationTakenCallback {
        void onTaken(boolean isTaken);
        void onError(Exception e);
    }

    // Add new callback interface for history
    public interface MedicationHistoryCallback {
        void onHistoryLoaded(List<String> history);
        void onError(Exception e);
    }

    // Add method to get medication history
    public void getMedicationHistory(MedicationHistoryCallback callback) {
        ensureUserAuthenticated();
        executor.execute(() -> {
            try {
                // PRIORITIZE FIREBASE: Get history from Firebase when online
                if (isNetworkAvailable()) {
                    DatabaseReference historyRef = FirebaseDatabase.getInstance().getReference("users")
                            .child(userId)
                            .child("history");

                    Log.d(TAG, "Loading history from Firebase (online mode)");
                    historyRef.addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                            List<String> history = new ArrayList<>();
                            Log.d(TAG, "Firebase history snapshot - exists: " + snapshot.exists() + ", children: " + snapshot.getChildrenCount());

                            for (DataSnapshot dataSnapshot : snapshot.getChildren()) {
                                // Try different ways to get the text
                                String text = null;

                                // First try as HistoryItem object
                                MedicineSchedule.HistoryItem historyItem = dataSnapshot.getValue(MedicineSchedule.HistoryItem.class);
                                if (historyItem != null && historyItem.getText() != null) {
                                    text = historyItem.getText();
                                    Log.d(TAG, "Found history as HistoryItem: " + text);
                                } else {
                                    // Try as direct string value
                                    text = dataSnapshot.getValue(String.class);
                                    if (text != null) {
                                        Log.d(TAG, "Found history as String: " + text);
                                    }
                                }

                                if (text != null && !text.trim().isEmpty()) {
                                    history.add(text);
                                }
                            }

                            Log.d(TAG, "Firebase history loaded: " + history.size() + " items");
                            mainHandler.post(() -> callback.onHistoryLoaded(history));
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {
                            Log.e(TAG, "Firebase history load cancelled: " + error.getMessage());
                            // Fallback to local data
                            loadLocalHistoryAsFallback(callback);
                        }
                    });
                } else {
                    // FALLBACK: Use local data when offline
                    Log.d(TAG, "Loading history from local database (offline mode)");
                    loadLocalHistoryAsFallback(callback);
                }
            } catch (Exception e) {
                Log.e(TAG, "Error getting history: " + e.getMessage());
                mainHandler.post(() -> callback.onError(e));
            }
        });
    }

    // Helper method to load local history as fallback
    private void loadLocalHistoryAsFallback(MedicationHistoryCallback callback) {
        try {
            // Only get active (non-deleted) medications for history
            List<Medication> medications = database.medicationDao().getCompletedMedications();
            List<String> history = new ArrayList<>();

            for (Medication medication : medications) {
                if (medication.isCompleted() && medication.getCompletionDate() != null && !medication.isDeleted()) {
                    // Format the history item to match the old format
                    String historyItem = String.format("%s - %s - Completed on %s",
                            medication.getName(),
                            medication.getIntakeSchedule(),
                            medication.getCompletionDate());
                    history.add(historyItem);
                }
            }

            // Sort history by completion date (most recent first)
            Collections.sort(history, (a, b) -> {
                try {
                    String dateA = a.substring(a.lastIndexOf("on ") + 3);
                    String dateB = b.substring(b.lastIndexOf("on ") + 3);
                    return dateB.compareTo(dateA);
                } catch (Exception e) {
                    return 0; // If parsing fails, keep original order
                }
            });

            Log.d(TAG, "Local history loaded as fallback: " + history.size() + " items");
            mainHandler.post(() -> callback.onHistoryLoaded(history));
        } catch (Exception e) {
            Log.e(TAG, "Error loading local history: " + e.getMessage());
            mainHandler.post(() -> callback.onError(e));
        }
    }

    public static class MedicineSchedule {
        private String id;
        private String medicineName;
        private String intakeSchedule;
        private long time;
        private boolean isDeleted;
        private boolean isCompleted;
        private String completionDate;
        private String userId;
        private int durationInDays;

        // Default constructor required for Firebase
        public MedicineSchedule() {}

        public MedicineSchedule(String id, String medicineName, String intakeSchedule, long time) {
            this.id = id;
            this.medicineName = medicineName;
            this.intakeSchedule = intakeSchedule;
            this.time = time;
            this.isDeleted = false;
            this.isCompleted = false;
            this.durationInDays = 0;
        }

        public MedicineSchedule(String id, String medicineName, String intakeSchedule, long time, int durationInDays) {
            this.id = id;
            this.medicineName = medicineName;
            this.intakeSchedule = intakeSchedule;
            this.time = time;
            this.isDeleted = false;
            this.isCompleted = false;
            this.durationInDays = durationInDays;
        }

        // Getters and setters
        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getMedicineName() { return medicineName; }
        public void setMedicineName(String medicineName) { this.medicineName = medicineName; }
        public String getIntakeSchedule() { return intakeSchedule; }
        public void setIntakeSchedule(String intakeSchedule) { this.intakeSchedule = intakeSchedule; }
        public long getTime() { return time; }
        public void setTime(long time) { this.time = time; }
        public boolean isDeleted() { return isDeleted; }
        public void setDeleted(boolean deleted) { isDeleted = deleted; }
        public boolean isCompleted() { return isCompleted; }
        public void setCompleted(boolean completed) { isCompleted = completed; }
        public String getCompletionDate() { return completionDate; }
        public void setCompletionDate(String completionDate) { this.completionDate = completionDate; }
        public String getUserId() { return userId; }
        public void setUserId(String userId) { this.userId = userId; }
        public int getDurationInDays() { return durationInDays; }
        public void setDurationInDays(int durationInDays) { this.durationInDays = durationInDays; }

        public static class HistoryItem {
            private String id;
            private String text;
            private long timestamp;

            public HistoryItem() {}

            public HistoryItem(String id, String text, long timestamp) {
                this.id = id;
                this.text = text;
                this.timestamp = timestamp;
            }

            public String getId() { return id; }
            public void setId(String id) { this.id = id; }
            public String getText() { return text; }
            public void setText(String text) { this.text = text; }
            public long getTimestamp() { return timestamp; }
            public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
        }
    }

    // Add method to delete all medications for a specific user from local database
    public void deleteAllMedicationsForUser(String userId) {
        executor.execute(() -> {
            database.medicationDao().deleteMedicationsForUser(userId);
            Log.d(TAG, "Deleted all medications for user: " + userId);
        });
    }

    // NEW: Add method to delete medication from local database by name (for history cleanup)
    public void deleteMedicationByName(String medicationName, MedicationOperationCallback callback) {
        Log.d(TAG, "Attempting to delete medication by name: " + medicationName);
        executor.execute(() -> {
            try {
                // First get all active (non-deleted) medications with this name
                List<Medication> allMedications = database.medicationDao().getAllActiveMedications();
                int deletedCount = 0;

                for (Medication med : allMedications) {
                    if (med.getName() != null && med.getName().toLowerCase().contains(medicationName.toLowerCase().trim())) {
                        // Use soft delete instead of hard delete to prevent restoration during sync
                        med.setDeleted(true);
                        med.setLastUpdated(System.currentTimeMillis());
                        database.medicationDao().updateMedication(med);
                        deletedCount++;
                        Log.d(TAG, "Soft deleted medication from local DB: " + med.getId() + " (" + med.getName() + ")");
                    }
                }

                final int finalDeletedCount = deletedCount;
                mainHandler.post(() -> {
                    if (finalDeletedCount > 0) {
                        Log.d(TAG, "Successfully soft deleted " + finalDeletedCount + " medications named: " + medicationName);
                        callback.onSuccess();
                    } else {
                        Log.d(TAG, "No medications found with name: " + medicationName);
                        callback.onError(new Exception("No medications found with name: " + medicationName));
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error deleting medication by name: " + e.getMessage());
                mainHandler.post(() -> callback.onError(e));
            }
        });
    }

    // NEW: Add method to clear all local history data
    public void clearLocalHistoryData(MedicationOperationCallback callback) {
        Log.d(TAG, "Clearing all local history data");
        executor.execute(() -> {
            try {
                // Delete all completed medications from local database
                List<Medication> allMedications = database.medicationDao().getCompletedMedications();
                int deletedCount = 0;

                for (Medication med : allMedications) {
                    if (med.isCompleted()) {
                        med.setDeleted(true);
                        med.setLastUpdated(System.currentTimeMillis());
                        database.medicationDao().updateMedication(med);
                        deletedCount++;
                        Log.d(TAG, "Soft deleted completed medication: " + med.getId() + " (" + med.getName() + ")");
                    }
                }

                final int finalDeletedCount = deletedCount;
                mainHandler.post(() -> {
                    Log.d(TAG, "Soft deleted " + finalDeletedCount + " completed medications from local database");
                    callback.onSuccess();
                });
            } catch (Exception e) {
                Log.e(TAG, "Error clearing local history: " + e.getMessage());
                mainHandler.post(() -> callback.onError(e));
            }
        });
    }

    // NEW: Add method to permanently remove old soft-deleted medications
    public void cleanupOldDeletedMedications(int daysOld, MedicationOperationCallback callback) {
        Log.d(TAG, "Cleaning up soft-deleted medications older than " + daysOld + " days");
        executor.execute(() -> {
            try {
                long cutoffTime = System.currentTimeMillis() - (daysOld * 24 * 60 * 60 * 1000L);
                List<Medication> allMedications = database.medicationDao().getAllMedications();
                int cleanedCount = 0;

                for (Medication med : allMedications) {
                    if (med.isDeleted() && med.getLastUpdated() < cutoffTime) {
                        database.medicationDao().deleteMedication(med.getId());
                        cleanedCount++;
                        Log.d(TAG, "Permanently deleted old soft-deleted medication: " + med.getId() + " (" + med.getName() + ")");
                    }
                }

                final int finalCleanedCount = cleanedCount;
                mainHandler.post(() -> {
                    Log.d(TAG, "Permanently removed " + finalCleanedCount + " old soft-deleted medications");
                    callback.onSuccess();
                });
            } catch (Exception e) {
                Log.e(TAG, "Error cleaning up old deleted medications: " + e.getMessage());
                mainHandler.post(() -> callback.onError(e));
            }
        });
    }

    /**
     * 🤖 Automatic Learning: Learns medication names to improve OCR accuracy
     * This method runs silently in the background without user interaction
     */
    private void learnFromMedicationName(String medicationName) {
        if (vocabularyManager == null || medicationName == null || medicationName.trim().isEmpty()) {
            return;
        }

        try {
            // Clean and validate medication name
            String cleanName = medicationName.trim().toLowerCase();

            // Only learn from valid medication names (not just numbers or single letters)
            if (cleanName.length() < 2 || cleanName.matches("^\\d+$")) {
                return;
            }

            // Learn medication name silently in background
            new Thread(() -> {
                try {
                    Log.d(TAG, "Auto-learning medication name: " + cleanName);

                    // TODO: Add medication name to vocabulary for future OCR improvement
                    // vocabularyManager.addMedicalTerm(cleanName);

                    // Also learn any dosage patterns if present
                    if (medicationName.matches(".*\\d+\\s*(mg|ml|tablet|capsule).*")) {
                        String[] parts = medicationName.toLowerCase().split("\\s+");
                        for (String part : parts) {
                            if (part.matches("\\d+(mg|ml|tablet|capsule)")) {
                                Log.d(TAG, "Detected dosage pattern: " + part);
                                // TODO: vocabularyManager.addMedicalTerm(part);
                            }
                        }
                    }

                } catch (Exception e) {
                    Log.w(TAG, "Error in automatic medication learning", e);
                }
            }).start();

        } catch (Exception e) {
            Log.w(TAG, "Error processing medication name for learning", e);
        }
    }
}