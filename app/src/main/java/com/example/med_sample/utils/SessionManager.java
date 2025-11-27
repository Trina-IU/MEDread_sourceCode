package com.example.med_sample.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/**
 * * Session Manager to handle user authentication state and prevent navigation bugs
 * ! Prevents the app from returning to StartPage after user is logged in
 * ? Manages session persistence and authentication flow
 */
public class SessionManager {
    private static final String TAG = "SessionManager";
    private static final String PREF_NAME = "AppPreferences";
    private static final String KEY_FIRST_LAUNCH = "isFirstLaunch";
    private static final String KEY_USER_LOGGED_IN = "userLoggedIn";
    private static final String KEY_LAST_LOGIN_TIME = "lastLoginTime";
    
    private SharedPreferences preferences;
    private SharedPreferences.Editor editor;
    private Context context;
    
    public SessionManager(Context context) {
        this.context = context;
        preferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        editor = preferences.edit();
    }
    
    /**
     * * Mark user as logged in and update session
     */
    public void createLoginSession(String userId, String email) {
        editor.putBoolean(KEY_USER_LOGGED_IN, true);
        editor.putBoolean(KEY_FIRST_LAUNCH, false); // ! Ensure first launch is false
        editor.putLong(KEY_LAST_LOGIN_TIME, System.currentTimeMillis());
        editor.apply();
        
        Log.d(TAG, "Login session created for user: " + email);
    }
    
    /**
     * * Check if user session is valid
     */
    public boolean isLoggedIn() {
        // ! Check both SharedPreferences and Firebase Auth
        boolean prefLoggedIn = preferences.getBoolean(KEY_USER_LOGGED_IN, false);
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        
        boolean firebaseLoggedIn = (currentUser != null);
        
        Log.d(TAG, "Session check - Prefs: " + prefLoggedIn + ", Firebase: " + firebaseLoggedIn);
        
        // ! If Firebase says logged in but prefs say not, update prefs
        if (firebaseLoggedIn && !prefLoggedIn) {
            createLoginSession(currentUser.getUid(), currentUser.getEmail());
            return true;
        }
        
        // ! If prefs say logged in but Firebase doesn't, clear session
        if (prefLoggedIn && !firebaseLoggedIn) {
            clearSession();
            return false;
        }
        
        return firebaseLoggedIn;
    }
    
    /**
     * * Check if this is the first launch
     */
    public boolean isFirstLaunch() {
        boolean firstLaunch = preferences.getBoolean(KEY_FIRST_LAUNCH, true);
        Log.d(TAG, "First launch check: " + firstLaunch);
        return firstLaunch;
    }
    
    /**
     * * Mark first launch as completed
     */
    public void completeFirstLaunch() {
        editor.putBoolean(KEY_FIRST_LAUNCH, false);
        editor.apply();
        Log.d(TAG, "First launch marked as completed");
    }
    
    /**
     * * Clear user session (logout)
     */
    public void clearSession() {
        editor.putBoolean(KEY_USER_LOGGED_IN, false);
        editor.remove(KEY_LAST_LOGIN_TIME);
        editor.apply();
        
        Log.d(TAG, "Session cleared");
    }
    
    /**
     * * Force update session state (useful after login/logout)
     */
    public void refreshSession() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            createLoginSession(currentUser.getUid(), currentUser.getEmail());
        } else {
            clearSession();
        }
    }
    
    /**
     * * Get last login time
     */
    public long getLastLoginTime() {
        return preferences.getLong(KEY_LAST_LOGIN_TIME, 0);
    }
    
    /**
     * * Check if session is expired (24 hours)
     */
    public boolean isSessionExpired() {
        long lastLogin = getLastLoginTime();
        if (lastLogin == 0) return true;
        
        long currentTime = System.currentTimeMillis();
        long sessionDuration = currentTime - lastLogin;
        long maxSessionTime = 24 * 60 * 60 * 1000; // 24 hours
        
        boolean expired = sessionDuration > maxSessionTime;
        Log.d(TAG, "Session expired check: " + expired);
        return expired;
    }
    
    /**
     * * Prevent navigation to StartPage for logged-in users
     */
    public boolean shouldShowStartPage() {
        boolean firstLaunch = isFirstLaunch();
        boolean loggedIn = isLoggedIn();
        
        // ! Only show start page if it's first launch AND user is not logged in
        boolean shouldShow = firstLaunch && !loggedIn;
        
        Log.d(TAG, "Should show start page: " + shouldShow + 
                  " (firstLaunch: " + firstLaunch + ", loggedIn: " + loggedIn + ")");
        
        return shouldShow;
    }
}
