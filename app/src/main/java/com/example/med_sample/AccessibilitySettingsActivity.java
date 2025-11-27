package com.example.med_sample;

import android.os.Bundle;
import android.widget.Button;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.example.med_sample.utils.AccessibilityHelper;

public class AccessibilitySettingsActivity extends AppCompatActivity {
    private static final String TAG = "AccessibilitySettings";

    private Switch highContrastSwitch, largeTextSwitch, voiceGuidanceSwitch;
    private Button applySettingsButton, resetSettingsButton;
    private TextView settingsSummaryText;

    private AccessibilityHelper accessibilityHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_accessibility_settings);

        initializeComponents();
        loadCurrentSettings();
        setupClickListeners();
    }

    private void initializeComponents() {
        accessibilityHelper = new AccessibilityHelper(this);

        highContrastSwitch = findViewById(R.id.highContrastSwitch);
        largeTextSwitch = findViewById(R.id.largeTextSwitch);
        voiceGuidanceSwitch = findViewById(R.id.voiceGuidanceSwitch);

        applySettingsButton = findViewById(R.id.applySettingsButton);
        resetSettingsButton = findViewById(R.id.resetSettingsButton);

        settingsSummaryText = findViewById(R.id.settingsSummaryText);
    }

    private void loadCurrentSettings() {
        highContrastSwitch.setChecked(accessibilityHelper.isHighContrastModeEnabled());
        largeTextSwitch.setChecked(accessibilityHelper.isLargeTextModeEnabled());
        voiceGuidanceSwitch.setChecked(accessibilityHelper.isVoiceGuidanceEnabled());

        updateSettingsSummary();
    }

    private void setupClickListeners() {
        highContrastSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            accessibilityHelper.setHighContrastMode(isChecked);
            updateSettingsSummary();

            if (isChecked) {
                Toast.makeText(this, "High contrast mode enabled. Restart app to see full effect.",
                    Toast.LENGTH_LONG).show();
            }
        });

        largeTextSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            accessibilityHelper.setLargeTextMode(isChecked);
            updateSettingsSummary();

            if (isChecked) {
                // Apply large text immediately
                accessibilityHelper.applyAccessibilitySettings(this);
                Toast.makeText(this, "Large text mode enabled", Toast.LENGTH_SHORT).show();
            }
        });

        voiceGuidanceSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            accessibilityHelper.setVoiceGuidanceEnabled(isChecked);
            updateSettingsSummary();

            String message = isChecked ? "Voice guidance enabled" : "Voice guidance disabled";
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        });

        applySettingsButton.setOnClickListener(v -> {
            // Apply all accessibility settings to the current activity
            accessibilityHelper.applyAccessibilitySettings(this);
            Toast.makeText(this, "Accessibility settings applied to this screen", Toast.LENGTH_SHORT).show();
        });

        resetSettingsButton.setOnClickListener(v -> {
            accessibilityHelper.resetAccessibilitySettings();
            loadCurrentSettings();
            Toast.makeText(this, "Accessibility settings reset to default", Toast.LENGTH_SHORT).show();
        });
    }

    private void updateSettingsSummary() {
        settingsSummaryText.setText(accessibilityHelper.getAccessibilitySummary());
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Apply current accessibility settings when returning to this activity
        if (accessibilityHelper.hasAccessibilityFeaturesEnabled()) {
            accessibilityHelper.applyAccessibilitySettings(this);
        }
    }
}
