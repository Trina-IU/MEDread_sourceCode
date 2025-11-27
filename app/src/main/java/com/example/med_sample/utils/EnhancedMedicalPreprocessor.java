package com.example.med_sample.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.util.Log;
import org.opencv.android.Utils;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;

/**
 * Enhanced medical handwriting preprocessing for 90%+ OCR accuracy
 * Optimized specifically for doctor's prescriptions and medical text
 */
public class EnhancedMedicalPreprocessor {
    private static final String TAG = "EnhancedMedicalPreprocessor";
    
    private Context context;
    
    public EnhancedMedicalPreprocessor(Context context) {
        this.context = context;
    }
    
    /**
     * Main preprocessing pipeline for medical handwriting
     * Target: 90%+ accuracy for medical text recognition
     */
    public Bitmap preprocessForMedicalOcr(Bitmap originalBitmap) {
        if (originalBitmap == null) {
            Log.e(TAG, "Original bitmap is null");
            return null;
        }
        
        try {
            Log.d(TAG, "Starting enhanced medical preprocessing pipeline");
            
            // * Step 1: Ensure minimum size for handwriting recognition
            Bitmap sizedBitmap = ensureMinimumSize(originalBitmap);
            Log.d(TAG, "Size optimization: " + originalBitmap.getWidth() + "x" + originalBitmap.getHeight() + 
                       " -> " + sizedBitmap.getWidth() + "x" + sizedBitmap.getHeight());
            
            // * Step 2: Convert to OpenCV Mat for advanced processing
            Mat originalMat = new Mat();
            Utils.bitmapToMat(sizedBitmap, originalMat);
            
            // * Step 3: Medical handwriting-specific preprocessing
            Mat processedMat = preprocessMedicalHandwriting(originalMat);
            
            // * Step 4: Convert back to Bitmap
            Bitmap resultBitmap = Bitmap.createBitmap(processedMat.cols(), processedMat.rows(), Bitmap.Config.ARGB_8888);
            Utils.matToBitmap(processedMat, resultBitmap);
            
            // * Cleanup
            originalMat.release();
            processedMat.release();
            
            Log.d(TAG, "Enhanced medical preprocessing completed successfully");
            return resultBitmap;
            
        } catch (Exception e) {
            Log.e(TAG, "Error in enhanced medical preprocessing", e);
            return originalBitmap; // * Return original if processing fails
        }
    }
    
    /**
     * Ensure minimum size for handwriting recognition
     * Medical handwriting needs larger images for accurate recognition
     */
    private Bitmap ensureMinimumSize(Bitmap bitmap) {
        int minWidth = 800;  // * Minimum width for handwriting
        int minHeight = 200; // * Minimum height for handwriting
        
        if (bitmap.getWidth() >= minWidth && bitmap.getHeight() >= minHeight) {
            return bitmap;
        }
        
        // * Calculate scale factor to meet minimum requirements
        float scaleX = (float) minWidth / bitmap.getWidth();
        float scaleY = (float) minHeight / bitmap.getHeight();
        float scale = Math.max(scaleX, scaleY);
        
        int newWidth = Math.round(bitmap.getWidth() * scale);
        int newHeight = Math.round(bitmap.getHeight() * scale);
        
        Log.d(TAG, "Scaling image: " + bitmap.getWidth() + "x" + bitmap.getHeight() + 
                   " -> " + newWidth + "x" + newHeight + " (scale: " + scale + ")");
        
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true);
    }
    
    /**
     * Advanced preprocessing specifically for medical handwriting
     * Optimized for doctor's prescription text recognition
     */
    private Mat preprocessMedicalHandwriting(Mat originalMat) {
        try {
            // * Convert to grayscale for better text recognition
            Mat grayMat = new Mat();
            if (originalMat.channels() == 3) {
                Imgproc.cvtColor(originalMat, grayMat, Imgproc.COLOR_BGR2GRAY);
            } else {
                grayMat = originalMat.clone();
            }
            
            // * Apply Gaussian blur to reduce noise while preserving text
            Mat blurredMat = new Mat();
            Imgproc.GaussianBlur(grayMat, blurredMat, new Size(3, 3), 0);
            
            // * Enhanced contrast for medical handwriting (higher than normal)
            Mat contrastMat = new Mat();
            double alpha = 2.5; // * Higher contrast for handwriting
            int beta = 30;      // * Brightness adjustment
            blurredMat.convertTo(contrastMat, -1, alpha, beta);
            
            // * Apply adaptive threshold for better text separation
            Mat threshMat = new Mat();
            Imgproc.adaptiveThreshold(contrastMat, threshMat, 255, 
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, 11, 2);
            
            // * Morphological operations for character enhancement
            Mat morphMat = new Mat();
            Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, new Size(2, 2));
            Imgproc.morphologyEx(threshMat, morphMat, Imgproc.MORPH_CLOSE, kernel);
            
            // * Character edge enhancement for better recognition
            Mat edgesMat = new Mat();
            Imgproc.Canny(morphMat, edgesMat, 50, 150);
            
            // * Combine edges with threshold for optimal text
            Mat finalMat = new Mat();
            Core.add(morphMat, edgesMat, finalMat);
            
            // * Cleanup intermediate matrices
            grayMat.release();
            blurredMat.release();
            contrastMat.release();
            threshMat.release();
            morphMat.release();
            edgesMat.release();
            kernel.release();
            
            Log.d(TAG, "Medical handwriting preprocessing completed");
            return finalMat;
            
        } catch (Exception e) {
            Log.e(TAG, "Error in medical handwriting preprocessing", e);
            return originalMat.clone();
        }
    }
    
    /**
     * Apply medical-specific color correction
     * Optimized for prescription paper and ink colors
     */
    public Bitmap applyMedicalColorCorrection(Bitmap bitmap) {
        try {
            Bitmap correctedBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, true);
            Canvas canvas = new Canvas(correctedBitmap);
            Paint paint = new Paint();
            
            // * Medical prescription color correction matrix
            ColorMatrix colorMatrix = new ColorMatrix();
            colorMatrix.setSaturation(1.2f); // * Slightly more saturated
            colorMatrix.setScale(1.1f, 1.1f, 1.0f, 1.0f); // * Slightly brighter
            
            ColorMatrixColorFilter filter = new ColorMatrixColorFilter(colorMatrix);
            paint.setColorFilter(filter);
            
            canvas.drawBitmap(bitmap, 0, 0, paint);
            
            Log.d(TAG, "Medical color correction applied");
            return correctedBitmap;
            
        } catch (Exception e) {
            Log.e(TAG, "Error in medical color correction", e);
            return bitmap;
        }
    }
    
    /**
     * Quality assessment for medical text
     * Returns quality score (0-100) for OCR confidence
     */
    public int assessMedicalTextQuality(Bitmap bitmap) {
        try {
            Mat mat = new Mat();
            Utils.bitmapToMat(bitmap, mat);
            
            // * Convert to grayscale for analysis
            Mat grayMat = new Mat();
            if (mat.channels() == 3) {
                Imgproc.cvtColor(mat, grayMat, Imgproc.COLOR_BGR2GRAY);
            } else {
                grayMat = mat.clone();
            }
            
            // * Calculate image sharpness (Laplacian variance)
            Mat laplacianMat = new Mat();
            Imgproc.Laplacian(grayMat, laplacianMat, CvType.CV_64F);
            MatOfDouble mean = new MatOfDouble();
            MatOfDouble stddev = new MatOfDouble();
            Core.meanStdDev(laplacianMat, mean, stddev);
            
            double sharpness = stddev.get(0, 0)[0];
            
            // * Calculate contrast
            MatOfDouble contrastMean = new MatOfDouble();
            MatOfDouble contrastStd = new MatOfDouble();
            Core.meanStdDev(grayMat, contrastMean, contrastStd);
            double contrast = contrastStd.get(0, 0)[0];
            
            // * Calculate quality score (0-100)
            int qualityScore = (int) Math.min(100, (sharpness * 2 + contrast / 2));
            
            Log.d(TAG, "Medical text quality assessment: " + qualityScore + 
                       " (sharpness: " + sharpness + ", contrast: " + contrast + ")");
            
            // * Cleanup
            mat.release();
            grayMat.release();
            laplacianMat.release();
            
            return qualityScore;
            
        } catch (Exception e) {
            Log.e(TAG, "Error in quality assessment", e);
            return 50; // * Default medium quality
        }
    }
}
