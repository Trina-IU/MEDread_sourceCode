package com.example.med_sample.ml;

import android.content.Context;
import android.util.Log;

import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * * Downloads vocabulary/confusion artifacts from Firebase Storage and stores them locally.
 * * The app can load these to improve OCR post-processing without on-device PyTorch.
 */
public final class RemoteVocabularySync {
    private static final String TAG = "RemoteVocabularySync";

    private RemoteVocabularySync() {}

    public interface SyncCallback {
        void onComplete(boolean success, String message);
    }

    public static void sync(Context context, SyncCallback callback) {
        try {
            FirebaseStorage storage = FirebaseStorage.getInstance();
            StorageReference vocabRef = storage.getReference().child("ml_artifacts/vocab.json");
            StorageReference confusionRef = storage.getReference().child("ml_artifacts/confusions.json");

            File localDir = new File(context.getFilesDir(), "ml_artifacts");
            if (!localDir.exists()) localDir.mkdirs();
            File localVocab = new File(localDir, "vocab.json");
            File localConfusions = new File(localDir, "confusions.json");

            // Download vocab first, then confusions; report completion at the end
            vocabRef.getFile(localVocab)
                .addOnSuccessListener(taskSnapshot -> {
                    confusionRef.getFile(localConfusions)
                        .addOnSuccessListener(taskSnapshot2 -> {
                            Log.d(TAG, "Vocabulary and confusions synced");
                            if (callback != null) callback.onComplete(true, "Artifacts synced");
                        })
                        .addOnFailureListener(e2 -> {
                            Log.w(TAG, "Confusions artifact missing or failed: " + e2.getMessage());
                            if (callback != null) callback.onComplete(true, "Vocab synced; confusions missing");
                        });
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Vocab artifact missing or failed: " + e.getMessage());
                    if (callback != null) callback.onComplete(false, "No vocab found");
                });
        } catch (Throwable t) {
            if (callback != null) callback.onComplete(false, t.getMessage());
        }
    }

    // Convenience loaders
    public static Set<String> loadVocabulary(Context context) {
        try {
            File file = new File(new File(context.getFilesDir(), "ml_artifacts"), "vocab.json");
            if (!file.exists()) return new HashSet<>();
            FileInputStream fis = new FileInputStream(file);
            BufferedReader reader = new BufferedReader(new InputStreamReader(fis, StandardCharsets.UTF_8));
            Set<String> vocab = new HashSet<>();
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) vocab.add(line.replace("\"", "").replace(",", ""));
            }
            reader.close();
            return vocab;
        } catch (Exception e) {
            Log.w(TAG, "Failed to load vocab.json: " + e.getMessage());
            return new HashSet<>();
        }
    }
}


