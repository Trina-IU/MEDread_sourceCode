package com.example.med_sample.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.example.med_sample.R;

/**
 * Accessibility Helper for high-contrast mode and user-friendly interface enhancements
 * Based on manuscript emphasis on accessibility and user satisfaction ≥95%
 */
public class AccessibilityHelper {
    private static final String TAG = "AccessibilityHelper";
    private static final String PREFS_NAME = "accessibility_prefs";
    private static final String KEY_HIGH_CONTRAST = "high_contrast_mode";
    private static final String KEY_LARGE_TEXT = "large_text_mode";
    private static final String KEY_VOICE_GUIDANCE = "voice_guidance_enabled";

    private final Context context;
    private final SharedPreferences prefs;

    public AccessibilityHelper(Context context) {
        this.context = context;
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /**
     * Enable or disable high-contrast mode
     */
    public void setHighContrastMode(boolean enabled) {
        prefs.edit().putBoolean(KEY_HIGH_CONTRAST, enabled).apply();
        Log.d(TAG, "High contrast mode " + (enabled ? "enabled" : "disabled"));
    }

    /**
     * Check if high-contrast mode is enabled
     */
    public boolean isHighContrastModeEnabled() {
        return prefs.getBoolean(KEY_HIGH_CONTRAST, false);
    }

    /**
     * Enable or disable large text mode
     */
    public void setLargeTextMode(boolean enabled) {
        prefs.edit().putBoolean(KEY_LARGE_TEXT, enabled).apply();
        Log.d(TAG, "Large text mode " + (enabled ? "enabled" : "disabled"));
    }

    /**
     * Check if large text mode is enabled
     */
    public boolean isLargeTextModeEnabled() {
        return prefs.getBoolean(KEY_LARGE_TEXT, false);
    }

    /**
     * Enable or disable voice guidance
     */
    public void setVoiceGuidanceEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_VOICE_GUIDANCE, enabled).apply();
        Log.d(TAG, "Voice guidance " + (enabled ? "enabled" : "disabled"));
    }

    /**
     * Check if voice guidance is enabled
     */
    public boolean isVoiceGuidanceEnabled() {
        return prefs.getBoolean(KEY_VOICE_GUIDANCE, false);
    }

    /**
     * Apply accessibility settings to an activity
     */
    public void applyAccessibilitySettings(Activity activity) {
        if (isHighContrastModeEnabled()) {
            applyHighContrastTheme(activity);
        }

        if (isLargeTextModeEnabled()) {
            applyLargeTextSizes(activity);
        }

        // Apply other accessibility enhancements
        enhanceButtonAccessibility(activity);
        enhanceTextAccessibility(activity);
    }

    /**
     * Apply high-contrast theme to the activity
     */
    private void applyHighContrastTheme(Activity activity) {
        View rootView = activity.findViewById(android.R.id.content);
        if (rootView != null) {
            applyHighContrastToViewGroup((ViewGroup) rootView);
        }
    }

    /**
     * Recursively apply high-contrast colors to view groups
     */
    private void applyHighContrastToViewGroup(ViewGroup viewGroup) {
        for (int i = 0; i < viewGroup.getChildCount(); i++) {
            View child = viewGroup.getChildAt(i);

            if (child instanceof TextView) {
                applyHighContrastToTextView((TextView) child);
            } else if (child instanceof Button) {
                applyHighContrastToButton((Button) child);
            } else if (child instanceof ViewGroup) {
                applyHighContrastToViewGroup((ViewGroup) child);
            }

            // Apply high contrast background
            if (child.getBackground() != null) {
                child.setBackgroundColor(Color.BLACK);
            }
        }

        // Set the viewgroup background to high contrast
        viewGroup.setBackgroundColor(Color.BLACK);
    }

    /**
     * Apply high-contrast styling to TextView
     */
    private void applyHighContrastToTextView(TextView textView) {
        textView.setTextColor(Color.WHITE);
        textView.setBackgroundColor(Color.BLACK);

        // Increase text size for better readability
        float currentSize = textView.getTextSize();
        textView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, currentSize * 1.1f);

        // Add content description for screen readers
        if (textView.getContentDescription() == null) {
            textView.setContentDescription(textView.getText());
        }
    }

    /**
     * Apply high-contrast styling to Button
     */
    private void applyHighContrastToButton(Button button) {
        // Skip applying high contrast to buttons that use our custom inputbtn_bg drawable
        // These buttons already have proper styling and should not be overridden
        int buttonId = button.getId();
        if (buttonId == R.id.btnLogin ||
            buttonId == R.id.accept_btn ||
            buttonId == R.id.decline_btn) {
            // Keep original styling for login, register, and terms buttons
            // Note: Both login and register buttons use btnLogin ID
            return;
        }

        // Also check for MaterialButton instances
        String buttonClassName = button.getClass().getSimpleName();
        if (buttonClassName.contains("MaterialButton")) {
            if (buttonId == R.id.btnLogin ||
                buttonId == R.id.accept_btn ||
                buttonId == R.id.decline_btn) {
                // Keep original styling for MaterialButton instances too
                return;
            }
        }

        button.setTextColor(Color.BLACK);
        button.setBackgroundColor(Color.WHITE);

        // Add border for better visibility
        button.setBackground(ContextCompat.getDrawable(context, R.drawable.high_contrast_button));

        // Increase text size
        float currentSize = button.getTextSize();
        button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, currentSize * 1.2f);

        // Add content description
        if (button.getContentDescription() == null) {
            button.setContentDescription("Button: " + button.getText());
        }
    }

    /**
     * Apply large text sizes throughout the app
     */
    private void applyLargeTextSizes(Activity activity) {
        View rootView = activity.findViewById(android.R.id.content);
        if (rootView != null) {
            applyLargeTextToViewGroup((ViewGroup) rootView);
        }
    }

    /**
     * Recursively apply large text to view groups
     */
    private void applyLargeTextToViewGroup(ViewGroup viewGroup) {
        for (int i = 0; i < viewGroup.getChildCount(); i++) {
            View child = viewGroup.getChildAt(i);

            if (child instanceof TextView) {
                TextView textView = (TextView) child;
                float currentSize = textView.getTextSize();
                textView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, currentSize * 1.3f);
            } else if (child instanceof ViewGroup) {
                applyLargeTextToViewGroup((ViewGroup) child);
            }
        }
    }

    /**
     * Enhance button accessibility
     */
    private void enhanceButtonAccessibility(Activity activity) {
        View rootView = activity.findViewById(android.R.id.content);
        if (rootView != null) {
            enhanceButtonsInViewGroup((ViewGroup) rootView);
        }
    }

    /**
     * Recursively enhance buttons for accessibility
     */
    private void enhanceButtonsInViewGroup(ViewGroup viewGroup) {
        for (int i = 0; i < viewGroup.getChildCount(); i++) {
            View child = viewGroup.getChildAt(i);

            if (child instanceof Button) {
                Button button = (Button) child;

                // Set minimum touch target size (48dp)
                int minSize = (int) (48 * context.getResources().getDisplayMetrics().density);
                button.setMinimumWidth(minSize);
                button.setMinimumHeight(minSize);

                // Add padding for better touch targets
                int padding = (int) (8 * context.getResources().getDisplayMetrics().density);
                button.setPadding(padding, padding, padding, padding);

                // Enable haptic feedback
                button.setHapticFeedbackEnabled(true);

            } else if (child instanceof ViewGroup) {
                enhanceButtonsInViewGroup((ViewGroup) child);
            }
        }
    }

    /**
     * Enhance text accessibility
     */
    private void enhanceTextAccessibility(Activity activity) {
        View rootView = activity.findViewById(android.R.id.content);
        if (rootView != null) {
            enhanceTextInViewGroup((ViewGroup) rootView);
        }
    }

    /**
     * Recursively enhance text for accessibility
     */
    private void enhanceTextInViewGroup(ViewGroup viewGroup) {
        for (int i = 0; i < viewGroup.getChildCount(); i++) {
            View child = viewGroup.getChildAt(i);

            if (child instanceof TextView) {
                TextView textView = (TextView) child;

                // Improve line spacing for better readability
                textView.setLineSpacing(0f, 1.2f);

                // Set content description if not present
                if (textView.getContentDescription() == null && textView.getText() != null) {
                    textView.setContentDescription(textView.getText().toString());
                }

            } else if (child instanceof ViewGroup) {
                enhanceTextInViewGroup((ViewGroup) child);
            }
        }
    }

    /**
     * Toggle high-contrast mode
     */
    public void toggleHighContrastMode(Activity activity) {
        boolean currentMode = isHighContrastModeEnabled();
        setHighContrastMode(!currentMode);

        // Restart activity to apply changes
        activity.recreate();
    }

    /**
     * Toggle large text mode
     */
    public void toggleLargeTextMode(Activity activity) {
        boolean currentMode = isLargeTextModeEnabled();
        setLargeTextMode(!currentMode);

        // Apply changes immediately
        applyLargeTextSizes(activity);
    }

    /**
     * Get accessibility summary for user display
     */
    public String getAccessibilitySummary() {
        StringBuilder summary = new StringBuilder();
        summary.append("Accessibility Settings:\n");
        summary.append("• High Contrast: ").append(isHighContrastModeEnabled() ? "ON" : "OFF").append("\n");
        summary.append("• Large Text: ").append(isLargeTextModeEnabled() ? "ON" : "OFF").append("\n");
        summary.append("• Voice Guidance: ").append(isVoiceGuidanceEnabled() ? "ON" : "OFF");
        return summary.toString();
    }

    /**
     * Reset all accessibility settings to default
     */
    public void resetAccessibilitySettings() {
        prefs.edit().clear().apply();
        Log.d(TAG, "Accessibility settings reset to default");
    }

    /**
     * Check if any accessibility features are enabled
     */
    public boolean hasAccessibilityFeaturesEnabled() {
        return isHighContrastModeEnabled() || isLargeTextModeEnabled() || isVoiceGuidanceEnabled();
    }
}
