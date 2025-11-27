package com.example.med_sample;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;

public class ForgotPasswordActivity extends AppCompatActivity {

    private EditText emailEditText;
    private Button resetPasswordButton;
    private FirebaseAuth auth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_forgot_password);

        emailEditText = findViewById(R.id.emailEditText);
        resetPasswordButton = findViewById(R.id.resetPasswordButton);
        auth = FirebaseAuth.getInstance();

        resetPasswordButton.setOnClickListener(v -> {
            String email = emailEditText.getText().toString().trim();

            // Validate email input
            if (email.isEmpty()) {
                Toast.makeText(this, "Please enter your email address", Toast.LENGTH_SHORT).show();
                emailEditText.requestFocus();
                return;
            }

            // Validate email format
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                Toast.makeText(this, "Please enter a valid email address", Toast.LENGTH_SHORT).show();
                emailEditText.requestFocus();
                return;
            }

            // Disable button to prevent multiple clicks
            resetPasswordButton.setEnabled(false);
            resetPasswordButton.setText("Sending...");

            // Send password reset email
            auth.sendPasswordResetEmail(email)
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(this, "Password reset email sent to " + email +
                                    "\nPlease check your email and spam folder.", Toast.LENGTH_LONG).show();

                        // Keep the user on this screen so they can choose when to go back to login.
                        // Re-enable the button and restore its label.
                        resetPasswordButton.setEnabled(true);
                        resetPasswordButton.setText("Reset Password");
                    })
                    .addOnFailureListener(e -> {
                        // Re-enable button
                        resetPasswordButton.setEnabled(true);
                        resetPasswordButton.setText("Reset Password");

                        // Handle specific error cases
                        String errorMessage = e.getMessage();
                        if (errorMessage != null) {
                            if (errorMessage.contains("no user record") || errorMessage.contains("user not found")) {
                                Toast.makeText(this, "No account found with this email address", Toast.LENGTH_LONG).show();
                            } else if (errorMessage.contains("network")) {
                                Toast.makeText(this, "Network error. Please check your internet connection and try again.", Toast.LENGTH_LONG).show();
                            } else {
                                Toast.makeText(this, "Error: " + errorMessage, Toast.LENGTH_LONG).show();
                            }
                        } else {
                            Toast.makeText(this, "Failed to send reset email. Please try again.", Toast.LENGTH_SHORT).show();
                        }
                    });
        });

        ImageView backToLoginButton = findViewById(R.id.backToLoginButton);
        backToLoginButton.setOnClickListener(v -> {
            Intent intent = new Intent(ForgotPasswordActivity.this, LoginActivity.class);
            startActivity(intent);
            finish();
        });
    }
}

