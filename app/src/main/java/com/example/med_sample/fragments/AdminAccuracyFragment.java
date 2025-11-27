package com.example.med_sample.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.example.med_sample.R;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.DocumentReference;
import android.util.Log;

public class AdminAccuracyFragment extends Fragment {

    private TextView accuracyValue;
    private FirebaseFirestore db;
    private ListenerRegistration settingsListener;
    private static final String TAG = "AdminAccuracyFragment";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_admin_accuracy, container, false);
        accuracyValue = view.findViewById(R.id.accuracyValue);
        db = FirebaseFirestore.getInstance();
        // value will be filled by activity/fragment lifecycle callbacks or arguments
        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        // Listen for app settings updates (ocrAccuracy field)
        DocumentReference doc = db.collection("app_settings").document("global");
        settingsListener = doc.addSnapshotListener((snapshot, error) -> {
            if (error != null) {
                Log.e(TAG, "Settings listener error", error);
                return;
            }
            if (snapshot != null && snapshot.exists()) {
                Double ocrAcc = snapshot.getDouble("ocrAccuracy");
                if (ocrAcc != null) {
                    setAccuracyText(String.format("%.1f%%", ocrAcc));
                    return;
                }
            }
            // fallback
            setAccuracyText("--");
        });
    }

    @Override
    public void onStop() {
        super.onStop();
        if (settingsListener != null) settingsListener.remove();
    }

    public void setAccuracyText(String text) {
        if (accuracyValue != null) accuracyValue.setText(text);
    }
}
