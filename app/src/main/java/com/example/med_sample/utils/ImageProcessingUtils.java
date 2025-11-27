package com.example.med_sample.utils;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.graphics.Rect;

import org.opencv.android.OpenCVLoader;
import org.opencv.android.Utils;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.core.Core;
import org.opencv.imgproc.Imgproc;
import org.opencv.imgproc.CLAHE;

import java.io.IOException;

/**
 * Utility class for performing advanced image processing operations to optimize images for OCR.
 * This class uses OpenCV for high-performance image manipulation.
 */
public class ImageProcessingUtils {

    private static final String TAG = "ImageProcessingUtils";
    // Define an optimal dimension for OCR processing. Larger images are scaled down to this size.
    private static final int MAX_IMAGE_DIMENSION = 1280;

    // Statically load the OpenCV library when the class is initialized.
    static {
        if (!OpenCVLoader.initDebug()) {
            Log.e(TAG, "Unable to load OpenCV. Image processing will not work.");
        } else {
            Log.d(TAG, "OpenCV loaded successfully.");
        }
    }

    /**
     * The main entry point for preprocessing an image for OCR.
     * This method runs a full pipeline: Orientation Correction -> Scaling -> Grayscale -> Noise Reduction -> Binarization.
     *
     * @param originalBitmap The bitmap captured or selected by the user.
     * @param imagePath      The absolute file path of the image, required for EXIF orientation correction.
     * @return A processed bitmap optimized for text recognition, or the original bitmap if processing fails.
     */
    public Bitmap preprocessImageForOcr(Bitmap originalBitmap, String imagePath) {
        if (originalBitmap == null) {
            Log.e(TAG, "Input bitmap is null. Cannot preprocess.");
            return null;
        }

        long startTime = System.currentTimeMillis();
        Log.d(TAG, "Starting full OCR preprocessing pipeline...");

        // --- Stage 1: Correct Orientation based on EXIF data ---
        Bitmap correctedBitmap = correctOrientation(originalBitmap, imagePath);

        // --- Stage 2: Scale the image to an optimal size ---
        Bitmap scaledBitmap = scaleBitmap(correctedBitmap);

        // --- Stage 3: Convert to OpenCV Mat for advanced processing ---
        Mat imageMat = new Mat();
        Utils.bitmapToMat(scaledBitmap, imageMat);

        // --- Stage 4: Convert to Grayscale ---
        // Text recognition works best on grayscale images as color information is not needed.
        Imgproc.cvtColor(imageMat, imageMat, Imgproc.COLOR_BGR2GRAY);

        // --- Stage 5: Apply Gaussian Blur for Noise Reduction ---
        // This smooths the image and removes random pixel noise from the camera sensor.
        Imgproc.GaussianBlur(imageMat, imageMat, new Size(5, 5), 0);

        // --- Stage 6: Apply Adaptive Thresholding (Binarization) ---
        // This is the most critical step. It converts the image to pure black and white.
        // Unlike simple thresholding, adaptive thresholding works well with uneven lighting and shadows.
        Imgproc.adaptiveThreshold(imageMat, imageMat, 255,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY, 11, 4); // Block size 11, Constant 4

        // --- Final Stage: Convert the processed Mat back to a Bitmap ---
        Bitmap processedBitmap = Bitmap.createBitmap(imageMat.cols(), imageMat.rows(), Bitmap.Config.ARGB_8888);
        Utils.matToBitmap(imageMat, processedBitmap);

        // Clean up memory by releasing the Mat and recycling intermediate bitmaps.
        imageMat.release();
        if (scaledBitmap != correctedBitmap) {
            scaledBitmap.recycle();
        }
        if (correctedBitmap != originalBitmap) {
            correctedBitmap.recycle();
        }

        long endTime = System.currentTimeMillis();
        Log.d(TAG, "Image preprocessing complete in " + (endTime - startTime) + "ms.");
        return processedBitmap;
    }

    /**
     * Rotates the bitmap according to the EXIF orientation tag stored in the image file.
     * This is crucial for ensuring the OCR engine sees the text upright.
     *
     * @param bitmap    The source bitmap.
     * @param imagePath The path to the image file.
     * @return The rotated bitmap.
     */
    private Bitmap correctOrientation(Bitmap bitmap, String imagePath) {
        if (imagePath == null) {
            Log.w(TAG, "Image path is null, cannot read EXIF data. Skipping orientation correction.");
            return bitmap;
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
            // Recycle the original if a new one was created to save memory
            if (rotatedBitmap != bitmap) {
                bitmap.recycle();
            }
            Log.d(TAG, "EXIF orientation corrected. Rotation applied.");
            return rotatedBitmap;
        } catch (IOException e) {
            Log.e(TAG, "Error reading EXIF data for orientation", e);
            return bitmap; // Return original if an error occurs
        }
    }

    /**
     * Scales the bitmap down if its dimensions exceed the defined maximum, preserving aspect ratio.
     *
     * @param bitmap The source bitmap.
     * @return The scaled bitmap, or the original if no scaling was needed.
     */
    private Bitmap scaleBitmap(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();

        if (width <= MAX_IMAGE_DIMENSION && height <= MAX_IMAGE_DIMENSION) {
            return bitmap; // No scaling needed
        }

        float aspectRatio = (float) width / (float) height;
        int newWidth, newHeight;

        if (width > height) {
            newWidth = MAX_IMAGE_DIMENSION;
            newHeight = Math.round(newWidth / aspectRatio);
        } else {
            newHeight = MAX_IMAGE_DIMENSION;
            newWidth = Math.round(newHeight * aspectRatio);
        }

        Log.d(TAG, "Scaling image from " + width + "x" + height + " to " + newWidth + "x" + newHeight);
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true);
    }

    /**
     * Helper method to get the real file path from a content URI (typically from the gallery).
     * This is necessary for reading EXIF metadata.
     *
     * @param context The application context.
     * @param contentUri The URI to resolve.
     * @return The absolute file path, or null if it cannot be resolved.
     */
    public static String getFilePathFromUri(Context context, Uri contentUri) {
        String[] projection = {MediaStore.Images.Media.DATA};
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(contentUri, projection, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int columnIndex = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA);
                return cursor.getString(columnIndex);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error getting file path from URI", e);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return null;
    }

    /**
     * Crops the center region of a bitmap and resizes it to 300x300 pixels for CNN model input.
     * This method is optimized for TFLite models that expect 300x300 grayscale input.
     *
     * @param bitmap The source bitmap to crop and resize.
     * @return A 300x300 bitmap cropped from the center of the input, or null if input is invalid.
     */
    public static Bitmap cropAndResizeTo300x300(Bitmap bitmap) {
        if (bitmap == null) {
            Log.e(TAG, "Input bitmap is null. Cannot crop and resize.");
            return null;
        }

        try {
            // Calculate center crop coordinates
            int centerX = bitmap.getWidth() / 2;
            int centerY = bitmap.getHeight() / 2;
            int cropSize = Math.min(bitmap.getWidth(), bitmap.getHeight());
            
            // Ensure crop size is valid
            if (cropSize <= 0) {
                Log.e(TAG, "Invalid crop size: " + cropSize);
                return null;
            }
            
            // Crop center region
            int left = Math.max(0, centerX - (cropSize / 2));
            int top = Math.max(0, centerY - (cropSize / 2));
            
            // Ensure crop coordinates are within bitmap bounds
            left = Math.min(left, bitmap.getWidth() - cropSize);
            top = Math.min(top, bitmap.getHeight() - cropSize);
            
            Bitmap croppedBitmap = Bitmap.createBitmap(bitmap, left, top, cropSize, cropSize);
            
            // Resize to 300x300
            Bitmap resized = Bitmap.createScaledBitmap(croppedBitmap, 300, 300, true);
            
            // Recycle intermediate bitmap to prevent memory leaks
            if (croppedBitmap != bitmap) {
                croppedBitmap.recycle();
            }
            
            Log.d(TAG, "Successfully cropped and resized image to 300x300");
            return resized;
            
        } catch (Exception e) {
            Log.e(TAG, "Error cropping and resizing bitmap to 300x300", e);
            return null;
        }
    }

    /**
     * Crop using the on-screen overlay view bounds relative to the preview view, then resize.
     * This makes the processed region match exactly what the user sees inside the overlay.
     *
     * @param sourceBitmap The bitmap to crop (already orientation-corrected)
     * @param previewView The PreviewView showing the camera feed
     * @param overlayView The overlay view defining the crop region
     * @param outWidth Output width
     * @param outHeight Output height
     * @return Cropped and resized bitmap, or null on failure
     */
    public static Bitmap cropViewOverlayAndResize(Bitmap sourceBitmap, View previewView, View overlayView, int outWidth, int outHeight) {
        if (sourceBitmap == null || previewView == null || overlayView == null) {
            Log.e(TAG, "cropViewOverlayAndResize: Null arguments");
            return null;
        }

        // Ensure views are laid out
        if (previewView.getWidth() <= 0 || previewView.getHeight() <= 0) {
            Log.e(TAG, "cropViewOverlayAndResize: previewView has invalid size");
            return null;
        }

        // Compute overlay rect in previewView's coordinate space
        int leftInPreview = overlayView.getLeft() - previewView.getLeft();
        int topInPreview = overlayView.getTop() - previewView.getTop();
        int rightInPreview = overlayView.getRight() - previewView.getLeft();
        int bottomInPreview = overlayView.getBottom() - previewView.getTop();

        Rect overlayRectPreview = new Rect(leftInPreview, topInPreview, rightInPreview, bottomInPreview);

        // Map to bitmap coordinates
        float scaleX = sourceBitmap.getWidth() / (float) previewView.getWidth();
        float scaleY = sourceBitmap.getHeight() / (float) previewView.getHeight();

        int cropLeft = Math.max(0, Math.round(overlayRectPreview.left * scaleX));
        int cropTop = Math.max(0, Math.round(overlayRectPreview.top * scaleY));
        int cropRight = Math.min(sourceBitmap.getWidth(), Math.round(overlayRectPreview.right * scaleX));
        int cropBottom = Math.min(sourceBitmap.getHeight(), Math.round(overlayRectPreview.bottom * scaleY));

        int cropWidth = cropRight - cropLeft;
        int cropHeight = cropBottom - cropTop;
        if (cropWidth <= 0 || cropHeight <= 0) {
            Log.e(TAG, "cropViewOverlayAndResize: invalid crop rect after mapping");
            return null;
        }

        try {
            Bitmap cropped = Bitmap.createBitmap(sourceBitmap, cropLeft, cropTop, cropWidth, cropHeight);
            // Debug: optionally persist the cropped image for verification
            try {
                java.io.File f = new java.io.File(previewView.getContext().getCacheDir(), "overlay_cropped.jpg");
                java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
                cropped.compress(Bitmap.CompressFormat.JPEG, 90, fos);
                fos.close();
                Log.d(TAG, "Saved overlay crop to: " + f.getAbsolutePath());
            } catch (Exception ignore) {}
            Bitmap resized = Bitmap.createScaledBitmap(cropped, outWidth, outHeight, true);
            if (cropped != sourceBitmap) cropped.recycle();
            return resized;
        } catch (Exception e) {
            Log.e(TAG, "cropViewOverlayAndResize: error during crop/resize", e);
            return null;
        }
    }

    /**
     * Enhanced preprocessing specifically optimized for handwriting recognition
     * Uses CLAHE, bilateral filtering, and morphological operations for better accuracy
     */
    public static Bitmap enhanceForHandwriting(Bitmap source) {
        if (source == null) {
            Log.e(TAG, "enhanceForHandwriting: source bitmap is null");
            return null;
        }

        try {
            Mat mat = new Mat();
            Utils.bitmapToMat(source, mat);
            
            // 1. Convert to grayscale
            if (mat.channels() > 1) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2GRAY);
            }
            
            // 2. Apply bilateral filter (noise reduction + edge preservation)
            Mat bilateral = new Mat();
            Imgproc.bilateralFilter(mat, bilateral, 9, 75, 75);
            mat = bilateral;
            
            // 3. Increase contrast using CLAHE (Contrast Limited Adaptive Histogram Equalization)
            CLAHE clahe = Imgproc.createCLAHE(3.0, new Size(8, 8));
            clahe.apply(mat, mat);
            
            // 4. Apply adaptive thresholding for better text separation
            Imgproc.adaptiveThreshold(mat, mat, 255,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY, 15, 10);
            
            // 5. Morphological closing to connect broken letters
            Mat kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, new Size(2, 2));
            Imgproc.morphologyEx(mat, mat, Imgproc.MORPH_CLOSE, kernel);
            
            // 6. Sharpen the image for clearer text
            Mat sharpened = new Mat();
            Imgproc.GaussianBlur(mat, sharpened, new Size(0, 0), 3);
            Core.addWeighted(mat, 1.5, sharpened, -0.5, 0, mat);
            
            // Convert back to bitmap
            Bitmap result = Bitmap.createBitmap(mat.cols(), mat.rows(), Bitmap.Config.ARGB_8888);
            Utils.matToBitmap(mat, result);
            
            // Clean up
            mat.release();
            bilateral.release();
            sharpened.release();
            kernel.release();
            // Note: CLAHE doesn't have release() method in OpenCV Java
            
            Log.d(TAG, "enhanceForHandwriting: Successfully processed image");
            return result;
            
        } catch (Exception e) {
            Log.e(TAG, "enhanceForHandwriting: Error processing image", e);
            return source; // Return original if processing fails
        }
    }

    /**
     * Apply bilateral filtering to reduce noise while preserving edges
     */
    public static Bitmap applyBilateralFilter(Bitmap source) {
        if (source == null) return null;
        
        try {
            Mat mat = new Mat();
            Utils.bitmapToMat(source, mat);
            
            if (mat.channels() > 1) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2GRAY);
            }
            
            Mat filtered = new Mat();
            Imgproc.bilateralFilter(mat, filtered, 9, 75, 75);
            
            Bitmap result = Bitmap.createBitmap(filtered.cols(), filtered.rows(), Bitmap.Config.ARGB_8888);
            Utils.matToBitmap(filtered, result);
            
            mat.release();
            filtered.release();
            
            return result;
        } catch (Exception e) {
            Log.e(TAG, "applyBilateralFilter: Error", e);
            return source;
        }
    }

    /**
     * Apply CLAHE (Contrast Limited Adaptive Histogram Equalization) for better contrast
     */
    public static Bitmap applyCLAHE(Bitmap source) {
        if (source == null) return null;
        
        try {
            Mat mat = new Mat();
            Utils.bitmapToMat(source, mat);
            
            if (mat.channels() > 1) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2GRAY);
            }
            
            CLAHE clahe = Imgproc.createCLAHE(3.0, new Size(8, 8));
            clahe.apply(mat, mat);
            
            Bitmap result = Bitmap.createBitmap(mat.cols(), mat.rows(), Bitmap.Config.ARGB_8888);
            Utils.matToBitmap(mat, result);
            
            mat.release();
            // Note: CLAHE doesn't have release() method in OpenCV Java
            
            return result;
        } catch (Exception e) {
            Log.e(TAG, "applyCLAHE: Error", e);
            return source;
        }
    }

    /**
     * Apply image sharpening to make handwriting clearer
     */
    public static Bitmap sharpenImage(Bitmap source) {
        if (source == null) return null;
        
        try {
            Mat mat = new Mat();
            Utils.bitmapToMat(source, mat);
            
            if (mat.channels() > 1) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2GRAY);
            }
            
            Mat sharpened = new Mat();
            Imgproc.GaussianBlur(mat, sharpened, new Size(0, 0), 3);
            Core.addWeighted(mat, 1.5, sharpened, -0.5, 0, mat);
            
            Bitmap result = Bitmap.createBitmap(mat.cols(), mat.rows(), Bitmap.Config.ARGB_8888);
            Utils.matToBitmap(mat, result);
            
            mat.release();
            sharpened.release();
            
            return result;
        } catch (Exception e) {
            Log.e(TAG, "sharpenImage: Error", e);
            return source;
        }
    }

    /**
     * Apply adaptive thresholding for better text separation
     */
    public static Bitmap applyAdaptiveThreshold(Bitmap source) {
        if (source == null) return null;
        
        try {
            Mat mat = new Mat();
            Utils.bitmapToMat(source, mat);
            
            if (mat.channels() > 1) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_BGR2GRAY);
            }
            
            Imgproc.adaptiveThreshold(mat, mat, 255,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY, 15, 10);
            
            Bitmap result = Bitmap.createBitmap(mat.cols(), mat.rows(), Bitmap.Config.ARGB_8888);
            Utils.matToBitmap(mat, result);
            
            mat.release();
            
            return result;
        } catch (Exception e) {
            Log.e(TAG, "applyAdaptiveThreshold: Error", e);
            return source;
        }
    }
}