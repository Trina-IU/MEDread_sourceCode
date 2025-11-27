package com.example.med_sample.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.util.Log;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;

/**
 * * Network Connectivity Manager
 * * Monitors network connectivity and provides real-time status updates
 * * Caches connectivity status to avoid repeated system calls
 * * Handles both WiFi and cellular connections
 */
public class NetworkConnectivityManager {
    
    private static final String TAG = "NetworkConnectivityManager";
    private static NetworkConnectivityManager instance;
    
    private final Context context;
    private final ConnectivityManager connectivityManager;
    private final AtomicBoolean isOnline = new AtomicBoolean(false);
    private final List<ConnectivityListener> listeners = new CopyOnWriteArrayList<>();
    private NetworkCallback networkCallback;
    
    public interface ConnectivityListener {
        void onConnectivityChanged(boolean isOnline);
    }
    
    private NetworkConnectivityManager(Context context) {
        this.context = context.getApplicationContext();
        this.connectivityManager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        initializeConnectivity();
    }
    
    public static synchronized NetworkConnectivityManager getInstance(Context context) {
        if (instance == null) {
            instance = new NetworkConnectivityManager(context);
        }
        return instance;
    }
    
    /**
     * * Initialize connectivity monitoring
     */
    private void initializeConnectivity() {
        // * Check initial connectivity status
        updateConnectivityStatus();
        
        // * Register network callback for real-time updates
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            networkCallback = new NetworkCallback();
            NetworkRequest.Builder builder = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            
            connectivityManager.registerNetworkCallback(builder.build(), networkCallback);
            Log.d(TAG, "Network callback registered for real-time connectivity monitoring");
        }
    }
    
    /**
     * * Get current connectivity status (cached for performance)
     */
    public boolean isOnline() {
        return isOnline.get();
    }
    
    /**
     * * Add connectivity listener
     */
    public void addConnectivityListener(ConnectivityListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
            // * Immediately notify with current status
            listener.onConnectivityChanged(isOnline.get());
        }
    }
    
    /**
     * * Remove connectivity listener
     */
    public void removeConnectivityListener(ConnectivityListener listener) {
        listeners.remove(listener);
    }
    
    /**
     * * Update connectivity status and notify listeners
     */
    private void updateConnectivityStatus() {
        boolean wasOnline = isOnline.get();
        boolean nowOnline = checkConnectivity();
        
        if (wasOnline != nowOnline) {
            isOnline.set(nowOnline);
            Log.d(TAG, "Connectivity changed: " + (nowOnline ? "ONLINE" : "OFFLINE"));
            
            // * Notify all listeners
            for (ConnectivityListener listener : listeners) {
                try {
                    listener.onConnectivityChanged(nowOnline);
                } catch (Exception e) {
                    Log.e(TAG, "Error notifying connectivity listener", e);
                }
            }
        }
    }
    
    /**
     * * Check actual network connectivity
     */
    private boolean checkConnectivity() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                Network network = connectivityManager.getActiveNetwork();
                if (network == null) {
                    return false;
                }
                
                NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(network);
                if (capabilities == null) {
                    return false;
                }
                
                return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                       capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            } else {
                // * Fallback for older Android versions
                android.net.NetworkInfo activeNetwork = connectivityManager.getActiveNetworkInfo();
                return activeNetwork != null && activeNetwork.isConnectedOrConnecting();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking connectivity", e);
            return false;
        }
    }
    
    /**
     * * Network callback for real-time connectivity changes
     */
    private class NetworkCallback extends ConnectivityManager.NetworkCallback {
        @Override
        public void onAvailable(Network network) {
            Log.d(TAG, "Network available: " + network);
            updateConnectivityStatus();
        }
        
        @Override
        public void onLost(Network network) {
            Log.d(TAG, "Network lost: " + network);
            updateConnectivityStatus();
        }
        
        @Override
        public void onCapabilitiesChanged(Network network, NetworkCapabilities networkCapabilities) {
            Log.d(TAG, "Network capabilities changed: " + network);
            updateConnectivityStatus();
        }
    }
    
    /**
     * * Clean up resources
     */
    public void cleanup() {
        if (networkCallback != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
                Log.d(TAG, "Network callback unregistered");
            } catch (Exception e) {
                Log.e(TAG, "Error unregistering network callback", e);
            }
        }
        listeners.clear();
    }
}
