package com.prescription.dashboard.utils;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.util.Log;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.util.HashMap;
import java.util.Map;

public class OcrHelper {
    private static final String TAG = "OcrHelper";
    // * Feature flag: prefer single-engine output to avoid accuracy degradation from mixing
    // * Set to false to enable TFLite model usage with the professional CNN model
    private static final boolean USE_MLKIT_ONLY = false;

    public interface OcrCallback {
        void onSuccess(String text);
        void onError(String error);
    }

    // OCR: Prefer professional CNN TFLite model, fallback to ML Kit only if needed
    public static void extractTextFromImage(Bitmap bitmap, OcrCallback callback) {
        if (bitmap == null) {
            callback.onError("Bitmap is null");
            return;
        }

        if (!USE_MLKIT_ONLY) {
            // Primary: run CNN TFLite model first
            new Thread(() -> {
                String cnnLatest = runTfliteModel(bitmap, "cnn_handwritten_latest_model.tflite");
                if (cnnLatest != null && !cnnLatest.trim().isEmpty()) {
                    callback.onSuccess(cnnLatest.trim());
                    return;
                }

                // Fallback: ML Kit if CNN returned empty
                InputImage image = InputImage.fromBitmap(bitmap, 0);
                TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
                recognizer.process(image)
                    .addOnSuccessListener(visionText -> {
                        String mlkitText = formatOcrText(visionText);
                        if (mlkitText == null || mlkitText.trim().isEmpty()) {
                            callback.onError("No text found in image");
                        } else {
                            callback.onSuccess(mlkitText.trim());
                        }
                    })
                    .addOnFailureListener(e -> {
                        Log.e(TAG, "Text recognition failed", e);
                        callback.onError("Text recognition failed: " + e.getMessage());
                    });
            }).start();
            return;
        }

        // ML Kit only mode
        InputImage image = InputImage.fromBitmap(bitmap, 0);
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        recognizer.process(image)
            .addOnSuccessListener(visionText -> {
                String mlkitText = formatOcrText(visionText);
                if (mlkitText == null || mlkitText.trim().isEmpty()) {
                    callback.onError("No text found in image");
                } else {
                    callback.onSuccess(mlkitText.trim());
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "Text recognition failed", e);
                callback.onError("Text recognition failed: " + e.getMessage());
            });
    }

    // TFLite inference utility (simplified, assumes assets)
    // TFLite inference logic
    public static String runTfliteModel(Bitmap bitmap, String modelFileName) {
        try {
            Context context = AppContextProvider.getContext();
            Interpreter interpreter = getTfliteInterpreter(context, modelFileName);
            if (interpreter == null) return "";

            // Preprocess bitmap: grayscale, resize to 128x32, normalize to [0,1]
            Bitmap resized = Bitmap.createScaledBitmap(bitmap, 128, 32, true);
            ByteBuffer inputBuffer = ByteBuffer.allocateDirect(128 * 32 * 4);
            inputBuffer.order(ByteOrder.nativeOrder());
            for (int y = 0; y < 32; y++) {
                for (int x = 0; x < 128; x++) {
                    int pixel = resized.getPixel(x, y);
                    float value = ((pixel >> 16) & 0xFF) * 0.299f + ((pixel >> 8) & 0xFF) * 0.587f + (pixel & 0xFF) * 0.114f;
                    value = value / 255.0f;
                    inputBuffer.putFloat(value);
                }
            }

            // Model expects input shape [1, 32, 128, 1]
            inputBuffer.rewind();
            float[][][][] input = new float[1][32][128][1];
            inputBuffer.rewind();
            for (int y = 0; y < 32; y++) {
                for (int x = 0; x < 128; x++) {
                    float v = inputBuffer.getFloat();
                    input[0][y][x][0] = v;
                }
            }

            // Output shape [1, 64, vocab_size]
            float[][][] output = new float[1][64][95];
            interpreter.run(input, output);

            // Decode output using greedy argmax
            StringBuilder result = new StringBuilder();
            Map<Integer, String> idxToChar = getIdxToChar();
            for (int t = 0; t < 64; t++) {
                int maxIdx = 0;
                float maxVal = output[0][t][0];
                for (int c = 1; c < 95; c++) {
                    if (output[0][t][c] > maxVal) {
                        maxVal = output[0][t][c];
                        maxIdx = c;
                    }
                }
                String ch = idxToChar.get(maxIdx);
                if (ch != null && !ch.equals("")) result.append(ch);
            }
            return result.toString().trim();
        } catch (Exception e) {
            Log.e(TAG, "TFLite inference error: " + e.getMessage());
            return "";
        }
    }

    // Load TFLite model from assets
    private static Interpreter getTfliteInterpreter(Context context, String modelFileName) {
        try {
            AssetFileDescriptor fileDescriptor = context.getAssets().openFd(modelFileName);
            FileInputStream inputStream = new FileInputStream(fileDescriptor.getFileDescriptor());
            FileChannel fileChannel = inputStream.getChannel();
            long startOffset = fileDescriptor.getStartOffset();
            long declaredLength = fileDescriptor.getDeclaredLength();
            ByteBuffer buffer = fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength);
            return new Interpreter(buffer);
        } catch (IOException e) {
            Log.e(TAG, "Failed to load TFLite model: " + modelFileName);
            return null;
        }
    }

    // Provide application context for asset loading
    public static class AppContextProvider extends android.app.Application {
        private static Context context;
        public void onCreate() {
            super.onCreate();
            AppContextProvider.context = getApplicationContext();
        }
        public static Context getContext() {
            return context;
        }
    }

    // Load idx_to_char mapping (should match your vocabulary)
    private static Map<Integer, String> getIdxToChar() {
        Map<Integer, String> map = new HashMap<>();
        // Example: fill with your actual idx_to_char mapping
        map.put(0, " ");
        map.put(1, "0");
        map.put(2, "1");
        map.put(3, "2");
        map.put(4, "3");
        map.put(5, "4");
        map.put(6, "5");
        map.put(7, "6");
        map.put(8, "7");
        map.put(9, "8");
        map.put(10, "9");
        map.put(11, "A");
        map.put(12, "B");
        map.put(13, "C");
        map.put(14, "D");
        map.put(15, "F");
        map.put(16, "H");
        map.put(17, "I");
        map.put(18, "L");
        map.put(19, "M");
        map.put(20, "O");
        map.put(21, "P");
        map.put(22, "R");
        map.put(23, "S");
        map.put(24, "T");
        map.put(25, "V");
        map.put(26, "a");
        map.put(27, "b");
        map.put(28, "c");
        map.put(29, "d");
        map.put(30, "e");
        map.put(31, "f");
        map.put(32, "g");
        map.put(33, "h");
        map.put(34, "i");
        map.put(35, "j");
        map.put(36, "k");
        map.put(37, "l");
        map.put(38, "m");
        map.put(39, "n");
        map.put(40, "o");
        map.put(41, "p");
        map.put(42, "r");
        map.put(43, "s");
        map.put(44, "t");
        map.put(45, "u");
        map.put(46, "v");
        map.put(47, "w");
        map.put(48, "x");
        map.put(49, "y");
        // ...add all other mappings as needed...
        return map;
    }

    private static String formatOcrText(Text visionText) {
        StringBuilder formattedText = new StringBuilder();

        // * Collect all lines with their bounding boxes, then sort globally
        java.util.List<Text.Line> allLines = new java.util.ArrayList<>();
        for (Text.TextBlock block : visionText.getTextBlocks()) {
            allLines.addAll(block.getLines());
        }

        // Sort by top (y), then by left (x) to ensure natural reading order
        java.util.Collections.sort(allLines, (l1, l2) -> {
            android.graphics.Rect r1 = l1.getBoundingBox();
            android.graphics.Rect r2 = l2.getBoundingBox();
            if (r1 == null && r2 == null) return 0;
            if (r1 == null) return 1;
            if (r2 == null) return -1;

            // Use a line-height tolerance to keep lines on the same row grouped
            int dy = r1.top - r2.top;
            int lineTolerance = Math.max(8, Math.min(r1.height(), r2.height()) / 2);
            if (Math.abs(dy) <= lineTolerance) {
                return r1.left - r2.left;
            }
            return dy;
        });

        int lastBaseline = Integer.MIN_VALUE;
        int lastHeight = 0;
        for (Text.Line line : allLines) {
            android.graphics.Rect rect = line.getBoundingBox();
            if (rect != null) {
                int dy = rect.top - lastBaseline;
                int tolerance = Math.max(8, lastHeight / 2);
                if (lastBaseline != Integer.MIN_VALUE && Math.abs(dy) > tolerance) {
                    formattedText.append("\n"); // New paragraph when jumping to a new row
                }
                lastBaseline = rect.top;
                lastHeight = rect.height();
            }
            formattedText.append(line.getText()).append("\n");
        }

        return formattedText.toString().trim();
    }

    public static String cleanOcrText(String text) {
        if (text == null) return "";

        return text
            .replaceAll("\\s+", " ") // Replace multiple spaces with single space
            .replaceAll("([a-z])([A-Z])", "$1 $2") // Add space between lowercase and uppercase
            .replaceAll("([0-9])([a-zA-Z])", "$1 $2") // Add space between numbers and letters
            .replaceAll("([a-zA-Z])([0-9])", "$1 $2") // Add space between letters and numbers
            .trim();
    }
    // ...existing code...
}
