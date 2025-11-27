package com.example.med_sample.fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.example.med_sample.R;
import com.example.med_sample.utils.ServerConfig;

public class AdminSettingsFragment extends Fragment {

    private EditText editServerUrl;
    private Button btnSaveServerUrl;
    private Button btnTestServerUrl;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.activity_admin_settings, container, false);
        
        Log.d("AdminSettingsFragment", "=== AdminSettingsFragment onCreateView() called ===");
        
        // Initialize views
        editServerUrl = view.findViewById(R.id.editServerUrl);
        btnSaveServerUrl = view.findViewById(R.id.btnSaveServerUrl);
        btnTestServerUrl = view.findViewById(R.id.btnTestServerUrl);
        
        // * Debug: Check if buttons are found
        Log.d("AdminSettingsFragment", "=== BUTTON INITIALIZATION DEBUG ===");
        Log.d("AdminSettingsFragment", "btnSaveServerUrl found: " + (btnSaveServerUrl != null));
        Log.d("AdminSettingsFragment", "btnTestServerUrl found: " + (btnTestServerUrl != null));
        
        if (btnSaveServerUrl != null) {
            Log.d("AdminSettingsFragment", "btnSaveServerUrl clickable: " + btnSaveServerUrl.isClickable());
            Log.d("AdminSettingsFragment", "btnSaveServerUrl enabled: " + btnSaveServerUrl.isEnabled());
            Log.d("AdminSettingsFragment", "btnSaveServerUrl visibility: " + btnSaveServerUrl.getVisibility());
            Log.d("AdminSettingsFragment", "btnSaveServerUrl text: " + btnSaveServerUrl.getText());
        } else {
            Log.e("AdminSettingsFragment", "btnSaveServerUrl is NULL!");
        }
        
        if (btnTestServerUrl != null) {
            Log.d("AdminSettingsFragment", "btnTestServerUrl clickable: " + btnTestServerUrl.isClickable());
            Log.d("AdminSettingsFragment", "btnTestServerUrl enabled: " + btnTestServerUrl.isEnabled());
            Log.d("AdminSettingsFragment", "btnTestServerUrl visibility: " + btnTestServerUrl.getVisibility());
            Log.d("AdminSettingsFragment", "btnTestServerUrl text: " + btnTestServerUrl.getText());
        } else {
            Log.e("AdminSettingsFragment", "btnTestServerUrl is NULL!");
        }
        
        // Pre-populate with currently stored URL
        if (editServerUrl != null) {
            String currentUrl = ServerConfig.getBaseUrl(getContext());
            editServerUrl.setText(currentUrl);
            Log.d("AdminSettingsFragment", "Pre-populated URL: " + currentUrl);
        }
        
        // Set up click listeners
        setupClickListeners();
        
        Log.d("AdminSettingsFragment", "=== AdminSettingsFragment onCreateView() completed ===");
        
        return view;
    }
    
    private void setupClickListeners() {
        Log.d("AdminSettingsFragment", "Setting up click listeners...");
        
        if (btnSaveServerUrl != null) {
            btnSaveServerUrl.setOnClickListener(v -> {
                Log.d("AdminSettingsFragment", "Save Server URL button clicked!");
                String url = editServerUrl.getText() != null ? editServerUrl.getText().toString().trim() : "";
                
                if (url.isEmpty()) {
                    Toast.makeText(getContext(), "Please enter a server URL", Toast.LENGTH_LONG).show();
                    return;
                }
                
                // * Validate URL format
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    url = "https://" + url;
                }
                
                try {
                    ServerConfig.saveBaseUrl(getContext(), url);
                    String savedUrl = ServerConfig.getBaseUrl(getContext());
                    Toast.makeText(getContext(), "Server URL saved: " + savedUrl, Toast.LENGTH_LONG).show();
                    Log.d("AdminSettingsFragment", "Server URL saved: " + savedUrl);
                } catch (Exception e) {
                    Toast.makeText(getContext(), "Error saving server URL: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    Log.e("AdminSettingsFragment", "Error saving server URL", e);
                }
            });
            Log.d("AdminSettingsFragment", "btnSaveServerUrl click listener set successfully");
        } else {
            Log.e("AdminSettingsFragment", "Cannot set click listener - btnSaveServerUrl is null!");
        }
        
        if (btnTestServerUrl != null) {
            btnTestServerUrl.setOnClickListener(v -> {
                Log.d("AdminSettingsFragment", "Test Connection button clicked!");
                testServerConnection();
            });
            Log.d("AdminSettingsFragment", "btnTestServerUrl click listener set successfully");
        } else {
            Log.e("AdminSettingsFragment", "Cannot set click listener - btnTestServerUrl is null!");
        }
    }
    
    // * Test server connection to verify URL is working
    private void testServerConnection() {
        Log.d("AdminSettingsFragment", "testServerConnection() called");
        String serverUrl = ServerConfig.getBaseUrl(getContext());
        
        if (serverUrl.isEmpty()) {
            Toast.makeText(getContext(), "No server URL configured", Toast.LENGTH_LONG).show();
            return;
        }
        
        Toast.makeText(getContext(), "Testing connection to: " + serverUrl, Toast.LENGTH_SHORT).show();
        
        // * Test health endpoint
        new Thread(() -> {
            try {
                java.net.URL url = new java.net.URL(serverUrl + "/health");
                java.net.HttpURLConnection connection = (java.net.HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);
                
                int responseCode = connection.getResponseCode();
                
                getActivity().runOnUiThread(() -> {
                    if (responseCode == 200) {
                        Toast.makeText(getContext(), "✅ Server connection successful!", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(getContext(), "❌ Server responded with code: " + responseCode, Toast.LENGTH_LONG).show();
                    }
                });
                
            } catch (Exception e) {
                getActivity().runOnUiThread(() -> {
                    Toast.makeText(getContext(), "❌ Connection failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }
}
