package com.example.med_sample.data.database;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.med_sample.data.model.Medication;

@Database(entities = {Medication.class}, version = 3, exportSchema = false)
public abstract class MedicationDatabase extends RoomDatabase {
    private static final String DATABASE_NAME = "medication_db";
    private static MedicationDatabase instance;

    public abstract MedicationDao medicationDao();

    public static synchronized MedicationDatabase getDatabase(Context context) {
        if (instance == null) {
            instance = Room.databaseBuilder(
                context.getApplicationContext(),
                MedicationDatabase.class,
                DATABASE_NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                            .build();
                }
        return instance;
    }

    private static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            // Add new columns
            database.execSQL("ALTER TABLE medications ADD COLUMN intakeSchedule TEXT");
            database.execSQL("ALTER TABLE medications ADD COLUMN time INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE medications ADD COLUMN scheduledTime INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE medications ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0");
        }
    };

    private static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            // Create a temporary table with the new schema
            database.execSQL("CREATE TABLE IF NOT EXISTS medications_temp (" +
                "id TEXT NOT NULL PRIMARY KEY, " +
                "name TEXT, " +
                "dosage TEXT, " +
                "frequency TEXT, " +
                "startDate TEXT, " +
                "endDate TEXT, " +
                "instructions TEXT, " +
                "taken INTEGER NOT NULL DEFAULT 0, " +
                "userId TEXT, " +
                "timestamp INTEGER NOT NULL DEFAULT 0, " +
                "isSynced INTEGER NOT NULL DEFAULT 0, " +
                "genericName TEXT, " +
                "standardDosage TEXT, " +
                "date TEXT, " +
                "scheduledTime INTEGER NOT NULL DEFAULT 0, " +
                "isDeleted INTEGER NOT NULL DEFAULT 0, " +
                "intakeSchedule TEXT, " +
                "time INTEGER NOT NULL DEFAULT 0, " +
                "durationInDays INTEGER NOT NULL DEFAULT 15, " +
                "isCompleted INTEGER NOT NULL DEFAULT 0, " +
                "completionDate TEXT" +
                ")");

            // Copy only the essential columns that we know exist
            database.execSQL("INSERT INTO medications_temp (" +
                "id, name, dosage, frequency, startDate, endDate, instructions, " +
                "taken, userId, timestamp, isSynced, genericName, standardDosage, " +
                "date, scheduledTime, isDeleted, intakeSchedule, time" +
                ") SELECT " +
                "id, name, dosage, frequency, startDate, endDate, instructions, " +
                "taken, userId, timestamp, isSynced, genericName, standardDosage, " +
                "date, scheduledTime, isDeleted, intakeSchedule, time " +
                "FROM medications");

            // Drop the old table
            database.execSQL("DROP TABLE medications");

            // Rename the new table to the original name
            database.execSQL("ALTER TABLE medications_temp RENAME TO medications");
    }
    };
}