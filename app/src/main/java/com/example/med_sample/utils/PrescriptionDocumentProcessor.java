package com.example.med_sample.utils;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import org.opencv.core.Rect;
import android.util.Log;

import org.opencv.android.Utils;
import org.opencv.core.Mat;
import org.opencv.core.MatOfPoint;
import org.opencv.core.Point;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

/**
 * * PRESCRIPTION DOCUMENT PROCESSOR
 * ! Preprocesses full prescription images for better OCR accuracy
 * ? Handles document deskewing, border removal, and enhancement
 */
public class PrescriptionDocumentProcessor {
    
    private static final String TAG = "PrescriptionDocumentProcessor";
    
    /**
     * * Preprocess full prescription document
     * ! Main entry point for document preprocessing
     */
    public Bitmap preprocessPrescriptionDocument(Bitmap original) {
        Log.d(TAG, "=== STARTING PRESCRIPTION DOCUMENT PREPROCESSING ===");
        
        if (original == null) {
            Log.e(TAG, "Original bitmap is null");
            return null;
        }
        
        try {
            // 1. Deskew the image
            Bitmap deskewed = deskewDocument(original);
            Log.d(TAG, "Document deskewing completed");
            
            // 2. Remove borders and crop to content
            Bitmap cropped = cropToContent(deskewed);
            Log.d(TAG, "Content cropping completed");
            
            // 3. Enhance contrast for handwriting
            Bitmap enhanced = enhanceForHandwriting(cropped);
            Log.d(TAG, "Handwriting enhancement completed");
            
            // 4. Remove noise and watermarks
            Bitmap cleaned = removeNoise(enhanced);
            Log.d(TAG, "Noise removal completed");
            
            Log.d(TAG, "=== PRESCRIPTION DOCUMENT PREPROCESSING COMPLETED ===");
            return cleaned;
            
        } catch (Exception e) {
            Log.e(TAG, "Error preprocessing prescription document", e);
            return original; // Return original if preprocessing fails
        }
    }
    
    /**
     * * Detect and correct document skew
     * ! Uses OpenCV to detect document angle and rotate
     */
    private Bitmap deskewDocument(Bitmap bitmap) {
        try {
            // Convert to OpenCV Mat
            Mat src = new Mat();
            Utils.bitmapToMat(bitmap, src);
            
            // Convert to grayscale
            Mat gray = new Mat();
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY);
            
            // Apply Gaussian blur to reduce noise
            Mat blurred = new Mat();
            Imgproc.GaussianBlur(gray, blurred, new Size(5, 5), 0);
            
            // Apply Canny edge detection
            Mat edges = new Mat();
            Imgproc.Canny(blurred, edges, 50, 150);
            
            // Detect lines using Hough transform
            Mat lines = new Mat();
            Imgproc.HoughLinesP(edges, lines, 1, Math.PI / 180, 100, 50, 10);
            
            // Calculate average angle of horizontal lines
            double totalAngle = 0;
            int lineCount = 0;
            
            for (int i = 0; i < lines.rows(); i++) {
                double[] line = lines.get(i, 0);
                double x1 = line[0], y1 = line[1], x2 = line[2], y2 = line[3];
                
                // Calculate angle
                double angle = Math.atan2(y2 - y1, x2 - x1) * 180 / Math.PI;
                
                // Only consider near-horizontal lines (within ±30 degrees)
                if (Math.abs(angle) < 30) {
                    totalAngle += angle;
                    lineCount++;
                }
            }
            
            // Calculate average angle
            double avgAngle = lineCount > 0 ? totalAngle / lineCount : 0;
            
            // Rotate image to correct skew
            if (Math.abs(avgAngle) > 0.5) { // Only rotate if angle is significant
                Log.d(TAG, "Correcting document skew: " + String.format("%.2f", avgAngle) + " degrees");
                
                Mat rotated = new Mat();
                Point center = new Point(src.cols() / 2.0, src.rows() / 2.0);
                Mat rotationMatrix = Imgproc.getRotationMatrix2D(center, -avgAngle, 1.0);
                Imgproc.warpAffine(src, rotated, rotationMatrix, src.size());
                
                // Convert back to Bitmap
                Bitmap result = Bitmap.createBitmap(rotated.cols(), rotated.rows(), Bitmap.Config.ARGB_8888);
                Utils.matToBitmap(rotated, result);
                
                return result;
            }
            
            return bitmap; // No rotation needed
            
        } catch (Exception e) {
            Log.e(TAG, "Error deskewing document", e);
            return bitmap; // Return original if deskewing fails
        }
    }
    
    /**
     * * Crop to main content area (remove borders)
     * ! Detects prescription form borders and crops to inner content
     */
    private Bitmap cropToContent(Bitmap bitmap) {
        try {
            // Convert to OpenCV Mat
            Mat src = new Mat();
            Utils.bitmapToMat(bitmap, src);
            
            // Convert to grayscale
            Mat gray = new Mat();
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY);
            
            // Apply threshold to create binary image
            Mat binary = new Mat();
            Imgproc.threshold(gray, binary, 0, 255, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU);
            
            // Find contours
            java.util.List<MatOfPoint> contours = new java.util.ArrayList<>();
            Mat hierarchy = new Mat();
            Imgproc.findContours(binary, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE);
            
            // Find the largest contour (likely the document border)
            double maxArea = 0;
            Rect bestRect = new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight());
            
            for (MatOfPoint contour : contours) {
                double area = Imgproc.contourArea(contour);
                
                if (area > maxArea && area > bitmap.getWidth() * bitmap.getHeight() * 0.1) {
                    maxArea = area;
                    Rect rect = Imgproc.boundingRect(contour);
                    
                    // Ensure the rect is reasonable (not too small or too large)
                    if (rect.width > bitmap.getWidth() * 0.3 && rect.height > bitmap.getHeight() * 0.3) {
                        bestRect = rect;
                    }
                }
            }
            
            // Add some padding to the crop area
            int padding = 20;
            int left = Math.max(0, bestRect.x - padding);
            int top = Math.max(0, bestRect.y - padding);
            int right = Math.min(bitmap.getWidth(), bestRect.x + bestRect.width + padding);
            int bottom = Math.min(bitmap.getHeight(), bestRect.y + bestRect.height + padding);
            
            // Crop the bitmap
            Bitmap cropped = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top);
            Log.d(TAG, "Cropped to content area: " + (right - left) + "x" + (bottom - top));
            
            return cropped;
            
        } catch (Exception e) {
            Log.e(TAG, "Error cropping to content", e);
            return bitmap; // Return original if cropping fails
        }
    }
    
    /**
     * * Enhance contrast for handwriting
     * ! Improves visibility of handwritten text
     */
    private Bitmap enhanceForHandwriting(Bitmap bitmap) {
        try {
            // Create a copy to work with
            Bitmap enhanced = bitmap.copy(Bitmap.Config.ARGB_8888, true);
            
            // Apply contrast enhancement
            ColorMatrix colorMatrix = new ColorMatrix();
            colorMatrix.setSaturation(0); // Convert to grayscale
            colorMatrix.setScale(1.2f, 1.2f, 1.2f, 1.0f); // Increase contrast
            
            Paint paint = new Paint();
            paint.setColorFilter(new ColorMatrixColorFilter(colorMatrix));
            
            Canvas canvas = new Canvas(enhanced);
            canvas.drawBitmap(enhanced, 0, 0, paint);
            
            Log.d(TAG, "Handwriting enhancement applied");
            return enhanced;
            
        } catch (Exception e) {
            Log.e(TAG, "Error enhancing for handwriting", e);
            return bitmap; // Return original if enhancement fails
        }
    }
    
    /**
     * * Remove noise and watermarks
     * ! Cleans up background patterns and artifacts
     */
    private Bitmap removeNoise(Bitmap bitmap) {
        try {
            // Convert to OpenCV Mat
            Mat src = new Mat();
            Utils.bitmapToMat(bitmap, src);
            
            // Convert to grayscale
            Mat gray = new Mat();
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY);
            
            // Apply morphological operations to remove noise
            Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, new Size(2, 2));
            
            // Opening (erosion followed by dilation) to remove small noise
            Mat opened = new Mat();
            Imgproc.morphologyEx(gray, opened, Imgproc.MORPH_OPEN, kernel);
            
            // Closing (dilation followed by erosion) to fill small gaps
            Mat closed = new Mat();
            Imgproc.morphologyEx(opened, closed, Imgproc.MORPH_CLOSE, kernel);
            
            // Apply bilateral filter to reduce noise while preserving edges
            Mat filtered = new Mat();
            Imgproc.bilateralFilter(closed, filtered, 9, 75, 75);
            
            // Convert back to Bitmap
            Bitmap result = Bitmap.createBitmap(filtered.cols(), filtered.rows(), Bitmap.Config.ARGB_8888);
            Utils.matToBitmap(filtered, result);
            
            Log.d(TAG, "Noise removal completed");
            return result;
            
        } catch (Exception e) {
            Log.e(TAG, "Error removing noise", e);
            return bitmap; // Return original if noise removal fails
        }
    }
}
