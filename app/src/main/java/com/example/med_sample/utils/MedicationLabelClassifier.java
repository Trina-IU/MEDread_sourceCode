package com.example.med_sample.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import org.tensorflow.lite.DataType;
import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.support.common.FileUtil;
import org.tensorflow.lite.support.common.TensorOperator;
import org.tensorflow.lite.support.common.TensorProcessor;
import org.tensorflow.lite.support.common.ops.NormalizeOp;
import org.tensorflow.lite.support.image.ImageProcessor;
import org.tensorflow.lite.support.image.TensorImage;
import org.tensorflow.lite.support.image.ops.ResizeOp;
import org.tensorflow.lite.support.label.TensorLabel;
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer;

import java.io.IOException;
import java.nio.MappedByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MedicationLabelClassifier {
    private static final String TAG = "MedicationClassifier";
    private static final String MODEL_PATH = "crnn_handwriting_model.tflite";
    private static final String LABEL_PATH = "medication_labels.txt";

    private static final int IMAGE_SIZE_X = 224;
    private static final int IMAGE_SIZE_Y = 224;
    private static final float PROBABILITY_THRESHOLD = 0.5f;

    private Interpreter interpreter;
    private List<String> labels;
    private final int imageSizeX;
    private final int imageSizeY;
    private final Context context;

    private TensorImage inputImageBuffer;
    private final int[] intValues;
    private final TensorBuffer outputProbabilityBuffer;
    private final TensorProcessor probabilityProcessor;

    public MedicationLabelClassifier(Context context) {
        this.context = context;
        this.imageSizeX = IMAGE_SIZE_X;
        this.imageSizeY = IMAGE_SIZE_Y;
        intValues = new int[imageSizeX * imageSizeY];

        try {
            MappedByteBuffer modelFile = FileUtil.loadMappedFile(context, MODEL_PATH);
            interpreter = new Interpreter(modelFile);

            // Load labels
            labels = FileUtil.loadLabels(context, LABEL_PATH);

            // Create input and output buffers
            int imageTensorIndex = 0;
            int[] imageShape = interpreter.getInputTensor(imageTensorIndex).shape();
            DataType inputDataType = interpreter.getInputTensor(imageTensorIndex).dataType();
            inputImageBuffer = new TensorImage(inputDataType);

            int probabilityTensorIndex = 0;
            int[] probabilityShape = interpreter.getOutputTensor(probabilityTensorIndex).shape();
            DataType probabilityDataType = interpreter.getOutputTensor(probabilityTensorIndex).dataType();
            outputProbabilityBuffer = TensorBuffer.createFixedSize(probabilityShape, probabilityDataType);

            // Setup normalization
            TensorOperator normalizationOp = new NormalizeOp(0.0f, 255.0f);
            probabilityProcessor = new TensorProcessor.Builder().add(normalizationOp).build();

        } catch (IOException e) {
            Log.e(TAG, "Error loading model or labels: " + e.getMessage());
            throw new RuntimeException("Error loading model or labels: " + e.getMessage(), e);
        }
    }

    /**
     * Classifies a medication label image and returns top results
     */
    public List<ClassificationResult> classifyImage(Bitmap bitmap, int maxResults) {
        if (bitmap == null) {
            return Collections.emptyList();
        }

        // Preprocess the image
        inputImageBuffer = loadImage(bitmap);

        // Run inference
        interpreter.run(inputImageBuffer.getBuffer(), outputProbabilityBuffer.getBuffer().rewind());

        // Get results
        Map<String, Float> labeledProbability = new TensorLabel(labels,
                probabilityProcessor.process(outputProbabilityBuffer)).getMapWithFloatValue();

        return getTopResults(labeledProbability, maxResults);
    }

    /**
     * Load and preprocess the image
     */
    private TensorImage loadImage(Bitmap bitmap) {
        // Resize bitmap to required dimensions
        Bitmap resizedBitmap = Bitmap.createScaledBitmap(bitmap, imageSizeX, imageSizeY, true);

        // Load bitmap into TensorImage
        inputImageBuffer.load(resizedBitmap);

        // Create image processor for normalization and resizing
        ImageProcessor imageProcessor = new ImageProcessor.Builder()
                .add(new ResizeOp(imageSizeX, imageSizeY, ResizeOp.ResizeMethod.BILINEAR))
                .add(new NormalizeOp(0.0f, 255.0f))
                .build();

        return imageProcessor.process(inputImageBuffer);
    }

    /**
     * Get top classification results
     */
    private List<ClassificationResult> getTopResults(Map<String, Float> labelProb, int maxResults) {
        List<ClassificationResult> results = new ArrayList<>();

        for (Map.Entry<String, Float> entry : labelProb.entrySet()) {
            if (entry.getValue() >= PROBABILITY_THRESHOLD) {
                results.add(new ClassificationResult(entry.getKey(), entry.getValue()));
            }
        }

        // Sort by probability (highest first)
        Collections.sort(results, (o1, o2) -> Float.compare(o2.getConfidence(), o1.getConfidence()));

        // Limit number of results
        if (results.size() > maxResults) {
            results = results.subList(0, maxResults);
        }

        return results;
    }

    /**
     * Closes the interpreter when no longer needed
     */
    public void close() {
        if (interpreter != null) {
            interpreter.close();
            interpreter = null;
        }
    }

    /**
     * Helper class to store classification results
     */
    public static class ClassificationResult {
        private final String label;
        private final float confidence;

        public ClassificationResult(String label, float confidence) {
            this.label = label;
            this.confidence = confidence;
        }

        public String getLabel() {
            return label;
        }

        public float getConfidence() {
            return confidence;
        }

        @Override
        public String toString() {
            return label + " (" + String.format("%.2f", confidence * 100) + "%)";
        }
    }

    /**
     * Callback interface for async classification
     */
    public interface ClassificationCallback {
        void onClassificationComplete(List<ClassificationResult> results);
        void onError(Exception e);
    }

    /**
     * Asynchronously classify an image
     */
    public void classifyImageAsync(final Bitmap bitmap, final int maxResults, final ClassificationCallback callback) {
        new Thread(() -> {
            try {
                List<ClassificationResult> results = classifyImage(bitmap, maxResults);
                callback.onClassificationComplete(results);
            } catch (Exception e) {
                callback.onError(e);
            }
        }).start();
    }
}