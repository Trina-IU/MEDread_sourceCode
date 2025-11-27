package com.example.med_sample;

import android.app.Application;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.util.Log;

import com.example.med_sample.data.repository.MedicationRepository;
import com.example.med_sample.services.WorkManagerSyncService;
import com.example.med_sample.utils.NetworkUtils;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;

public class MyApplication extends Application {
    private static final String TAG = "MyApplication";
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;

    @Override
    public void onCreate() {
        super.onCreate();

        // Initialize Firebase first and wait for it to complete
        try {
        FirebaseApp.initializeApp(this);
            Log.d(TAG, "Firebase initialized successfully");

            // Wait a moment to ensure Firebase initialization is complete
            Thread.sleep(100);

            // Check if Firebase Auth is working
            FirebaseAuth auth = FirebaseAuth.getInstance();
            Log.d(TAG, "FirebaseAuth obtained: " + (auth != null));
        } catch (Exception e) {
            Log.e(TAG, "Error initializing Firebase", e);
        }

        try {
            // Initialize repository after Firebase is ready
            MedicationRepository repository = MedicationRepository.getInstance(this);
            Log.d(TAG, "Repository initialized: " + (repository != null));
        } catch (Exception e) {
            Log.e(TAG, "Error initializing repository", e);
        }

        // Set up background sync
        WorkManagerSyncService.initialize(this);

        // Initialize network monitoring
        initializeNetworkMonitoring();

        // Only try to sync if user is authenticated and repository was initialized
        try {
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
                Log.d(TAG, "User is authenticated, requesting sync");
            WorkManagerSyncService.requestImmediateSync(this);
            } else {
                Log.d(TAG, "No authenticated user, skipping initial sync");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking authentication state", e);
        }
    }

    private void initializeNetworkMonitoring() {
        try {
            connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (connectivityManager != null) {
                networkCallback = new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onAvailable(Network network) {
                        super.onAvailable(network);
                        Log.d(TAG, "Network connection restored");
                        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
                            WorkManagerSyncService.requestImmediateSync(getApplicationContext());
                        }
                    }

                    @Override
                    public void onLost(Network network) {
                        super.onLost(network);
                        Log.d(TAG, "Network connection lost");
                    }
                };

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    connectivityManager.registerDefaultNetworkCallback(networkCallback);
                } else {
                    NetworkRequest request = new NetworkRequest.Builder()
                            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                            .build();
                    connectivityManager.registerNetworkCallback(request, networkCallback);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error initializing network monitoring", e);
        }
    }

    @Override
    public void onTerminate() {
        super.onTerminate();
        if (connectivityManager != null && networkCallback != null) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
            } catch (Exception e) {
                Log.e(TAG, "Error unregistering network callback", e);
            }
        }
    }
}