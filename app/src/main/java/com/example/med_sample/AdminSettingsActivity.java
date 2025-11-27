package com.example.med_sample;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.EditText;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.example.med_sample.utils.AdminUtils;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.HashMap;
import java.util.Map;

public class AdminSettingsActivity extends AppCompatActivity {
    private static final String TAG = "AdminSettingsActivity";

    private FirebaseFirestore db;
    private FirebaseAuth mAuth;

    private Switch maintenanceModeSwitch;
    private TextView systemStatusText, lastBackupText;
    private Button backupDataButton, clearCacheButton, resetSettingsButton;
    private EditText editServerUrl;
    private EditText editOcrConfig;
    private Button btnSaveServerUrl;
    private Button btnTestServerUrl;
    private Button btnSaveOcrConfig;
    private Spinner modelSpinner;
    private Button testBothModelsButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_settings);
        
        Log.d("AdminSettings", "=== AdminSettingsActivity onCreate() called ===");

        // Check admin access
        checkAdminAccess();

        initializeComponents();
        loadCurrentSettings();
        setupEventListeners();
    }

    private void checkAdminAccess() {
        AdminUtils.checkAdminStatus(new AdminUtils.AdminStatusCallback() {
            @Override
            public void onAdminStatusResult(boolean isAdmin) {
                if (!isAdmin) {
                    Toast.makeText(AdminSettingsActivity.this,
                        "Access denied. Admin privileges required.", Toast.LENGTH_LONG).show();
                    finish();
                }
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Error checking admin status: " + error);
                Toast.makeText(AdminSettingsActivity.this,
                    "Error verifying admin access", Toast.LENGTH_SHORT).show();
                finish();
            }
        });
    }

    private void initializeComponents() {
        db = FirebaseFirestore.getInstance();
        mAuth = FirebaseAuth.getInstance();

        maintenanceModeSwitch = findViewById(R.id.maintenanceModeSwitch);
    // analyticsEnabledSwitch removed - analytics collection disabled
    // feedback feature removed from admin settings

        systemStatusText = findViewById(R.id.systemStatusText);
        lastBackupText = findViewById(R.id.lastBackupText);

        backupDataButton = findViewById(R.id.backupDataButton);
        clearCacheButton = findViewById(R.id.clearCacheButton);
        resetSettingsButton = findViewById(R.id.resetSettingsButton);

        // Setup back button
        findViewById(R.id.backButton).setOnClickListener(v -> finish());

        // Server URL controls
        editServerUrl = findViewById(R.id.editServerUrl);
        editOcrConfig = findViewById(R.id.editOcrConfig);
        btnSaveServerUrl = findViewById(R.id.btnSaveServerUrl);
        btnTestServerUrl = findViewById(R.id.btnTestServerUrl);
        btnSaveOcrConfig = findViewById(R.id.btnSaveOcrConfig);
        
        // * Debug: Check if buttons are found
        Log.d("AdminSettings", "=== BUTTON INITIALIZATION DEBUG ===");
        Log.d("AdminSettings", "btnSaveServerUrl found: " + (btnSaveServerUrl != null));
        Log.d("AdminSettings", "btnTestServerUrl found: " + (btnTestServerUrl != null));
        
        // * Debug: Check if buttons are clickable
        if (btnSaveServerUrl != null) {
            Log.d("AdminSettings", "btnSaveServerUrl clickable: " + btnSaveServerUrl.isClickable());
            Log.d("AdminSettings", "btnSaveServerUrl enabled: " + btnSaveServerUrl.isEnabled());
            Log.d("AdminSettings", "btnSaveServerUrl visibility: " + btnSaveServerUrl.getVisibility());
            Log.d("AdminSettings", "btnSaveServerUrl text: " + btnSaveServerUrl.getText());
        } else {
            Log.e("AdminSettings", "btnSaveServerUrl is NULL!");
        }
        
        if (btnTestServerUrl != null) {
            Log.d("AdminSettings", "btnTestServerUrl clickable: " + btnTestServerUrl.isClickable());
            Log.d("AdminSettings", "btnTestServerUrl enabled: " + btnTestServerUrl.isEnabled());
            Log.d("AdminSettings", "btnTestServerUrl visibility: " + btnTestServerUrl.getVisibility());
            Log.d("AdminSettings", "btnTestServerUrl text: " + btnTestServerUrl.getText());
        } else {
            Log.e("AdminSettings", "btnTestServerUrl is NULL!");
        }
        
        // Model selection controls
        modelSpinner = findViewById(R.id.modelSpinner);
        testBothModelsButton = findViewById(R.id.testBothModelsButton);
        // Pre-populate with currently stored URL
        try {
            String currentUrl = com.example.med_sample.utils.ServerConfig.getBaseUrl(this);
            editServerUrl.setText(currentUrl);
        } catch (Exception ignored) { }

        // Pre-populate OCR config JSON
        try {
            android.content.SharedPreferences prefs = getSharedPreferences("ocr_prefs", MODE_PRIVATE);
            String cfg = prefs.getString("ocr_config", "{\"num_beams\": 5, \"max_length\": 128, \"early_stopping\": true}");
            editOcrConfig.setText(cfg);
        } catch (Exception ignored) { }
    }

    private void loadCurrentSettings() {
        db.collection("app_settings").document("global")
            .get()
            .addOnSuccessListener(document -> {
                if (document.exists()) {
                    // Load switch states
                    Boolean maintenanceMode = document.getBoolean("maintenanceMode");
                    maintenanceModeSwitch.setChecked(maintenanceMode != null ? maintenanceMode : false);

                    // Load status information
                    String systemStatus = document.getString("systemStatus");
                    String lastBackup = document.getString("lastBackup");

                    systemStatusText.setText(systemStatus != null ? systemStatus : "Online");
                    lastBackupText.setText(lastBackup != null ? lastBackup : "Never");
                } else {
                    // Set default values
                    setDefaultSettings();
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error loading settings", e);
                Toast.makeText(this, "Failed to load settings", Toast.LENGTH_SHORT).show();
                setDefaultSettings();
            });
    }

    private void setDefaultSettings() {
        maintenanceModeSwitch.setChecked(false);
        // analyticsEnabledSwitch removed
    // feedbackEnabled default removed
        systemStatusText.setText("Online");
        lastBackupText.setText("Never");
    }

    private void setupEventListeners() {
        // Switch listeners
        maintenanceModeSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            updateSetting("maintenanceMode", isChecked);
            systemStatusText.setText(isChecked ? "Maintenance Mode" : "Online");
        });

        // feedbackEnabled switch removed

        // Button listeners
        backupDataButton.setOnClickListener(v -> {
            Log.d("AdminSettings", "Backup button clicked!");
            performDataBackup();
        });
        clearCacheButton.setOnClickListener(v -> {
            Log.d("AdminSettings", "Clear cache button clicked!");
            clearAppCache();
        });
        resetSettingsButton.setOnClickListener(v -> {
            Log.d("AdminSettings", "Reset settings button clicked!");
            showResetConfirmation();
        });

        Log.d("AdminSettings", "Setting up btnSaveServerUrl click listener...");
        if (btnSaveServerUrl != null) {
            btnSaveServerUrl.setOnClickListener(v -> {
                Log.d("AdminSettings", "Save Server URL button clicked!");
                String url = editServerUrl.getText() != null ? editServerUrl.getText().toString().trim() : "";
                
                if (url.isEmpty()) {
                    Toast.makeText(this, "Please enter a server URL", Toast.LENGTH_LONG).show();
                    return;
                }
                
                // * Validate URL format
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    url = "https://" + url;
                }
                
                try {
                    com.example.med_sample.utils.ServerConfig.saveBaseUrl(this, url);
                    String savedUrl = com.example.med_sample.utils.ServerConfig.getBaseUrl(this);
                    Toast.makeText(this, "Server URL saved: " + savedUrl, Toast.LENGTH_LONG).show();
                    Log.d("AdminSettings", "Server URL saved: " + savedUrl);
                } catch (Exception e) {
                    Toast.makeText(this, "Error saving server URL: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    Log.e("AdminSettings", "Error saving server URL", e);
                }
            });
            Log.d("AdminSettings", "btnSaveServerUrl click listener set successfully");
        } else {
            Log.e("AdminSettings", "Cannot set click listener - btnSaveServerUrl is null!");
        }

        Log.d("AdminSettings", "Setting up btnTestServerUrl click listener...");
        if (btnTestServerUrl != null) {
            btnTestServerUrl.setOnClickListener(v -> {
                Log.d("AdminSettings", "Test Connection button clicked!");
                testServerConnection();
            });
            Log.d("AdminSettings", "btnTestServerUrl click listener set successfully");
        } else {
            Log.e("AdminSettings", "Cannot set click listener - btnTestServerUrl is null!");
        }

        btnSaveOcrConfig.setOnClickListener(v -> saveOcrSettings());
        
        // Setup model selection
        setupModelSelection();
        
        // Test both models button
        testBothModelsButton.setOnClickListener(v -> testBothModels());
        
        Log.d("AdminSettings", "=== AdminSettingsActivity onCreate() completed ===");
    }

    private void updateSetting(String key, Object value) {
        Map<String, Object> updates = new HashMap<>();
        updates.put(key, value);
        updates.put("lastModified", System.currentTimeMillis());
        updates.put("modifiedBy", mAuth.getCurrentUser() != null ? mAuth.getCurrentUser().getUid() : "unknown");

        db.collection("app_settings").document("global")
            .set(updates, com.google.firebase.firestore.SetOptions.merge())
            .addOnSuccessListener(aVoid -> {
                Log.d(TAG, "Setting updated: " + key + " = " + value);
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error updating setting: " + key, e);
                Toast.makeText(this, "Failed to update setting", Toast.LENGTH_SHORT).show();
            });
    }

    private void performDataBackup() {
        new AlertDialog.Builder(this)
            .setTitle("Data Backup")
            .setMessage("This will create a backup of all user data. Continue?")
            .setPositiveButton("Backup", (dialog, which) -> {
                // Read users collection and write a backup document under backups/manual_<ts>
                Toast.makeText(this, "Backup started...", Toast.LENGTH_SHORT).show();
                long ts = System.currentTimeMillis();
                db.collection("users").get()
                    .addOnSuccessListener(query -> {
                        java.util.List<Map<String, Object>> users = new java.util.ArrayList<>();
                        for (com.google.firebase.firestore.QueryDocumentSnapshot doc : query) {
                            Map<String, Object> data = new java.util.HashMap<>(doc.getData());
                            data.put("_id", doc.getId());
                            users.add(data);
                        }
                        Map<String, Object> backupDoc = new java.util.HashMap<>();
                        backupDoc.put("createdAt", ts);
                        backupDoc.put("createdBy", mAuth.getCurrentUser() != null ? mAuth.getCurrentUser().getUid() : "unknown");
                        backupDoc.put("users", users);

                        db.collection("backups").document("manual_" + ts)
                            .set(backupDoc)
                            .addOnSuccessListener(aVoid -> {
                                String currentTime = new java.text.SimpleDateFormat("MMM dd, yyyy HH:mm",
                                    java.util.Locale.getDefault()).format(new java.util.Date(ts));
                                lastBackupText.setText(currentTime);
                                updateSetting("lastBackup", currentTime);
                                Toast.makeText(this, "Backup completed", Toast.LENGTH_SHORT).show();
                            })
                            .addOnFailureListener(e -> {
                                Log.e(TAG, "Backup write failed", e);
                                Toast.makeText(this, "Backup failed", Toast.LENGTH_SHORT).show();
                            });
                    })
                    .addOnFailureListener(e -> {
                        Log.e(TAG, "Backup read failed", e);
                        Toast.makeText(this, "Failed to read user data for backup", Toast.LENGTH_SHORT).show();
                    });
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void clearAppCache() {
        new AlertDialog.Builder(this)
            .setTitle("Clear Cache")
            .setMessage("This will clear temporary files and cached data. Continue?")
            .setPositiveButton("Clear", (dialog, which) -> {
                // Clear cache by deleting files recursively
                try {
                    java.io.File cache = getCacheDir();
                    deleteRecursive(cache);
                    Toast.makeText(this, "Cache cleared successfully", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Log.e(TAG, "Error clearing cache", e);
                    Toast.makeText(this, "Failed to clear cache", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void deleteRecursive(java.io.File fileOrDirectory) {
        if (fileOrDirectory == null || !fileOrDirectory.exists()) return;
        if (fileOrDirectory.isDirectory()) {
            java.io.File[] children = fileOrDirectory.listFiles();
            if (children != null) {
                for (java.io.File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        try { fileOrDirectory.delete(); } catch (Exception ignored) {}
    }

    // Save OCR settings to SharedPreferences
    private void saveOcrSettings() {
        try {
            String cfg = editOcrConfig.getText() != null ? editOcrConfig.getText().toString().trim() : "";
            android.content.SharedPreferences prefs = getSharedPreferences("ocr_prefs", MODE_PRIVATE);
            prefs.edit().putString("ocr_config", cfg).apply();
            Toast.makeText(this, "OCR config saved", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Log.e(TAG, "Failed to save OCR config", e);
            Toast.makeText(this, "Failed to save OCR config", Toast.LENGTH_SHORT).show();
        }
    }

    // Reset OCR settings - REMOVE old configuration
    private void resetOcrSettings() {
        try {
            // Remove from SharedPreferences
            com.example.med_sample.utils.ServerConfig.clearBaseUrl(this);
            android.content.SharedPreferences prefs = getSharedPreferences("ocr_prefs", MODE_PRIVATE);
            prefs.edit().remove("ocr_config").apply();

            // Clear app cache directory (remove old cached OCR results)
            clearCacheDirectory();

            // Reset UI fields to defaults
            editServerUrl.setText(com.example.med_sample.utils.ServerConfig.getBaseUrl(this));
            editOcrConfig.setText("{\"num_beams\": 5, \"max_length\": 128, \"early_stopping\": true}");

            Toast.makeText(this, "OCR settings reset", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Log.e(TAG, "Failed to reset OCR settings", e);
            Toast.makeText(this, "Failed to reset OCR settings", Toast.LENGTH_SHORT).show();
        }
    }

    // Clear cache directory
    private void clearCacheDirectory() {
        try {
            java.io.File cache = getCacheDir();
            deleteRecursive(cache);
        } catch (Exception e) {
            Log.e(TAG, "Error clearing cache directory", e);
        }
    }

    private void showResetConfirmation() {
        new AlertDialog.Builder(this)
            .setTitle("Reset Settings")
            .setMessage("This will reset all admin settings to default values. This action cannot be undone. Continue?")
            .setPositiveButton("Reset", (dialog, which) -> {
                resetToDefaults();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void resetToDefaults() {
        Map<String, Object> defaultSettings = new HashMap<>();
        defaultSettings.put("maintenanceMode", false);
    // feedbackEnabled removed from defaults
        defaultSettings.put("systemStatus", "Online");
        defaultSettings.put("lastModified", System.currentTimeMillis());
        defaultSettings.put("modifiedBy", mAuth.getCurrentUser() != null ? mAuth.getCurrentUser().getUid() : "unknown");

        db.collection("app_settings").document("global")
            .set(defaultSettings)
            .addOnSuccessListener(aVoid -> {
                Toast.makeText(this, "Settings reset to defaults", Toast.LENGTH_SHORT).show();
                setDefaultSettings();
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Error resetting settings", e);
                Toast.makeText(this, "Failed to reset settings", Toast.LENGTH_SHORT).show();
            });
    }
    
    // ==================== MODEL SELECTION METHODS ====================
    
    private void setupModelSelection() {
        // Model options
        String[] modelOptions = {
            "Auto (Smart Selection)",
            "PaddleOCR (Best for handwriting)",
            "EasyOCR (Best for printed text)"
        };

        String[] modelValues = {"auto", "paddle", "easyocr"};
        
        // Create adapter
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<>(
            this, android.R.layout.simple_spinner_item, modelOptions
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        modelSpinner.setAdapter(adapter);
        
        // Load saved model selection
        android.content.SharedPreferences prefs = getSharedPreferences("OCRSettings", MODE_PRIVATE);
        String savedModel = prefs.getString("ocr_model", "auto");
        
        for (int i = 0; i < modelValues.length; i++) {
            if (modelValues[i].equals(savedModel)) {
                modelSpinner.setSelection(i);
                break;
            }
        }
        
        // Save model selection when changed
        modelSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
                String selectedModel = modelValues[position];
                prefs.edit().putString("ocr_model", selectedModel).apply();
                Toast.makeText(AdminSettingsActivity.this, "Model selection saved: " + modelOptions[position], Toast.LENGTH_SHORT).show();
            }
            
            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
    }
    
    private void testBothModels() {
        // Show dialog to select test image
        new AlertDialog.Builder(this)
            .setTitle("Test Both Models")
            .setMessage("This will compare TrOCR vs MiniCPM-o on a test image. Select an image to test.")
            .setPositiveButton("Select Image", (dialog, which) -> {
                // Open image picker
                android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
                intent.setType("image/*");
                startActivityForResult(intent, 1001);
            })
            .setNegativeButton("Cancel", null)
            .show();
    }
    
    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1001 && resultCode == RESULT_OK && data != null) {
            android.net.Uri imageUri = data.getData();
            if (imageUri != null) {
                // Use DualModelOcrHelper to compare both models
                com.example.med_sample.utils.DualModelOcrHelper helper = 
                    new com.example.med_sample.utils.DualModelOcrHelper(this);
                
                try {
                    // Convert URI to File
                    java.io.File imageFile = new java.io.File(imageUri.getPath());
                    
                    helper.compareBothModels(imageFile, new com.example.med_sample.utils.DualModelOcrHelper.CompareCallback() {
                        @Override
                        public void onSuccess(String trocrText, String minicpmText, String recommended) {
                            runOnUiThread(() -> {
                                try {
                                    // Show comparison results
                                    String message = "TrOCR: " + trocrText + "\n\n" +
                                                   "MiniCPM-o: " + minicpmText + "\n\n" +
                                                   "Recommended: " + recommended;
                                    
                                    new AlertDialog.Builder(AdminSettingsActivity.this)
                                        .setTitle("Model Comparison Results")
                                        .setMessage(message)
                                        .setPositiveButton("OK", null)
                                        .show();
                                } catch (Exception e) {
                                    Toast.makeText(AdminSettingsActivity.this, "Error parsing results", Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                        
                        @Override
                        public void onError(String error) {
                            runOnUiThread(() -> {
                                Toast.makeText(AdminSettingsActivity.this, "Comparison failed: " + error, Toast.LENGTH_LONG).show();
                            });
                        }
                    });
                } catch (Exception e) {
                    Toast.makeText(this, "Error processing image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }
        }
    }
    
    // * Test server connection to verify URL is working
    private void testServerConnection() {
        Log.d("AdminSettings", "testServerConnection() called");
        String serverUrl = com.example.med_sample.utils.ServerConfig.getBaseUrl(this);
        
        if (serverUrl.isEmpty()) {
            Toast.makeText(this, "No server URL configured", Toast.LENGTH_LONG).show();
            return;
        }
        
        Toast.makeText(this, "Testing connection to: " + serverUrl, Toast.LENGTH_SHORT).show();
        
        // * Test health endpoint
        new Thread(() -> {
            try {
                java.net.URL url = new java.net.URL(serverUrl + "/health");
                java.net.HttpURLConnection connection = (java.net.HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);
                
                int responseCode = connection.getResponseCode();
                
                runOnUiThread(() -> {
                    if (responseCode == 200) {
                        Toast.makeText(this, "✅ Server connection successful!", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "❌ Server responded with code: " + responseCode, Toast.LENGTH_LONG).show();
                    }
                });
                
            } catch (Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(this, "❌ Connection failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }
}
