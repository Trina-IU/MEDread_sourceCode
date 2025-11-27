package com.example.med_sample.utils;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import android.util.Log;
import androidx.core.app.NotificationCompat;
import com.example.med_sample.R;
import com.example.med_sample.NotificationActivity;
import java.util.Calendar;
import com.example.med_sample.utils.TimeUtils;

public class NotificationScheduler {
    private static final String TAG = "NotificationScheduler";
    private static final String CHANNEL_ID = "medication_reminder_channel";
    private static final int NOTIFICATION_ID = 1;

    public static void scheduleNotification(Context context, String medicineName, String schedule, long timeInMillis) {
        createNotificationChannel(context);

        // Use trusted time for now
        long trustedNow = TimeUtils.getCorrectedTimeMillis();

        // Schedule notifications at 1 hour before, 30 minutes before, and at the exact time
        long[] offsets = {60 * 60 * 1000, 30 * 60 * 1000, 0}; // 1 hour, 30 min, 0 min
        String[] suffixes = {"_1h", "_30m", "_0m"};
        String[] messages = {
            "You need to take " + medicineName + " in 1 hour.",
            "You need to take " + medicineName + " in 30 minutes.",
            "Time to take " + medicineName + "."
        };

        for (int i = 0; i < offsets.length; i++) {
            long notifyTime = timeInMillis - offsets[i];
            if (notifyTime < trustedNow) continue; // Don't schedule in the past

            Intent intent = new Intent(context, NotificationActivity.class);
            intent.putExtra("medicine_name", medicineName);
            intent.putExtra("schedule", schedule);
            intent.putExtra("notification_message", messages[i]);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);

            int requestCode = (medicineName + schedule + timeInMillis + suffixes[i]).hashCode();
            PendingIntent pendingIntent = PendingIntent.getActivity(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("Medication Reminder")
                    .setContentText(messages[i])
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent);

            NotificationManager notificationManager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (notificationManager != null) {
                notificationManager.notify(requestCode, builder.build());
                // Log the notification
                com.example.med_sample.utils.NotificationLog.logNotification(
                    context,
                    "Medication Reminder",
                    messages[i],
                    System.currentTimeMillis()
                );
            }

            // Schedule the alarm
            AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (alarmManager != null) {
                alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        notifyTime,
                        pendingIntent
                );
            }
        }
    }

    private static boolean hasExactAlarmPermission(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            return alarmManager.canScheduleExactAlarms();
        }
        return true;
    }

    private static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Medication Reminders",
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Notifications for medication reminders");

            NotificationManager notificationManager = context.getSystemService(NotificationManager.class);
            if (notificationManager != null) {
                notificationManager.createNotificationChannel(channel);
            }
        }
    }

    private static void scheduleDailyNotification(Context context, String medicineName, Calendar calendar, int timesPerDay) {
        try {
            AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (alarmManager == null) {
                Log.e(TAG, "AlarmManager is null");
                return;
            }

            // Set initial notification time to 8 AM
            calendar.set(Calendar.HOUR_OF_DAY, 8);
            calendar.set(Calendar.MINUTE, 0);
            calendar.set(Calendar.SECOND, 0);

            // Schedule notifications based on times per day
            for (int i = 0; i < timesPerDay; i++) {
                Intent intent = new Intent(context, NotificationActivity.class);
                intent.putExtra("medicineName", medicineName);
                intent.putExtra("notificationId", NOTIFICATION_ID + i);

                PendingIntent pendingIntent = PendingIntent.getActivity(
                        context,
                        NOTIFICATION_ID + i,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );

                // Calculate time for this notification
                long notificationTime = calendar.getTimeInMillis();
                if (i > 0) {
                    // Space out notifications throughout the day
                    notificationTime += (i * (24 / timesPerDay) * 60 * 60 * 1000);
                }

                // Schedule the notification
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            notificationTime,
                            pendingIntent
                    );
                } else {
                    alarmManager.setExact(
                            AlarmManager.RTC_WAKEUP,
                            notificationTime,
                            pendingIntent
                    );
                }

                // Set up daily repeat
                alarmManager.setRepeating(
                        AlarmManager.RTC_WAKEUP,
                        notificationTime,
                        AlarmManager.INTERVAL_DAY,
                        pendingIntent
                );
            }
        } catch (SecurityException e) {
            Log.e(TAG, "Security exception while scheduling notification", e);
        } catch (Exception e) {
            Log.e(TAG, "Error scheduling notification", e);
        }
    }

    private static void scheduleHourlyNotification(Context context, String medicineName, Calendar calendar, int hours) {
        try {
            AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (alarmManager == null) {
                Log.e(TAG, "AlarmManager is null");
                return;
            }

            Intent intent = new Intent(context, NotificationActivity.class);
            intent.putExtra("medicineName", medicineName);
            intent.putExtra("notificationId", NOTIFICATION_ID);

            PendingIntent pendingIntent = PendingIntent.getActivity(
                    context,
                    NOTIFICATION_ID,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            // Schedule the notification
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        calendar.getTimeInMillis(),
                        pendingIntent
                );
            } else {
                alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        calendar.getTimeInMillis(),
                        pendingIntent
                );
            }

            // Set up hourly repeat
            alarmManager.setRepeating(
                    AlarmManager.RTC_WAKEUP,
                    calendar.getTimeInMillis(),
                    hours * 60 * 60 * 1000L,
                    pendingIntent
            );
        } catch (SecurityException e) {
            Log.e(TAG, "Security exception while scheduling notification", e);
        } catch (Exception e) {
            Log.e(TAG, "Error scheduling notification", e);
        }
    }

    public static void showNotification(Context context, String medicineName) {
        NotificationManager notificationManager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (notificationManager == null) return;

        Intent intent = new Intent(context, NotificationActivity.class);
        intent.putExtra("medicineName", medicineName);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);

        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Medication Reminder")
                .setContentText("Time to take " + medicineName)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);

        notificationManager.notify(NOTIFICATION_ID, builder.build());
        // Log the notification
        com.example.med_sample.utils.NotificationLog.logNotification(
            context,
            "Medication Reminder",
            "Time to take " + medicineName,
            System.currentTimeMillis()
        );
    }
}