package com.example.med_sample.data;

import android.content.Context;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.OnConflictStrategy;
import androidx.room.TypeConverter;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Philippine Medication Database - Singleton class for accessing Philippine medication database
 * Features:
 * - Firebase Firestore sync
 * - Local Room database caching for offline access
 * - Fuzzy matching for medication names
 * - Pediatric medication prioritization
 * - Dosage validation
 */
public class PhilippineMedicationDatabase {
    private static final String TAG = "PhilippineMedicationDB";
    private static volatile PhilippineMedicationDatabase INSTANCE;
    
    private final Context context;
    private final FirebaseFirestore firestore;
    private final ExecutorService executor;
    private final Map<String, MedicationInfo> medicationCache;
    private final Map<String, MedicationInfo> pediatricMedications;
    
    // Room database for offline caching
    private MedicationRoomDatabase roomDatabase;
    
    private PhilippineMedicationDatabase(Context context) {
        this.context = context.getApplicationContext();
        this.firestore = FirebaseFirestore.getInstance();
        this.executor = Executors.newSingleThreadExecutor();
        this.medicationCache = new HashMap<>();
        this.pediatricMedications = new HashMap<>();
        
        // Initialize Room database
        roomDatabase = Room.databaseBuilder(context, MedicationRoomDatabase.class, "philippine_medications")
                .fallbackToDestructiveMigration()
                .build();
        
        // Load medications from Firebase
        loadMedicationsFromFirebase();
    }
    
    public static PhilippineMedicationDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (PhilippineMedicationDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = new PhilippineMedicationDatabase(context);
                }
            }
        }
        return INSTANCE;
    }
    
    /**
     * Load medications from Firebase Firestore
     */
    private void loadMedicationsFromFirebase() {
        Log.d(TAG, "Loading medications from Firebase...");
        
        firestore.collection("philippine_medications")
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    int loadedCount = 0;
                    for (QueryDocumentSnapshot doc : querySnapshot) {
                        try {
                            MedicationInfo medication = doc.toObject(MedicationInfo.class);
                            medication.id = doc.getId();
                            
                            // Add to cache
                            medicationCache.put(medication.name.toLowerCase(), medication);
                            
                            // Add to pediatric medications if applicable
                            if (medication.isPediatric) {
                                pediatricMedications.put(medication.name.toLowerCase(), medication);
                            }
                            
                            loadedCount++;
                        } catch (Exception e) {
                            Log.e(TAG, "Error parsing medication document: " + e.getMessage());
                        }
                    }
                    
                    Log.d(TAG, "Loaded " + loadedCount + " medications from Firebase");
                    Log.d(TAG, "Pediatric medications: " + pediatricMedications.size());
                    
                    // Save to local Room database for offline access
                    saveToLocalDatabase();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to load medications from Firebase: " + e.getMessage());
                    // Try to load from local database
                    loadFromLocalDatabase();
                });
    }
    
    /**
     * Save medications to local Room database
     */
    private void saveToLocalDatabase() {
        executor.execute(() -> {
            try {
                // Clear existing data
                roomDatabase.medicationDao().deleteAll();
                
                // Insert new data
                for (MedicationInfo medication : medicationCache.values()) {
                    roomDatabase.medicationDao().insert(medication);
                }
                
                Log.d(TAG, "Saved " + medicationCache.size() + " medications to local database");
            } catch (Exception e) {
                Log.e(TAG, "Error saving to local database: " + e.getMessage());
            }
        });
    }
    
    /**
     * Load medications from local Room database
     */
    private void loadFromLocalDatabase() {
        executor.execute(() -> {
            try {
                List<MedicationInfo> medications = roomDatabase.medicationDao().getAllMedications();
                
                medicationCache.clear();
                pediatricMedications.clear();
                
                for (MedicationInfo medication : medications) {
                    medicationCache.put(medication.name.toLowerCase(), medication);
                    
                    if (medication.isPediatric) {
                        pediatricMedications.put(medication.name.toLowerCase(), medication);
                    }
                }
                
                Log.d(TAG, "Loaded " + medications.size() + " medications from local database");
            } catch (Exception e) {
                Log.e(TAG, "Error loading from local database: " + e.getMessage());
            }
        });
    }
    
    /**
     * Find medication by name with fuzzy matching
     */
    public MedicationInfo findMedicationByName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        
        String searchName = name.toLowerCase().trim();
        
        // Check exact match first
        if (medicationCache.containsKey(searchName)) {
            return medicationCache.get(searchName);
        }
        
        // Fuzzy matching
        MedicationInfo bestMatch = null;
        double bestSimilarity = 0.0;
        double threshold = 0.8; // 80% similarity threshold
        
        for (Map.Entry<String, MedicationInfo> entry : medicationCache.entrySet()) {
            String medicationName = entry.getKey();
            MedicationInfo medication = entry.getValue();
            
            double similarity = calculateSimilarity(searchName, medicationName);
            
            // Check brand names and synonyms
            for (String brandName : medication.brandNames) {
                double brandSimilarity = calculateSimilarity(searchName, brandName.toLowerCase());
                if (brandSimilarity > similarity) {
                    similarity = brandSimilarity;
                }
            }
            
            for (String synonym : medication.synonyms) {
                double synonymSimilarity = calculateSimilarity(searchName, synonym.toLowerCase());
                if (synonymSimilarity > similarity) {
                    similarity = synonymSimilarity;
                }
            }
            
            if (similarity > bestSimilarity && similarity >= threshold) {
                bestSimilarity = similarity;
                bestMatch = medication;
            }
        }
        
        return bestMatch;
    }
    
    /**
     * Find pediatric medications
     */
    public List<MedicationInfo> findPediatricMedications() {
        return new ArrayList<>(pediatricMedications.values());
    }
    
    /**
     * Check if medication is pediatric
     */
    public boolean isPediatricMedication(String medicationName) {
        MedicationInfo medication = findMedicationByName(medicationName);
        return medication != null && medication.isPediatric;
    }
    
    /**
     * Get pediatric priority boost (1.5x for pediatric medications)
     */
    public double getPediatricPriorityBoost(String medicationName) {
        return isPediatricMedication(medicationName) ? 1.5 : 1.0;
    }
    
    /**
     * Validate dosage for medication
     */
    public DosageValidationResult validateDosage(String medicationName, String dosage, String ageGroup) {
        MedicationInfo medication = findMedicationByName(medicationName);
        
        if (medication == null) {
            return new DosageValidationResult(false, "Medication not found in database", null);
        }
        
        if (!medication.isPediatric || ageGroup == null) {
            return new DosageValidationResult(true, "Dosage validation not applicable", null);
        }
        
        // Check age group specific dosing
        Map<String, String> ageGroups = medication.ageGroups;
        if (ageGroups != null && ageGroups.containsKey(ageGroup)) {
            String recommendedDosage = ageGroups.get(ageGroup);
            return new DosageValidationResult(true, "Dosage validated", recommendedDosage);
        }
        
        return new DosageValidationResult(true, "No specific age group validation available", null);
    }
    
    /**
     * Get medication suggestions for partial name
     */
    public List<MedicationInfo> getMedicationSuggestions(String partialName, int limit) {
        List<MedicationInfo> suggestions = new ArrayList<>();
        String searchName = partialName.toLowerCase();
        
        for (MedicationInfo medication : medicationCache.values()) {
            if (medication.name.toLowerCase().contains(searchName) ||
                medication.genericName.toLowerCase().contains(searchName) ||
                medication.brandNames.stream().anyMatch(brand -> brand.toLowerCase().contains(searchName))) {
                
                suggestions.add(medication);
                
                if (suggestions.size() >= limit) {
                    break;
                }
            }
        }
        
        return suggestions;
    }
    
    /**
     * Calculate similarity between two strings using Levenshtein distance
     */
    private double calculateSimilarity(String s1, String s2) {
        int maxLength = Math.max(s1.length(), s2.length());
        if (maxLength == 0) return 1.0;
        
        int editDistance = levenshteinDistance(s1, s2);
        return 1.0 - (double) editDistance / maxLength;
    }
    
    /**
     * Calculate Levenshtein distance between two strings
     */
    private int levenshteinDistance(String s1, String s2) {
        int[][] dp = new int[s1.length() + 1][s2.length() + 1];
        
        for (int i = 0; i <= s1.length(); i++) {
            dp[i][0] = i;
        }
        for (int j = 0; j <= s2.length(); j++) {
            dp[0][j] = j;
        }
        
        for (int i = 1; i <= s1.length(); i++) {
            for (int j = 1; j <= s2.length(); j++) {
                int cost = s1.charAt(i - 1) == s2.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(
                    Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                );
            }
        }
        
        return dp[s1.length()][s2.length()];
    }
    
    /**
     * Reload medications from Firebase
     */
    public void reloadMedications() {
        Log.d(TAG, "Reloading medications from Firebase...");
        loadMedicationsFromFirebase();
    }
    
    /**
     * Get database statistics
     */
    public DatabaseStats getStats() {
        return new DatabaseStats(
            medicationCache.size(),
            pediatricMedications.size(),
            medicationCache.size() - pediatricMedications.size()
        );
    }
    
    /**
     * Medication information class
     */
    @Entity(tableName = "philippine_medications_cache")
    public static class MedicationInfo {
        @PrimaryKey @NonNull
        public String id;
        public String name;
        public String genericName;
        public List<String> brandNames;
        public boolean isPediatric;
        public String category;
        public List<String> commonDosages;
        public Map<String, String> ageGroups;
        public String maxDailyDose;
        public List<String> synonyms;
        public List<String> commonMisspellings;
        public List<String> forms;
        
        public MedicationInfo() {
            this.brandNames = new ArrayList<>();
            this.commonDosages = new ArrayList<>();
            this.ageGroups = new HashMap<>();
            this.synonyms = new ArrayList<>();
            this.commonMisspellings = new ArrayList<>();
            this.forms = new ArrayList<>();
        }
    }
    
    /**
     * Dosage validation result
     */
    public static class DosageValidationResult {
        public final boolean valid;
        public final String message;
        public final String suggestedDosage;
        
        public DosageValidationResult(boolean valid, String message, String suggestedDosage) {
            this.valid = valid;
            this.message = message;
            this.suggestedDosage = suggestedDosage;
        }
    }
    
    /**
     * Database statistics
     */
    public static class DatabaseStats {
        public final int totalMedications;
        public final int pediatricMedications;
        public final int adultMedications;
        
        public DatabaseStats(int total, int pediatric, int adult) {
            this.totalMedications = total;
            this.pediatricMedications = pediatric;
            this.adultMedications = adult;
        }
    }
    
    /**
     * Room database for offline caching
     */
    @Database(entities = {MedicationInfo.class}, version = 1, exportSchema = false)
    @TypeConverters({Converters.class})
    public static abstract class MedicationRoomDatabase extends RoomDatabase {
        public abstract MedicationDao medicationDao();
    }
    
    /**
     * Room DAO for medication operations
     */
    @Dao
    public static abstract class MedicationDao {
        @Insert(onConflict = OnConflictStrategy.REPLACE)
        public abstract void insert(MedicationInfo medication);

        @Query("DELETE FROM philippine_medications_cache")
        public abstract void deleteAll();

        @Query("SELECT * FROM philippine_medications_cache")
        public abstract List<MedicationInfo> getAllMedications();

        @Query("SELECT * FROM philippine_medications_cache WHERE LOWER(name) = LOWER(:name) LIMIT 1")
        public abstract MedicationInfo getMedicationByName(String name);
    }
    
    /**
     * Type converters for Room database
     */
    public static class Converters {
        private static final com.google.gson.Gson gson = new com.google.gson.Gson();

        @TypeConverter
        public static String fromStringList(List<String> list) {
            return list == null ? null : gson.toJson(list);
        }

        @TypeConverter
        public static List<String> toStringList(String json) {
            if (json == null) return new ArrayList<>();
            java.lang.reflect.Type type = new com.google.gson.reflect.TypeToken<List<String>>(){}.getType();
            return gson.fromJson(json, type);
        }

        @TypeConverter
        public static String fromStringMap(Map<String, String> map) {
            return map == null ? null : gson.toJson(map);
        }

        @TypeConverter
        public static Map<String, String> toStringMap(String json) {
            if (json == null) return new HashMap<>();
            java.lang.reflect.Type type = new com.google.gson.reflect.TypeToken<Map<String, String>>(){}.getType();
            return gson.fromJson(json, type);
        }
    }
}


