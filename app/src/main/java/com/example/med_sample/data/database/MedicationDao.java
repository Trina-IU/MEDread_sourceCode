package com.example.med_sample.data.database;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.example.med_sample.data.model.Medication;

import java.util.List;

@Dao
public interface MedicationDao {
    @Query("SELECT * FROM medications")
    List<Medication> getAllMedications();

    @Query("SELECT * FROM medications WHERE name LIKE :query OR genericName LIKE :query")
    List<Medication> searchMedications(String query);

    @Query("SELECT * FROM medications WHERE date = :date AND isDeleted = 0 ORDER BY time ASC")
    List<Medication> getMedicationsForDate(String date);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertMedications(List<Medication> medications);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertMedication(Medication medication);

    @Update
    void updateMedication(Medication medication);

    @Query("SELECT * FROM medications WHERE isSynced = 0")
    List<Medication> getUnsyncedMedications();

    @Query("UPDATE medications SET isSynced = 1 WHERE id = :id")
    void markAsSynced(String id);

    @Query("UPDATE medications SET taken = 1 WHERE id = :id")
    void markMedicationAsTaken(String id);

    @Query("SELECT COUNT(*) FROM medications")
    int getCount();

    @Query("SELECT * FROM medications WHERE id = :id")
    Medication getMedicationById(String id);

    @Query("DELETE FROM medications WHERE id = :id")
    void deleteMedication(String id);

    @Query("SELECT * FROM medications WHERE isCompleted = 0 AND isDeleted = 0 AND durationInDays > 0")
    List<Medication> getActivePrescriptions();

    @Query("SELECT * FROM medications WHERE date = :date AND isDeleted = 0 AND isCompleted = 0")
    List<Medication> getPendingMedicationsForDate(String date);

    @Query("UPDATE medications SET isCompleted = 1, completionDate = :completionDate WHERE id = :id")
    void markMedicationAsCompleted(String id, String completionDate);

    @Query("UPDATE medications SET isCompleted = 1, completionDate = :completionDate WHERE id LIKE :baseId || '%'")
    void markAllRelatedMedicationsAsCompleted(String baseId, String completionDate);

    @Query("DELETE FROM medications WHERE userId = :userId")
    void deleteMedicationsForUser(String userId);

    @Query("SELECT * FROM medications WHERE isDeleted = 0")
    List<Medication> getAllActiveMedications();

    @Query("SELECT * FROM medications WHERE (name LIKE :query OR genericName LIKE :query) AND isDeleted = 0")
    List<Medication> searchActiveMedications(String query);

    @Query("SELECT * FROM medications WHERE isCompleted = 1 AND isDeleted = 0")
    List<Medication> getCompletedMedications();
}