package com.example.med_sample;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

public class LoginActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private EditText inputEmail, inputPassword;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        mAuth = FirebaseAuth.getInstance();

        inputEmail = findViewById(R.id.inputUsername); // Username field reused for email
        inputPassword = findViewById(R.id.inputPassword);
        CheckBox showPassword = findViewById(R.id.showPassword);

        showPassword.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                inputPassword.setInputType(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            } else {
                inputPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            }
        });

        inputPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                findViewById(R.id.btnLogin).performClick();
            }
            return true;
        });

        View loginBtn = findViewById(R.id.btnLogin);
        loginBtn.setOnClickListener(v -> {
            String email = inputEmail.getText().toString().trim();
            String password = inputPassword.getText().toString().trim();

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Please fill in all fields", Toast.LENGTH_SHORT).show();
                return;
            }

            mAuth.signInWithEmailAndPassword(email, password)
                    .addOnCompleteListener(task -> {
                        if (task.isSuccessful()) {
                            FirebaseUser user = mAuth.getCurrentUser();
                            if (user != null && user.isEmailVerified()) {
                                Toast.makeText(this, "Login Successful!", Toast.LENGTH_SHORT).show();

                                // * Update last login timestamp
                                updateLastLogin(user);

                                // Check if user is admin and route accordingly
                                com.example.med_sample.utils.AdminUtils.checkAdminStatus(new com.example.med_sample.utils.AdminUtils.AdminStatusCallback() {
                                    @Override
                                    public void onAdminStatusResult(boolean isAdmin) {
                                        if (isAdmin) {
                                            startActivity(new Intent(LoginActivity.this, AdminDashboardActivity.class));
                                        } else {
                                            startActivity(new Intent(LoginActivity.this, Dashboard_main.class));
                                        }
                                        finish();
                                    }

                                    @Override
                                    public void onError(String error) {
                                        // Default to regular dashboard on error
                                        startActivity(new Intent(LoginActivity.this, Dashboard_main.class));
                                        finish();
                                    }
                                });
                            } else {
                                Toast.makeText(this, "Please verify your email before logging in.", Toast.LENGTH_LONG).show();
                                mAuth.signOut(); // Sign out the user if email is not verified
                            }
                        } else {
                            Toast.makeText(this, "Login Failed: " + task.getException().getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
        });

        TextView forgotPassword = findViewById(R.id.forgotPassword);
        forgotPassword.setOnClickListener(v -> {
            startActivity(new Intent(this, ForgotPasswordActivity.class));
        });

        View createAccountBtn = findViewById(R.id.textViewCreateAccount);
        createAccountBtn.setOnClickListener(v -> {
            startActivity(new Intent(this, RegisterActivity.class));
        });
    }

    /**
     * * Update last login timestamp in Firebase
     * ! Creates user document if it doesn't exist
     */
    private void updateLastLogin(FirebaseUser user) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("users").document(user.getUid())
            .update("lastLoginAt", FieldValue.serverTimestamp())
            .addOnSuccessListener(aVoid -> {
                android.util.Log.d("LoginActivity", "Last login timestamp updated for user: " + user.getUid());
            })
            .addOnFailureListener(e -> {
                android.util.Log.e("LoginActivity", "Failed to update last login", e);
                // Create document if it doesn't exist
                Map<String, Object> userData = new HashMap<>();
                userData.put("email", user.getEmail());
                userData.put("lastLoginAt", FieldValue.serverTimestamp());
                userData.put("scans", 0);
                userData.put("role", "user");
                userData.put("isAdmin", false);
                userData.put("accountStatus", "active");
                db.collection("users").document(user.getUid()).set(userData, SetOptions.merge());
            });
    }
}