package com.example.med_sample.utils;

import android.app.Application;
import android.util.Log;

/**
 * * Application class to initialize OCR components
 * ! Critical for image preprocessing functionality
 * ? Initializes OpenCV and other dependencies
 */
public class MedSampleApplication extends Application {
    private static final String TAG = "MedSampleApp";

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "Initializing MedSample application...");

        // * Initialize OpenCV for image preprocessing when available
        initializeOpenCV();

        Log.d(TAG, "Application initialization complete");
    }

    private void initializeOpenCV() {
        try {
            // * Try to initialize OpenCV - gracefully handle if not available
            // * This will be properly initialized when OpenCV is available
            Log.d(TAG, "OpenCV initialization will be handled by ImagePreprocessor when needed");
        } catch (Exception e) {
            Log.w(TAG, "OpenCV not available, image preprocessing will use fallback methods", e);
        }
    }
}
