package com.example.med_sample.services;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.example.med_sample.MedicinescheduleActivity;
import com.example.med_sample.R;
import com.example.med_sample.data.repository.MedicationRepository;
import com.example.med_sample.data.model.Medication;
import com.google.firebase.auth.FirebaseAuth;
import com.example.med_sample.utils.TimeUtils;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MedicationReminderService extends Service {
    private static final String CHANNEL_ID = "medication_reminder_channel";
    private static final int NOTIFICATION_ID = 1;
    private static final int FOREGROUND_NOTIFICATION_ID = 2;
    private MedicationRepository repository;
    private boolean isRunning = false;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        repository = MedicationRepository.getInstance(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!isRunning) {
            isRunning = true;
            startForeground();
            startCheckingMedications();
        }
        return START_STICKY;
    }

    private void startForeground() {
        Intent notificationIntent = new Intent(this, MedicinescheduleActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent,
                PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Medication Reminder Service")
                .setContentText("Monitoring your medication schedule")
                .setSmallIcon(R.drawable.ic_medication_reminder)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_LOW);

        startForeground(FOREGROUND_NOTIFICATION_ID, builder.build());
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Medication Reminders",
                NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Notifications for medication reminders");
            channel.enableVibration(true);
            channel.setVibrationPattern(new long[]{0, 500, 200, 500});
            NotificationManager notificationManager = getSystemService(NotificationManager.class);
            notificationManager.createNotificationChannel(channel);
        }
    }

    private void startCheckingMedications() {
        new Thread(() -> {
            while (isRunning) {
                checkPendingMedications();
                try {
                    Thread.sleep(60000); // Check every minute
                } catch (InterruptedException e) {
                    Log.e("MedicationService", "Thread interrupted: " + e.getMessage());
                }
            }
        }).start();
    }

    private void checkPendingMedications() {
        Calendar trustedCal = Calendar.getInstance();
        trustedCal.setTimeInMillis(TimeUtils.getCorrectedTimeMillis());
        String currentDate = trustedCal.get(Calendar.YEAR) + "-" +
                           String.format("%02d", (trustedCal.get(Calendar.MONTH) + 1)) + "-" +
                           String.format("%02d", trustedCal.get(Calendar.DAY_OF_MONTH));

        repository.getPendingMedications(currentDate, new MedicationRepository.MedicationScheduleCallback() {
            @Override
            public void onScheduleLoaded(List<Medication> medications) {
                for (Medication medication : medications) {
                    if (!medication.isDeleted() && !medication.isTaken()) {
                        Calendar medicationTime = Calendar.getInstance();
                        medicationTime.setTimeInMillis(medication.getScheduledTime());

                        if (isTimeToTakeMedicine(medicationTime)) {
                            showMedicationNotification(medication.getName(),
                                formatTimeFromTimestamp(medication.getScheduledTime()),
                                medication.getId());
                        }
                    }
                }
            }

            @Override
            public void onError(Exception e) {
                Log.e("Database", "Error checking pending medications: " + e.getMessage());
            }
        });
    }

    private boolean isTimeToTakeMedicine(Calendar medicationTime) {
        long trustedNow = TimeUtils.getCorrectedTimeMillis();
        long timeDifference = medicationTime.getTimeInMillis() - trustedNow;

        // Show notification if:
        // - Within 15 minutes before scheduled time (early reminder)
        // - At exact time (±2 minutes for precision)
        // - Up to 30 minutes after scheduled time (late reminder)
        return (timeDifference >= -30 * 60 * 1000) && (timeDifference <= 15 * 60 * 1000);
    }

    private void showMedicationNotification(String medicineName, String time, String scheduleId) {
        Intent intent = new Intent(this, MedicinescheduleActivity.class);
        intent.putExtra("show_modal_for_medication", scheduleId);
        intent.putExtra("medication_name", medicineName);
        intent.putExtra("medication_time", time);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, scheduleId.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        // Create "Mark as Taken" action
        Intent takenIntent = new Intent(this, MedicinescheduleActivity.class);
        takenIntent.putExtra("mark_as_taken", scheduleId);
        takenIntent.putExtra("medication_name", medicineName);
        PendingIntent takenPendingIntent = PendingIntent.getActivity(this,
            (scheduleId + "_taken").hashCode(), takenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_medication_reminder)
            .setContentTitle("Medication Reminder")
            .setContentText("Time to take " + medicineName + " at " + time)
            .setStyle(new NotificationCompat.BigTextStyle()
                .bigText("Time to take " + medicineName + " at " + time +
                        "\n\nTap to open medication schedule and see details."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setVibrate(new long[]{0, 500, 200, 500})
            .setContentIntent(pendingIntent)
            .addAction(R.drawable.ic_medication_reminder, "Mark as Taken", takenPendingIntent)
            .addAction(R.drawable.ic_notification, "View Schedule", pendingIntent);

        NotificationManager notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (notificationManager != null) {
            notificationManager.notify(scheduleId.hashCode(), builder.build());
        }

        // Log the notification
        com.example.med_sample.utils.NotificationLog.logNotification(
            this,
            "Medication Reminder",
            "Time to take " + medicineName + " at " + time,
            System.currentTimeMillis()
        );
    }

    private String formatTimeFromTimestamp(long timestamp) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(timestamp);
        return String.format(Locale.US, "%02d:%02d",
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE));
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
    }
}