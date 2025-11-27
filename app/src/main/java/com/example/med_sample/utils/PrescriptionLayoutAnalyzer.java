package com.example.med_sample.utils;

import android.graphics.Bitmap;
import org.opencv.core.Rect;
import android.util.Log;

import org.opencv.android.Utils;
import org.opencv.core.Mat;
import org.opencv.core.Point;
import org.opencv.core.Scalar;
import org.opencv.imgproc.Imgproc;

/**
 * * PRESCRIPTION LAYOUT ANALYZER
 * ! Identifies different sections of prescription documents
 * ? Analyzes text density to detect headers, medication lists, and signatures
 */
public class PrescriptionLayoutAnalyzer {
    
    private static final String TAG = "PrescriptionLayoutAnalyzer";
    
    public static class PrescriptionLayout {
        public Rect headerRegion;
        public Rect patientInfoRegion;
        public Rect medicationListRegion;
        public Rect signatureRegion;
        
        public PrescriptionLayout() {
            headerRegion = new Rect();
            patientInfoRegion = new Rect();
            medicationListRegion = new Rect();
            signatureRegion = new Rect();
        }
        
        @Override
        public String toString() {
            return "PrescriptionLayout{" +
                    "header=" + headerRegion.toString() +
                    ", patient=" + patientInfoRegion.toString() +
                    ", medications=" + medicationListRegion.toString() +
                    ", signature=" + signatureRegion.toString() +
                    '}';
        }
    }
    
    /**
     * * Analyze prescription layout and identify sections
     * ! Uses text density analysis to identify different regions
     */
    public PrescriptionLayout analyzePrescriptionLayout(Bitmap prescription) {
        Log.d(TAG, "=== ANALYZING PRESCRIPTION LAYOUT ===");
        
        if (prescription == null) {
            Log.e(TAG, "Prescription bitmap is null");
            return new PrescriptionLayout();
        }
        
        try {
            // Convert to OpenCV Mat
            Mat src = new Mat();
            Utils.bitmapToMat(prescription, src);
            
            // Convert to grayscale
            Mat gray = new Mat();
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY);
            
            // Apply threshold to create binary image
            Mat binary = new Mat();
            Imgproc.threshold(gray, binary, 0, 255, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU);
            
            // Analyze text density in different regions
            PrescriptionLayout layout = analyzeTextDensity(binary, prescription.getWidth(), prescription.getHeight());
            
            Log.d(TAG, "Layout analysis completed: " + layout.toString());
            return layout;
            
        } catch (Exception e) {
            Log.e(TAG, "Error analyzing prescription layout", e);
            return new PrescriptionLayout();
        }
    }
    
    /**
     * * Extract medication list region only
     * ! Crops to the main prescription area for focused OCR
     */
    public Bitmap extractMedicationListRegion(Bitmap prescription) {
        Log.d(TAG, "=== EXTRACTING MEDICATION LIST REGION ===");
        
        PrescriptionLayout layout = analyzePrescriptionLayout(prescription);
        
        if (layout.medicationListRegion.width > 0 && layout.medicationListRegion.height > 0) {
            // Crop to medication list region
            Bitmap medicationRegion = Bitmap.createBitmap(
                prescription,
                layout.medicationListRegion.x,
                layout.medicationListRegion.y,
                layout.medicationListRegion.width,
                layout.medicationListRegion.height
            );
            
            Log.d(TAG, "Medication region extracted: " + layout.medicationListRegion.toString());
            return medicationRegion;
        } else {
            Log.w(TAG, "No medication region found, returning full image");
            return prescription;
        }
    }
    
    /**
     * * Analyze text density to identify different sections
     * ! Medication list typically has highest text density
     */
    private PrescriptionLayout analyzeTextDensity(Mat binary, int width, int height) {
        PrescriptionLayout layout = new PrescriptionLayout();
        
        // Divide image into regions for analysis
        int regionHeight = height / 4; // Divide into 4 horizontal regions
        
        // Region 1: Header (top 25%)
        layout.headerRegion = new Rect(0, 0, width, regionHeight);
        double headerDensity = calculateTextDensity(binary, layout.headerRegion);
        
        // Region 2: Patient Info (25-50%)
        layout.patientInfoRegion = new Rect(0, regionHeight, width, regionHeight);
        double patientDensity = calculateTextDensity(binary, layout.patientInfoRegion);
        
        // Region 3: Medication List (50-75%) - Most likely to contain medications
        layout.medicationListRegion = new Rect(0, regionHeight * 2, width, regionHeight);
        double medicationDensity = calculateTextDensity(binary, layout.medicationListRegion);
        
        // Region 4: Signature (bottom 25%)
        layout.signatureRegion = new Rect(0, regionHeight * 3, width, regionHeight);
        double signatureDensity = calculateTextDensity(binary, layout.signatureRegion);
        
        Log.d(TAG, "Text densities - Header: " + String.format("%.2f", headerDensity) +
                   ", Patient: " + String.format("%.2f", patientDensity) +
                   ", Medications: " + String.format("%.2f", medicationDensity) +
                   ", Signature: " + String.format("%.2f", signatureDensity));
        
        // Adjust regions based on text density
        adjustRegionsBasedOnDensity(layout, headerDensity, patientDensity, medicationDensity, signatureDensity);
        
        return layout;
    }
    
    /**
     * * Calculate text density in a region
     * ! Higher density indicates more text content
     */
    private double calculateTextDensity(Mat binary, Rect region) {
        try {
            // Extract the region
            Mat roi = new Mat(binary, new org.opencv.core.Rect(region.x, region.y, region.width, region.height));
            
            // Count white pixels (text pixels in binary image)
            int totalPixels = roi.rows() * roi.cols();
            int whitePixels = 0;
            
            for (int y = 0; y < roi.rows(); y++) {
                for (int x = 0; x < roi.cols(); x++) {
                    double[] pixel = roi.get(y, x);
                    if (pixel[0] > 128) { // White pixel
                        whitePixels++;
                    }
                }
            }
            
            return (double) whitePixels / totalPixels;
            
        } catch (Exception e) {
            Log.e(TAG, "Error calculating text density", e);
            return 0.0;
        }
    }
    
    /**
     * * Adjust regions based on text density analysis
     * ! Optimizes region boundaries for better medication extraction
     */
    private void adjustRegionsBasedOnDensity(PrescriptionLayout layout, double headerDensity, 
                                           double patientDensity, double medicationDensity, double signatureDensity) {
        
        // Find the region with highest density (likely medication list)
        double maxDensity = Math.max(Math.max(headerDensity, patientDensity), 
                                    Math.max(medicationDensity, signatureDensity));
        
        // If medication region has highest density, expand it
        if (medicationDensity == maxDensity && medicationDensity > 0.05) {
            Log.d(TAG, "Medication region has highest density, expanding boundaries");
            
            // Expand medication region to include adjacent regions if they have reasonable density
            if (patientDensity > 0.03) {
                // Extend upward to include patient info
                layout.medicationListRegion.y = layout.patientInfoRegion.y;
                layout.medicationListRegion.height += layout.patientInfoRegion.height;
            }
            
            if (signatureDensity > 0.03) {
                // Extend downward to include signature area
                layout.medicationListRegion.height += layout.signatureRegion.height;
            }
        }
        
        // If no clear medication region, use the middle 50% of the document
        if (medicationDensity < 0.05) {
            Log.d(TAG, "No clear medication region found, using middle 50% of document");
            int middleStart = layout.headerRegion.height;
            int middleHeight = layout.patientInfoRegion.height + layout.medicationListRegion.height;
            
            layout.medicationListRegion = new Rect(0, middleStart, layout.medicationListRegion.width, middleHeight);
        }
        
        Log.d(TAG, "Adjusted medication region: " + layout.medicationListRegion.toString());
    }
}
