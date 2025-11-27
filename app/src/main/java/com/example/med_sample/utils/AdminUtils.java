package com.example.med_sample.utils;

import android.util.Log;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GetTokenResult;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Tasks;
import androidx.annotation.NonNull;

/**
 * * Utility class for handling admin-related functionality
 * * Checks user admin status using Firebase custom claims
 */
public class AdminUtils {
    private static final String TAG = "AdminUtils";
    
    /**
     * * Interface for admin status callback
     */
    public interface AdminStatusCallback {
        void onAdminStatusResult(boolean isAdmin);
        void onError(String error);
    }
    
    /**
     * * Checks if the current user has admin privileges
     * * @param callback Callback to receive the admin status result
     */
    public static void checkAdminStatus(AdminStatusCallback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onError("User not authenticated");
            return;
        }
        
        user.getIdToken(true)
            .addOnCompleteListener(new OnCompleteListener<GetTokenResult>() {
                @Override
                public void onComplete(@NonNull Task<GetTokenResult> task) {
                    if (task.isSuccessful()) {
                        GetTokenResult result = task.getResult();
                        if (result != null && result.getClaims() != null) {
                            // * Check for admin claims
                            Boolean isAdmin = result.getClaims().get("admin") != null ? 
                                (Boolean) result.getClaims().get("admin") : false;
                            String role = result.getClaims().get("role") != null ? 
                                (String) result.getClaims().get("role") : "";
                            Boolean isAdminFlag = result.getClaims().get("isAdmin") != null ? 
                                (Boolean) result.getClaims().get("isAdmin") : false;
                            
                            boolean hasAdminAccess = isAdmin || "admin".equals(role) || isAdminFlag;
                            Log.d(TAG, "Admin status check - isAdmin: " + isAdmin + 
                                ", role: " + role + ", isAdminFlag: " + isAdminFlag + 
                                ", hasAdminAccess: " + hasAdminAccess);
                            
                            callback.onAdminStatusResult(hasAdminAccess);
                        } else {
                            Log.w(TAG, "No custom claims found");
                            callback.onAdminStatusResult(false);
                        }
                    } else {
                        Log.e(TAG, "Error getting ID token", task.getException());
                        callback.onError("Error checking admin status: " + 
                            (task.getException() != null ? task.getException().getMessage() : "Unknown error"));
                    }
                }
            });
    }
    
    /**
     * * Checks if the current user has admin privileges synchronously
     * * Note: This method forces token refresh and should be used carefully
     * * @return true if user is admin, false otherwise
     */
    public static boolean isUserAdmin() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            return false;
        }
        
        try {
            // * Force token refresh to get latest claims
            GetTokenResult result = Tasks.await(user.getIdToken(true));
            if (result != null && result.getClaims() != null) {
                Boolean isAdmin = result.getClaims().get("admin") != null ? 
                    (Boolean) result.getClaims().get("admin") : false;
                String role = result.getClaims().get("role") != null ? 
                    (String) result.getClaims().get("role") : "";
                Boolean isAdminFlag = result.getClaims().get("isAdmin") != null ? 
                    (Boolean) result.getClaims().get("isAdmin") : false;
                
                return isAdmin || "admin".equals(role) || isAdminFlag;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking admin status synchronously", e);
        }
        
        return false;
    }
}
