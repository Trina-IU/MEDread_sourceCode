package com.example.med_sample.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.util.Log;

import org.opencv.android.OpenCVLoader;
import org.opencv.android.Utils;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;
import org.opencv.imgproc.CLAHE;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 7-stage handwriting preprocessing pipeline based on the Doctor's Prescription System
 * Implements the exact preprocessing steps from the reference system for optimal character recognition
 */
public class HandwritingPipelinePreprocessor {
    private static final String TAG = "HandwritingPipelinePreprocessor";
    
    // * Minimum dimensions for handwriting analysis (from reference system)
    private static final int MIN_WIDTH = 800;
    private static final int MIN_HEIGHT = 200;
    
    // * OpenCV kernel sizes for morphological operations
    private static final Size MORPHOLOGY_KERNEL_SIZE = new Size(3, 3);
    private static final Size CLAHE_GRID_SIZE = new Size(8, 8);
    
    // * Threshold values for image enhancement
    private static final double CONTRAST_ALPHA = 2.5; // Higher contrast for handwriting
    private static final int BRIGHTNESS_BETA = 10;
    
    static {
        if (!OpenCVLoader.initDebug()) {
            Log.e(TAG, "OpenCV initialization failed");
        } else {
            Log.d(TAG, "OpenCV loaded successfully for handwriting preprocessing");
        }
    }
    
    private Context context;
    
    public HandwritingPipelinePreprocessor(Context context) {
        this.context = context;
    }
    
    /**
     * * Main preprocessing pipeline - 7 stages as per reference system
     * @param originalBitmap Input image
     * @param imagePath Path for EXIF orientation correction
     * @return Processed bitmap ready for contour detection
     */
    public Bitmap preprocessForHandwriting(Bitmap originalBitmap, String imagePath) {
        if (originalBitmap == null) {
            Log.e(TAG, "Input bitmap is null");
            return null;
        }
        
        long startTime = System.currentTimeMillis();
        Log.d(TAG, "Starting 7-stage handwriting preprocessing pipeline...");
        
        try {
            // * Stage 1: Image Loading & Resizing
            Bitmap resizedBitmap = ensureMinimumSize(originalBitmap);
            Log.d(TAG, "Stage 1: Resized to " + resizedBitmap.getWidth() + "x" + resizedBitmap.getHeight());
            
            // * Standardize to 300x300 for consistent contour detection
            if (resizedBitmap.getWidth() != 300 || resizedBitmap.getHeight() != 300) {
                resizedBitmap = Bitmap.createScaledBitmap(resizedBitmap, 300, 300, true);
                Log.d(TAG, "Standardized to 300x300 for consistent processing");
            }
            
            // * Stage 2: Orientation Correction
            Bitmap orientedBitmap = correctOrientation(resizedBitmap, imagePath);
            Log.d(TAG, "Stage 2: Orientation corrected");
            
            // * Stage 3: Convert to OpenCV Mat
            Mat imageMat = new Mat();
            Utils.bitmapToMat(orientedBitmap, imageMat);
            Log.d(TAG, "Stage 3: Converted to OpenCV Mat");
            
            // * Stage 4: Grayscale Conversion
            Mat grayscaleMat = new Mat();
            if (imageMat.channels() == 3) {
                Imgproc.cvtColor(imageMat, grayscaleMat, Imgproc.COLOR_BGR2GRAY);
            } else {
                grayscaleMat = imageMat.clone();
            }
            Log.d(TAG, "Stage 4: Converted to grayscale");
            
            // * Stage 5: Image Enhancement (absdiff + median blur + normalize + morphologyEx + CLAHE)
            Mat enhancedMat = enhanceImage(grayscaleMat);
            Log.d(TAG, "Stage 5: Image enhancement applied");
            
            // * Stage 6: Thresholding
            Mat thresholdMat = new Mat();
            Imgproc.threshold(enhancedMat, thresholdMat, 0, 255, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU);
            Log.d(TAG, "Stage 6: Binary thresholding applied");
            
            // * Stage 7: Convert back to Bitmap
            Bitmap processedBitmap = Bitmap.createBitmap(thresholdMat.cols(), thresholdMat.rows(), Bitmap.Config.ARGB_8888);
            Utils.matToBitmap(thresholdMat, processedBitmap);
            Log.d(TAG, "Stage 7: Converted back to Bitmap");
            
            // * Cleanup
            imageMat.release();
            grayscaleMat.release();
            enhancedMat.release();
            thresholdMat.release();
            
            if (orientedBitmap != resizedBitmap) {
                orientedBitmap.recycle();
            }
            if (resizedBitmap != originalBitmap) {
                resizedBitmap.recycle();
            }
            
            long endTime = System.currentTimeMillis();
            Log.d(TAG, "Handwriting preprocessing complete in " + (endTime - startTime) + "ms");
            
            return processedBitmap;
            
        } catch (Exception e) {
            Log.e(TAG, "Error in handwriting preprocessing pipeline", e);
            return originalBitmap; // Return original if processing fails
        }
    }
    
    /**
     * * Stage 1: Ensure minimum dimensions for handwriting analysis
     */
    private Bitmap ensureMinimumSize(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        
        if (width >= MIN_WIDTH && height >= MIN_HEIGHT) {
            return bitmap; // No resizing needed
        }
        
        // * Calculate scale factor to meet minimum requirements
        float scaleX = (float) MIN_WIDTH / width;
        float scaleY = (float) MIN_HEIGHT / height;
        float scale = Math.max(scaleX, scaleY);
        
        int newWidth = Math.round(width * scale);
        int newHeight = Math.round(height * scale);
        
        Log.d(TAG, "Scaling image from " + width + "x" + height + " to " + newWidth + "x" + newHeight);
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true);
    }
    
    /**
     * * Stage 2: Correct image orientation based on EXIF data
     */
    private Bitmap correctOrientation(Bitmap bitmap, String imagePath) {
        if (imagePath == null) {
            return bitmap; // No EXIF data available
        }
        
        try {
            ExifInterface exif = new ExifInterface(imagePath);
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            
            Matrix matrix = new Matrix();
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    matrix.postRotate(90);
                    break;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    matrix.postRotate(180);
                    break;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    matrix.postRotate(270);
                    break;
                default:
                    return bitmap; // No rotation needed
            }
            
            Bitmap rotatedBitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            Log.d(TAG, "Applied rotation for orientation: " + orientation);
            return rotatedBitmap;
            
        } catch (IOException e) {
            Log.w(TAG, "Could not read EXIF data: " + e.getMessage());
            return bitmap;
        }
    }
    
    /**
     * * Stage 5: Image Enhancement - implements the exact pipeline from reference system
     * 1. absdiff with median blur
     * 2. normalize
     * 3. morphologyEx (opening)
     * 4. CLAHE
     */
    private Mat enhanceImage(Mat grayscaleMat) {
        Mat enhanced = grayscaleMat.clone();
        
        try {
            // * Step 1: absdiff with median blur (noise reduction)
            Mat medianBlurred = new Mat();
            Imgproc.medianBlur(grayscaleMat, medianBlurred, 5);
            
            Mat absdiff = new Mat();
            org.opencv.core.Core.absdiff(grayscaleMat, medianBlurred, absdiff);
            Log.d(TAG, "Applied absdiff with median blur");
            
            // * Step 2: normalize
            Mat normalized = new Mat();
            Core.normalize(absdiff, normalized, 0, 255, Core.NORM_MINMAX);
            Log.d(TAG, "Applied normalization");
            
            // * Step 3: morphologyEx (opening) - removes noise
            Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, MORPHOLOGY_KERNEL_SIZE);
            Mat morphed = new Mat();
            Imgproc.morphologyEx(normalized, morphed, Imgproc.MORPH_OPEN, kernel);
            Log.d(TAG, "Applied morphological opening");
            
            // * Step 4: CLAHE (Contrast Limited Adaptive Histogram Equalization)
            CLAHE clahe = Imgproc.createCLAHE(2.0, CLAHE_GRID_SIZE);
            clahe.apply(morphed, enhanced);
            Log.d(TAG, "Applied CLAHE for contrast enhancement");
            
            // * Cleanup intermediate matrices
            medianBlurred.release();
            absdiff.release();
            normalized.release();
            kernel.release();
            morphed.release();
            
        } catch (Exception e) {
            Log.e(TAG, "Error in image enhancement", e);
            enhanced = grayscaleMat.clone(); // Return original if enhancement fails
        }
        
        return enhanced;
    }
    
    /**
     * * Get preprocessing statistics for debugging
     */
    public String getPreprocessingStats(Bitmap original, Bitmap processed) {
        if (original == null || processed == null) {
            return "Invalid bitmaps";
        }
        
        return String.format("Original: %dx%d, Processed: %dx%d, Scale: %.2fx", 
            original.getWidth(), original.getHeight(),
            processed.getWidth(), processed.getHeight(),
            (float) processed.getWidth() / original.getWidth());
    }
}
