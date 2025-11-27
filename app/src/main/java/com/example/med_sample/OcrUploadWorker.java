package com.example.med_sample;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Data;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import android.util.Log;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.FirebaseFirestore;
import com.example.med_sample.utils.AdminUtils;
import java.util.HashMap;
import java.util.Map;

public class OcrUploadWorker extends Worker {
    public OcrUploadWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }
    @NonNull
    @Override
    public Result doWork() {
        Data input = getInputData();
        String userId = input.getString("userId");
        String ocrText = input.getString("ocrText");
        String correctedText = input.getString("correctedText");
        long timestamp = input.getLong("timestamp", System.currentTimeMillis());
        String modelVersion = input.getString("modelVersion");
        String userFeedback = input.getString("userFeedback");
        
        // * Prevent stuck uploads for empty OCR/corrected text
        if (ocrText == null || ocrText.trim().isEmpty() || correctedText == null || correctedText.trim().isEmpty()) {
            Log.w("OcrUploadWorker", "Skipping upload: OCR or corrected text is empty");
            return Result.failure();
        }
        
        // * Check admin status before uploading
        if (!AdminUtils.isUserAdmin()) {
            Log.w("OcrUploadWorker", "Skipping upload: User is not admin");
            return Result.success(); // Return success to avoid retries
        }
        
        try {
            // * Save Firestore document (text only, no images)
            Map<String, Object> doc = new HashMap<>();
            doc.put("userId", userId);
            doc.put("timestamp", timestamp);
            doc.put("originalOcrText", ocrText);
            doc.put("correctedText", correctedText);
            doc.put("imageUrl", null); // No image URL since we're not using Storage
            doc.put("modelVersion", modelVersion);
            if (userFeedback != null) doc.put("userFeedback", userFeedback);
            
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            Tasks.await(db.collection("OCR_MachineLearning").add(doc));
            
            Log.d("OcrUploadWorker", "OCR correction uploaded successfully to Firestore");
            return Result.success();
        } catch (Exception e) {
            Log.e("OcrUploadWorker", "Upload failed", e);
            return Result.retry();
        }
    }
}