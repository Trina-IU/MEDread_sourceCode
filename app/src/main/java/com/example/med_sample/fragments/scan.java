package com.example.med_sample.fragments;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.view.WindowManager;
import android.view.Display;
import android.view.MotionEvent;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.MeteringPointFactory;
import androidx.appcompat.app.AlertDialog;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.med_sample.DisplayScanned;
import com.example.med_sample.R;
import com.example.med_sample.utils.DualModelOcrHelper;
import com.example.med_sample.utils.HandwrittenTextProcessor;
import com.example.med_sample.utils.ImageProcessingUtils;
import com.example.med_sample.utils.TextRecognitionHelper;
// ML Kit imports removed for CNN-only mode

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

public class scan extends Fragment {
    private static final String TAG = "scan";
    private static final int MAX_IMAGE_DIMENSION = 1024;
    
    // UI Components
    private PreviewView previewView;
    private Button captureButton;
    private Button uploadButton;
    private TextView ocrResultTextView;
    private TextView ocrModeIndicator;
    private ProgressBar progressBar;
    private ScrollView scrollViewContainer;
    
    // Camera and Image Processing
    private ImageCapture imageCapture;
    private Camera camera;
    private DualModelOcrHelper ocrHelper;
    private HandwrittenTextProcessor handwrittenProcessor;
    private ImageProcessingUtils imageProcessor;
    
    // State Management
    private boolean isProcessing = false;
    private long captureStartTime = 0;
    
    // Activity Result Launchers
    private ActivityResultLauncher<Intent> galleryLauncher;
    private ActivityResultLauncher<Intent> cameraLauncher;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        // Initialize OCR helper (CNN-only mode handled inside helper)
        ocrHelper = new DualModelOcrHelper(requireContext());
        handwrittenProcessor = new HandwrittenTextProcessor(requireContext());
        imageProcessor = new ImageProcessingUtils();
        
        // Setup gallery launcher
        galleryLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == getActivity().RESULT_OK && result.getData() != null) {
                    Uri selectedImageUri = result.getData().getData();
                    if (selectedImageUri != null) {
                        processGalleryImage(selectedImageUri);
                    }
                }
            }
        );
        
        // Setup camera launcher
        cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == getActivity().RESULT_OK && result.getData() != null) {
                    Bundle extras = result.getData().getExtras();
                    if (extras != null) {
                        Bitmap imageBitmap = (Bitmap) extras.get("data");
                        if (imageBitmap != null) {
                            processCapturedImage(imageBitmap);
                        }
                    }
                }
            }
        );
    }

    @Override
    public void onResume() {
        super.onResume();
        // Reset processing state when returning to fragment
        if (isProcessing) {
            Log.d(TAG, "Resetting processing state on resume");
            isProcessing = false;
            updateUIForIdle();
        }
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_scan, container, false);
        
        initializeViews(view);
        setupClickListeners();
        startCamera();
        
        return view;
    }

    private void initializeViews(View view) {
            previewView = view.findViewById(R.id.previewView);
        View cropOverlay = view.findViewById(R.id.cropOverlay);
        captureButton = view.findViewById(R.id.captureButton);
        uploadButton = view.findViewById(R.id.uploadButton);
            ocrResultTextView = view.findViewById(R.id.ocrResultTextView);
        progressBar = view.findViewById(R.id.processingProgressBar);
        scrollViewContainer = view.findViewById(R.id.scrollViewContainer);
        
        // * Initialize OCR mode indicator
        ocrModeIndicator = view.findViewById(R.id.ocrModeIndicator);
        if (ocrModeIndicator != null) {
            ocrModeIndicator.setText("📱 ML Kit Full Text"); // * Show ML Kit mode for full prescriptions
        }
    }

    private void setupClickListeners() {
        captureButton.setOnClickListener(v -> captureImage());
                uploadButton.setOnClickListener(v -> openGallery());
            }

    private void startCamera() {
        ProcessCameraProvider.getInstance(requireContext()).addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = ProcessCameraProvider.getInstance(requireContext()).get();
                bindCameraUseCases(cameraProvider);
        } catch (Exception e) {
                Log.e(TAG, "Failed to start camera", e);
            }
        }, ContextCompat.getMainExecutor(requireContext()));
    }

    private void bindCameraUseCases(ProcessCameraProvider cameraProvider) {
        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        imageCapture = new ImageCapture.Builder()
            .setTargetRotation(requireActivity().getWindowManager().getDefaultDisplay().getRotation())
            .build();

        // * Disable real-time OCR analyzer - CNN processing only on capture
        ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
            .setTargetRotation(requireActivity().getWindowManager().getDefaultDisplay().getRotation())
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build();

        // * Disabled real-time ML Kit OCR - using CNN-only processing on capture
        imageAnalysis.setAnalyzer(ContextCompat.getMainExecutor(requireContext()), image -> {
            // * No real-time processing - CNN only works on captured 28x28 images
            image.close();
        });

        CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;

        try {
            cameraProvider.unbindAll();
            camera = cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture, imageAnalysis);
        } catch (Exception e) {
            Log.e(TAG, "Failed to bind camera use cases", e);
        }
    }

    private void captureImage() {
        if (imageCapture == null) {
            Toast.makeText(requireContext(), "Camera not ready", Toast.LENGTH_SHORT).show();
            return;
        }

        if (isProcessing) {
            Toast.makeText(requireContext(), "Please wait for current processing to complete", Toast.LENGTH_SHORT).show();
            return;
        }

        captureStartTime = System.currentTimeMillis();
        isProcessing = true;
        updateUIForProcessing();

        try {
            // Create a temporary file for the captured image (like the old code)
            File photoFile = new File(requireContext().getExternalCacheDir(),
                    "capture_" + System.currentTimeMillis() + ".jpg");

            if (!photoFile.getParentFile().exists()) {
                if (!photoFile.getParentFile().mkdirs()) {
                throw new IOException("Failed to create directory");
                }
            }

            ImageCapture.OutputFileOptions outputOptions =
                new ImageCapture.OutputFileOptions.Builder(photoFile).build();

            imageCapture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(requireContext()),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                        try {
                            // Load the captured image from file (like the old code)
                            BitmapFactory.Options options = new BitmapFactory.Options();
                            options.inSampleSize = 2; // Reduce image size to save memory
                            Bitmap bitmap = BitmapFactory.decodeFile(photoFile.getAbsolutePath(), options);
                            
                            if (bitmap != null) {
                                processCapturedImage(bitmap);
            } else {
                                throw new IllegalStateException("Failed to decode captured image");
            }
        } catch (Exception e) {
                            Log.e(TAG, "Error processing captured image", e);
                    if (isAdded() && getActivity() != null) {
                                getActivity().runOnUiThread(() -> {
                                    Toast.makeText(requireContext(), "Failed to process image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                                    isProcessing = false;
                                    updateUIForIdle();
                                });
                            }
                    }
                }
                
                @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        Log.e(TAG, "Photo capture failed", exception);
                        if (isAdded() && getActivity() != null) {
                            getActivity().runOnUiThread(() -> {
                                Toast.makeText(requireContext(), "Failed to capture photo: " + exception.getMessage(), Toast.LENGTH_SHORT).show();
                                isProcessing = false;
                                updateUIForIdle();
                            });
                        }
                    }
                }
            );
        } catch (Exception e) {
            Log.e(TAG, "Error taking photo", e);
            isProcessing = false;
            updateUIForIdle();
            Toast.makeText(requireContext(), "Failed to capture photo: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void openGallery() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        galleryLauncher.launch(intent);
    }

    private void processGalleryImage(Uri imageUri) {
        try {
            Bitmap bitmap = MediaStore.Images.Media.getBitmap(requireContext().getContentResolver(), imageUri);
            if (bitmap != null) {
                // * Apply same 28x28 processing to gallery images for consistency
                Log.d(TAG, "Processing gallery image with 28x28 crop and resize...");
                processCapturedImage(bitmap);
            }
        } catch (IOException e) {
            Log.e(TAG, "Failed to load image from gallery", e);
            Toast.makeText(requireContext(), "Failed to load image", Toast.LENGTH_SHORT).show();
        }
    }

    private void processCapturedImage(Bitmap bitmap) {
        if (bitmap == null) return;
        
        // * Apply orientation correction before navigation
        Log.d(TAG, "Processing captured image with orientation correction...");
        Bitmap correctedBitmap = correctImageOrientation(bitmap);
        Log.d(TAG, "Original bitmap: " + correctedBitmap.getWidth() + "x" + correctedBitmap.getHeight());
        
        // * Use full image for OCR (no cropping)
        // * Downscale only if too large to prevent memory issues
        Log.d(TAG, "Using full image for OCR (no cropping) - downscaling if needed...");
        Bitmap processedBitmap = downscaleIfLarge(correctedBitmap, 1920);
        
        if (processedBitmap != null) {
            Log.d(TAG, "Processed bitmap: " + processedBitmap.getWidth() + "x" + processedBitmap.getHeight());
        } else {
            Log.e(TAG, "downscaleIfLarge returned NULL!");
        }
        
        if (processedBitmap == null) {
            Log.e(TAG, "Failed to process full image");
            Toast.makeText(requireContext(), "Failed to process image", Toast.LENGTH_SHORT).show();
            isProcessing = false;
            updateUIForIdle();
            return;
        }
        
        // Navigate to DisplayScanned with full image
        navigateToDisplayScanned("", processedBitmap);
    }

    // OCR processing is now handled in DisplayScanned.java
    // scan.java only does real-time preview and immediate navigation

    // Fallback OCR is now handled in DisplayScanned.java

    /**
     * Downscale bitmap if either dimension exceeds maxDim while preserving aspect ratio.
     */
    private Bitmap downscaleIfLarge(Bitmap src, int maxDim) {
        try {
            if (src == null) return null;
            int w = src.getWidth();
            int h = src.getHeight();
            if (w <= maxDim && h <= maxDim) return src; // no scaling needed
            float scale = Math.min((float) maxDim / w, (float) maxDim / h);
            int newW = Math.max(1, Math.round(w * scale));
            int newH = Math.max(1, Math.round(h * scale));
            long t0 = System.currentTimeMillis();
            Bitmap scaled = Bitmap.createScaledBitmap(src, newW, newH, true);
            long dt = System.currentTimeMillis() - t0;
            Log.d(TAG, "downscaleIfLarge: " + w + "x" + h + " -> " + newW + "x" + newH + " in " + dt + "ms");
            return scaled;
        } catch (Exception e) {
            Log.w(TAG, "downscaleIfLarge failed: " + e.getMessage());
            return src;
        }
    }

    private void navigateToDisplayScanned(String text, Bitmap bitmap) {
        try {
            Intent intent = new Intent(requireActivity(), DisplayScanned.class);
            intent.putExtra("text", text);

            // Save bitmap to file
            File imageFile = createImageFile();
            if (imageFile != null) {
                saveBitmapToFile(bitmap, imageFile);
                intent.putExtra("imagePath", imageFile.getAbsolutePath());
            }

                startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to navigate to DisplayScanned", e);
            Toast.makeText(requireContext(), "Failed to process image", Toast.LENGTH_SHORT).show();
        }
    }

    // No retake functionality - immediate navigation to DisplayScanned

    // No processCurrentImage needed - immediate navigation to DisplayScanned

    // UI state management simplified - only for real-time preview
    private void updateUIForProcessing() {
        progressBar.setVisibility(View.VISIBLE);
        captureButton.setEnabled(false);
        uploadButton.setEnabled(false);
    }

    private void updateUIForIdle() {
        progressBar.setVisibility(View.GONE);
        captureButton.setEnabled(true);
        uploadButton.setEnabled(true);
    }

    private Bitmap imageProxyToBitmap(androidx.camera.core.ImageProxy image) {
        android.media.Image mediaImage = image.getImage();
        if (mediaImage == null) return null;
        
        // Get image dimensions
        int width = image.getWidth();
        int height = image.getHeight();
        
        // Basic safety checks
        if (width <= 0 || height <= 0) {
            Log.e(TAG, "Invalid image dimensions: " + width + "x" + height);
            return null;
        }
        
        android.media.Image.Plane[] planes = mediaImage.getPlanes();
        if (planes == null || planes.length == 0) {
            Log.e(TAG, "No image planes available");
            return null;
        }
        
        android.media.Image.Plane plane = planes[0];
        int pixelStride = plane.getPixelStride();
        int rowStride = plane.getRowStride();
        
        Log.d(TAG, "Image dimensions: " + width + "x" + height + ", pixelStride: " + pixelStride + ", rowStride: " + rowStride);
        
        // * Use YUV_420_888 format which is more reliable for camera frames
        if (mediaImage.getFormat() == 35) { // YUV_420_888 format
            return convertYuvToBitmap(mediaImage, width, height);
        }
        
        // * Fallback to direct buffer approach with better error handling
        try {
            // * Use a more conservative approach - create smaller bitmap to avoid buffer issues
            int safeWidth = Math.min(width, 640); // Limit width to avoid buffer issues
            int safeHeight = Math.min(height, 480); // Limit height to avoid buffer issues
            
            Log.d(TAG, "Using safe dimensions: " + safeWidth + "x" + safeHeight);
            
            Bitmap bitmap = Bitmap.createBitmap(safeWidth, safeHeight, Bitmap.Config.ARGB_8888);
            
            // * Use a smaller buffer to avoid "Buffer not large enough" errors
            java.nio.ByteBuffer buffer = plane.getBuffer();
            buffer.rewind();
            
            // * Copy only the data we can safely handle
            int bytesToCopy = Math.min(buffer.remaining(), safeWidth * safeHeight * 4);
            byte[] pixelData = new byte[bytesToCopy];
            buffer.get(pixelData);
            
            // * Create bitmap from pixel data
            int[] pixels = new int[safeWidth * safeHeight];
            for (int i = 0; i < Math.min(pixels.length, pixelData.length / 4); i++) {
                int pixelIndex = i * 4;
                if (pixelIndex + 3 < pixelData.length) {
                    int r = pixelData[pixelIndex] & 0xFF;
                    int g = pixelData[pixelIndex + 1] & 0xFF;
                    int b = pixelData[pixelIndex + 2] & 0xFF;
                    int a = pixelData[pixelIndex + 3] & 0xFF;
                    pixels[i] = (a << 24) | (r << 16) | (g << 8) | b;
                }
            }
            
            bitmap.setPixels(pixels, 0, safeWidth, 0, 0, safeWidth, safeHeight);
            return bitmap;
            
        } catch (Exception e) {
            Log.e(TAG, "Error converting ImageProxy to Bitmap: " + e.getMessage());
            return null;
        }
    }
    
    /**
     * * Convert YUV_420_888 format to Bitmap
     */
    private Bitmap convertYuvToBitmap(android.media.Image image, int width, int height) {
        try {
            android.media.Image.Plane[] planes = image.getPlanes();
            android.media.Image.Plane yPlane = planes[0];
            android.media.Image.Plane uPlane = planes[1];
            android.media.Image.Plane vPlane = planes[2];
            
            int ySize = yPlane.getBuffer().remaining();
            int uSize = uPlane.getBuffer().remaining();
            int vSize = vPlane.getBuffer().remaining();
            
            byte[] yuvBytes = new byte[ySize + uSize + vSize];
            yPlane.getBuffer().get(yuvBytes, 0, ySize);
            uPlane.getBuffer().get(yuvBytes, ySize, uSize);
            vPlane.getBuffer().get(yuvBytes, ySize + uSize, vSize);
            
            // * Convert YUV to RGB (simplified conversion)
            int[] rgb = new int[width * height];
            int yIndex = 0;
            int uvIndex = ySize;
            
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int Y = yuvBytes[yIndex++] & 0xFF;
                    int U = yuvBytes[uvIndex] & 0xFF;
                    int V = yuvBytes[uvIndex + 1] & 0xFF;
                    
                    // * YUV to RGB conversion
                    int R = (int) (Y + 1.402 * (V - 128));
                    int G = (int) (Y - 0.344136 * (U - 128) - 0.714136 * (V - 128));
                    int B = (int) (Y + 1.772 * (U - 128));
                    
                    R = Math.max(0, Math.min(255, R));
                    G = Math.max(0, Math.min(255, G));
                    B = Math.max(0, Math.min(255, B));
                    
                    rgb[y * width + x] = 0xFF000000 | (R << 16) | (G << 8) | B;
                    
                    if (x % 2 == 1) uvIndex += 2;
                }
            }
            
            return Bitmap.createBitmap(rgb, width, height, Bitmap.Config.ARGB_8888);
        } catch (Exception e) {
            Log.e(TAG, "Error converting YUV to Bitmap: " + e.getMessage());
            return null;
        }
    }

    private File createImageFile() throws IOException {
        String imageFileName = "JPEG_" + System.currentTimeMillis() + "_";
        File storageDir = requireContext().getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES);
        if (storageDir == null) {
            storageDir = requireContext().getFilesDir();
        }
        return File.createTempFile(imageFileName, ".jpg", storageDir);
    }

    private void saveBitmapToFile(Bitmap bitmap, File file) {
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out);
        } catch (IOException e) {
            Log.e(TAG, "Failed to save bitmap to file", e);
        }
    }


    /**
     * * Corrects image orientation based on device rotation and image dimensions
     * This fixes the issue where captured images appear rotated
     */
    private Bitmap correctImageOrientation(Bitmap bitmap) {
        if (bitmap == null) {
            return bitmap;
        }

        try {
            // Get device rotation
            int rotation = requireActivity().getWindowManager().getDefaultDisplay().getRotation();
            Log.d(TAG, "Device rotation: " + rotation);
            
            // Check image dimensions
            int width = bitmap.getWidth();
            int height = bitmap.getHeight();
            Log.d(TAG, "Image dimensions: " + width + "x" + height);
            
            Matrix matrix = new Matrix();
            boolean needsCorrection = false;
            
            // * Check if image needs rotation based on dimensions
            // * Only rotate if image is clearly landscape (width > height * 1.2)
            if (width > height && width > height * 1.2) {
                // * Image is landscape, but we're in portrait mode - rotate it
                matrix.postRotate(90);
                needsCorrection = true;
                Log.d(TAG, "Landscape image in portrait mode - rotating 90 degrees clockwise");
            } else {
                Log.d(TAG, "Image orientation appears correct - no rotation needed");
                return bitmap;
            }
            
            if (needsCorrection) {
                // Apply the transformation
                Bitmap correctedBitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
                
                // Recycle the original bitmap if we created a new one
                if (correctedBitmap != bitmap) {
                    bitmap.recycle();
                }
                
                Log.d(TAG, "Image orientation corrected successfully");
                return correctedBitmap;
            } else {
                return bitmap;
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Error correcting image orientation", e);
            return bitmap; // Return original bitmap if correction fails
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (ocrHelper != null) {
            ocrHelper.cleanup(); // * Clean up OCR helper resources
        }
    }
    
    /**
     * * Update OCR mode indicator based on connectivity
     */
    private void updateOcrModeIndicator(boolean isOnline) {
        if (ocrModeIndicator != null && getActivity() != null) {
            getActivity().runOnUiThread(() -> {
                if (isOnline) {
                    ocrModeIndicator.setText("🌐 Server OCR");
                } else {
                    ocrModeIndicator.setText("📱 Device OCR");
                }
            });
        }
    }
}