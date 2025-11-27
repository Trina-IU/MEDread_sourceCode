package com.example.med_sample.utils;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.util.Log;

import org.opencv.android.Utils;
import org.opencv.core.Mat;
import org.opencv.core.MatOfPoint;
import org.opencv.core.Point;
import org.opencv.core.Rect2d;
import org.opencv.imgproc.Imgproc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * OpenCV contour detection for prescription text
 * Finds individual characters and words using findContours with size-based classification
 */
public class PrescriptionContourDetector {
    private static final String TAG = "PrescriptionContourDetector";
    
    // * Contour filtering parameters
    private static final int MIN_CONTOUR_AREA = 50; // Minimum area for valid contours
    private static final int MAX_CONTOUR_AREA = 10000; // Maximum area to avoid large regions
    private static final int MIN_CONTOUR_WIDTH = 10; // Minimum width for text contours
    private static final int MIN_CONTOUR_HEIGHT = 10; // Minimum height for text contours
    
    // * Line detection parameters
    private static final int LINE_THRESHOLD = 20; // Y-coordinate difference for same line
    
    /**
     * * Detect contours in the preprocessed image
     * @param processedBitmap Preprocessed binary image
     * @return List of CharacterBoundingBox objects with detected contours
     */
    public List<CharacterBoundingBox> detectContours(Bitmap processedBitmap) {
        if (processedBitmap == null) {
            Log.e(TAG, "Processed bitmap is null");
            return new ArrayList<>();
        }
        
        long startTime = System.currentTimeMillis();
        Log.d(TAG, "Starting contour detection on " + processedBitmap.getWidth() + "x" + processedBitmap.getHeight() + " image");
        
        try {
            // * Convert bitmap to OpenCV Mat
            Mat imageMat = new Mat();
            Utils.bitmapToMat(processedBitmap, imageMat);
            
            // * Find contours
            List<MatOfPoint> contours = new ArrayList<>();
            Mat hierarchy = new Mat();
            Imgproc.findContours(imageMat, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE);
            
            Log.d(TAG, "Found " + contours.size() + " contours");
            
            // * Filter and classify contours
            List<CharacterBoundingBox> boundingBoxes = filterAndClassifyContours(contours, processedBitmap);
            
            // * Sort contours by position (top-to-bottom, left-to-right)
            sortContoursByPosition(boundingBoxes);
            
            // * Assign line numbers for grouping
            assignLineNumbers(boundingBoxes);
            
            // * Cleanup
            imageMat.release();
            hierarchy.release();
            for (MatOfPoint contour : contours) {
                contour.release();
            }
            
            long endTime = System.currentTimeMillis();
            Log.d(TAG, "Contour detection complete in " + (endTime - startTime) + "ms, found " + boundingBoxes.size() + " valid contours");
            
            return boundingBoxes;
            
        } catch (Exception e) {
            Log.e(TAG, "Error in contour detection", e);
            return new ArrayList<>();
        }
    }
    
    /**
     * * Filter contours by size and classify them
     */
    private List<CharacterBoundingBox> filterAndClassifyContours(List<MatOfPoint> contours, Bitmap sourceBitmap) {
        List<CharacterBoundingBox> boundingBoxes = new ArrayList<>();
        
        for (int i = 0; i < contours.size(); i++) {
            MatOfPoint contour = contours.get(i);
            
            // * Calculate bounding rectangle
            org.opencv.core.Rect rect = Imgproc.boundingRect(contour);
            int area = rect.width * rect.height;
            int width = rect.width;
            int height = rect.height;
            
            // * Filter by size
            if (area < MIN_CONTOUR_AREA || area > MAX_CONTOUR_AREA ||
                width < MIN_CONTOUR_WIDTH || height < MIN_CONTOUR_HEIGHT) {
                continue; // Skip this contour
            }
            
            // * Classify contour type based on dimensions
            ContourType type = ContourType.fromDimensions(width, height, area);
            if (!type.shouldProcess()) {
                continue; // Skip noise
            }
            
            // * Create bounding box (convert OpenCV Rect to Android Rect)
            android.graphics.Rect boundingRect = new android.graphics.Rect(rect.x, rect.y, rect.x + rect.width, rect.y + rect.height);
            
            // * Crop the character/word from the source bitmap
            Bitmap croppedBitmap = cropBitmap(sourceBitmap, boundingRect);
            if (croppedBitmap == null) {
                continue; // Skip if cropping failed
            }
            
            // * Create CharacterBoundingBox
            CharacterBoundingBox boundingBox = new CharacterBoundingBox(boundingRect, croppedBitmap, type);
            boundingBoxes.add(boundingBox);
            
            Log.d(TAG, "Contour " + i + ": " + type.getDescription() + " at (" + 
                boundingRect.left + "," + boundingRect.top + ") size " + 
                boundingRect.width() + "x" + boundingRect.height());
        }
        
        return boundingBoxes;
    }
    
    /**
     * * Crop a region from the bitmap
     */
    private Bitmap cropBitmap(Bitmap sourceBitmap, Rect rect) {
        try {
            // * Ensure rect is within bitmap bounds
            int left = Math.max(0, rect.left);
            int top = Math.max(0, rect.top);
            int right = Math.min(sourceBitmap.getWidth(), rect.right);
            int bottom = Math.min(sourceBitmap.getHeight(), rect.bottom);
            
            if (left >= right || top >= bottom) {
                Log.w(TAG, "Invalid crop rectangle: " + rect);
                return null;
            }
            
            return Bitmap.createBitmap(sourceBitmap, left, top, right - left, bottom - top);
            
        } catch (Exception e) {
            Log.e(TAG, "Error cropping bitmap", e);
            return null;
        }
    }
    
    /**
     * * Sort contours by position (top-to-bottom, left-to-right)
     */
    private void sortContoursByPosition(List<CharacterBoundingBox> boundingBoxes) {
        Collections.sort(boundingBoxes, new Comparator<CharacterBoundingBox>() {
            @Override
            public int compare(CharacterBoundingBox a, CharacterBoundingBox b) {
                // * First sort by Y coordinate (top to bottom)
                int yCompare = Integer.compare(a.y, b.y);
                if (yCompare != 0) {
                    return yCompare;
                }
                // * Then sort by X coordinate (left to right)
                return Integer.compare(a.x, b.x);
            }
        });
        
        Log.d(TAG, "Sorted " + boundingBoxes.size() + " contours by position");
    }
    
    /**
     * * Assign line numbers to contours for grouping
     */
    private void assignLineNumbers(List<CharacterBoundingBox> boundingBoxes) {
        if (boundingBoxes.isEmpty()) {
            return;
        }
        
        int currentLine = 0;
        int lastY = boundingBoxes.get(0).getCenterY();
        
        for (CharacterBoundingBox box : boundingBoxes) {
            int currentY = box.getCenterY();
            
            // * If Y difference is significant, start a new line
            if (Math.abs(currentY - lastY) > LINE_THRESHOLD) {
                currentLine++;
                lastY = currentY;
            }
            
            box.lineNumber = currentLine;
        }
        
        Log.d(TAG, "Assigned line numbers, found " + (currentLine + 1) + " lines");
    }
    
    /**
     * * Get contour detection statistics
     */
    public String getDetectionStats(List<CharacterBoundingBox> boundingBoxes) {
        if (boundingBoxes.isEmpty()) {
            return "No contours detected";
        }
        
        int characterCount = 0, wordCount = 0, phraseCount = 0, noiseCount = 0;
        for (CharacterBoundingBox box : boundingBoxes) {
            switch (box.type) {
                case CHARACTER:
                    characterCount++;
                    break;
                case WORD:
                    wordCount++;
                    break;
                case PHRASE:
                    phraseCount++;
                    break;
                case NOISE:
                    noiseCount++;
                    break;
            }
        }
        
        return String.format("Contours: %d total (%d chars, %d words, %d phrases, %d noise)", 
            boundingBoxes.size(), characterCount, wordCount, phraseCount, noiseCount);
    }
}
