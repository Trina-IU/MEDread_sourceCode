package com.example.med_sample;

import android.content.Intent;
import android.os.Bundle;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class ChangePasswordActivity extends AppCompatActivity {

    private EditText currentPasswordEditText;
    private EditText newPasswordEditText;
    private EditText confirmPasswordEditText;
    private Button changeButton;
    private TextView forgotPasswordLink;

    private FirebaseAuth mAuth;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_change_password);

        currentPasswordEditText = findViewById(R.id.currentPassword);
        newPasswordEditText = findViewById(R.id.newPassword);
        confirmPasswordEditText = findViewById(R.id.confirmPassword);
        changeButton = findViewById(R.id.btnChangePassword);
        forgotPasswordLink = findViewById(R.id.forgotPasswordLink);

        // Basic password masking
        currentPasswordEditText.setTransformationMethod(new PasswordTransformationMethod());
        newPasswordEditText.setTransformationMethod(new PasswordTransformationMethod());
        confirmPasswordEditText.setTransformationMethod(new PasswordTransformationMethod());

        mAuth = FirebaseAuth.getInstance();

        changeButton.setOnClickListener(v -> attemptChangePassword());

        forgotPasswordLink.setOnClickListener(v -> {
            startActivity(new Intent(ChangePasswordActivity.this, ForgotPasswordActivity.class));
        });

        // Toolbar back behaviour (if present)
        View back = findViewById(R.id.backToProfileButton);
        if (back != null) back.setOnClickListener(v -> finish());
    }

    private void attemptChangePassword() {
        String current = currentPasswordEditText.getText().toString();
        String nw = newPasswordEditText.getText().toString();
        String confirm = confirmPasswordEditText.getText().toString();

        if (current.isEmpty()) {
            currentPasswordEditText.setError("Enter current password");
            return;
        }
        if (nw.length() < 6) {
            newPasswordEditText.setError("Password must be at least 6 characters");
            return;
        }
        if (!nw.equals(confirm)) {
            confirmPasswordEditText.setError("Passwords do not match");
            return;
        }

        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "No signed in user", Toast.LENGTH_SHORT).show();
            return;
        }

        String email = user.getEmail();
        if (email == null || email.isEmpty()) {
            Toast.makeText(this, "Unable to determine account email", Toast.LENGTH_SHORT).show();
            return;
        }

        AuthCredential credential = EmailAuthProvider.getCredential(email, current);
        user.reauthenticate(credential).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                user.updatePassword(nw).addOnCompleteListener(updateTask -> {
                    if (updateTask.isSuccessful()) {
                        Toast.makeText(ChangePasswordActivity.this, "Password updated successfully", Toast.LENGTH_SHORT).show();
                        finish();
                    } else {
                        Toast.makeText(ChangePasswordActivity.this, "Failed to update password: " + updateTask.getException().getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            } else {
                Toast.makeText(ChangePasswordActivity.this, "Re-authentication failed. Use 'Forgot' if you don't remember your password.", Toast.LENGTH_LONG).show();
            }
        });
    }
}
