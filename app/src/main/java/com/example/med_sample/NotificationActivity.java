package com.example.med_sample;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.example.med_sample.utils.NotificationLog;
import com.example.med_sample.utils.NotificationScheduler;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

public class NotificationActivity extends AppCompatActivity {
    private static final int LATER_DELAY_MINUTES = 30;
    private static final int PERMISSION_REQUEST_CODE = 123;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notification);

        // Setup back button
        findViewById(R.id.back_button).setOnClickListener(v -> {
            finish(); // Close the activity and go back
        });

        // Make the activity appear as a dialog
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        );

        // Show all notifications posted by this app in a background thread
        LinearLayout notificationList = findViewById(R.id.notificationListContainer);
        notificationList.removeAllViews();

        new Thread(() -> {
            List<NotificationLog.NotificationEntry> notifications = NotificationLog.getNotifications(this);
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");

            runOnUiThread(() -> {
                if (notifications.isEmpty()) {
                    // Show "no notifications found" message when list is empty
                    TextView noNotificationsMessage = new TextView(this);
                    noNotificationsMessage.setText("No notifications found.\n\nNotifications will appear here when:\n• Medication reminders are triggered\n• You receive scheduled medication alerts\n• The app sends any other notifications");
                    noNotificationsMessage.setTextSize(getResources().getDimensionPixelSize(R.dimen.body_text_size) / getResources().getDisplayMetrics().scaledDensity);
                    int padding = getResources().getDimensionPixelSize(R.dimen.medium_spacing);
                    noNotificationsMessage.setPadding(padding, padding * 2, padding, padding * 2);
                    noNotificationsMessage.setTextColor(getResources().getColor(R.color.text_secondary));
                    noNotificationsMessage.setGravity(Gravity.CENTER);
                    notificationList.addView(noNotificationsMessage);
                } else {
                    // Show existing notifications
                    for (int i = notifications.size() - 1; i >= 0; i--) {
                        NotificationLog.NotificationEntry entry = notifications.get(i);

                        // Create a card-like view for each notification
                        androidx.cardview.widget.CardView cardView = new androidx.cardview.widget.CardView(this);
                        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        );
                        int margin = getResources().getDimensionPixelSize(R.dimen.notification_margin);
                        cardParams.setMargins(0, 0, 0, margin);
                        cardView.setLayoutParams(cardParams);
                        cardView.setCardElevation(getResources().getDimensionPixelSize(R.dimen.card_elevation));
                        cardView.setRadius(getResources().getDimensionPixelSize(R.dimen.card_corner_radius));
                        // Set card background to text_primary color
                        cardView.setCardBackgroundColor(getResources().getColor(R.color.text_primary));

                        TextView tv = new TextView(this);
                        String formattedTime = "Sent: " + sdf.format(new java.util.Date(entry.timestamp));
                        tv.setText(entry.title + "\n" + entry.text + "\n" + formattedTime);
                        tv.setTextSize(getResources().getDimensionPixelSize(R.dimen.body_text_size) / getResources().getDisplayMetrics().scaledDensity);
                        int cardPadding = getResources().getDimensionPixelSize(R.dimen.medium_spacing);
                        tv.setPadding(cardPadding, cardPadding, cardPadding, cardPadding);
                        // Set text color to white for better contrast
                        tv.setTextColor(getResources().getColor(R.color.white));

                        cardView.addView(tv);
                        notificationList.addView(cardView);
                    }
                }
            });
        }).start();

        // Add test notification button functionality
        Button testNotificationButton = findViewById(R.id.testNotificationButton);
        testNotificationButton.setOnClickListener(v -> {
            // Send a test notification using NotificationScheduler
            com.example.med_sample.utils.NotificationScheduler.showNotification(
                this, "Test Medication (Aspirin)"
            );
            Toast.makeText(this, "Test notification sent!", Toast.LENGTH_SHORT).show();

            // Refresh the notification list after a short delay
            new android.os.Handler().postDelayed(() -> {
                recreate(); // Restart activity to refresh notification list
            }, 500);
        });

        // Add clear notifications button functionality
        Button clearNotificationsButton = findViewById(R.id.clearNotificationsButton);
        clearNotificationsButton.setOnClickListener(v -> {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Clear All Notifications")
                .setMessage("Are you sure you want to clear all notification history? This action cannot be undone.")
                .setPositiveButton("Clear All", (dialog, which) -> {
                    com.example.med_sample.utils.NotificationLog.clearAllNotifications(this);
                    Toast.makeText(this, "All notifications cleared!", Toast.LENGTH_SHORT).show();
                    recreate(); // Restart activity to refresh notification list
                })
                .setNegativeButton("Cancel", null)
                .show();
        });
    }

    private boolean checkExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            return alarmManager != null && alarmManager.canScheduleExactAlarms();
        }
        return true;
    }

    private void requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
            startActivity(intent);
            Toast.makeText(this, "Please grant permission to schedule exact alarms", Toast.LENGTH_LONG).show();
        }
    }

    private void markMedicationAsTaken(String medicineName) {
        // TODO: Update the database to mark this medication as taken
        // This could be implemented by updating a "taken" field in your Firebase database
    }

    private void rescheduleNotification(String medicineName, int notificationId) {
        AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;

        Intent intent = new Intent(this, NotificationActivity.class);
        intent.putExtra("medicineName", medicineName);
        intent.putExtra("notificationId", notificationId);

        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        // Calculate time for later notification (30 minutes from now)
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.MINUTE, LATER_DELAY_MINUTES);

        try {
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
            Toast.makeText(this, "Notification rescheduled for 30 minutes later", Toast.LENGTH_SHORT).show();
        } catch (SecurityException e) {
            Toast.makeText(this, "Failed to schedule notification. Please check permissions.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
        finish();
    }
}