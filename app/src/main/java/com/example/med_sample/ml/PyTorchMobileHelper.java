package com.example.med_sample.ml;

import android.content.Context;
import android.util.Log;

public final class PyTorchMobileHelper {
    private static final String TAG = "PyTorchMobileHelper";

    private PyTorchMobileHelper() {}

    public static boolean isPyTorchSafeDevice() {
        Log.w(TAG, "PyTorch Mobile is deprecated and no longer supported");
        return false;
    }

    public static String assetFilePath(Context context, String assetName) {
        Log.w(TAG, "PyTorchMobileHelper.assetFilePath() called but PyTorch is not available");
        return null;
    }

    public static class Module {
        public static Module load(String path) {
            Log.w(TAG, "Module.load() called but PyTorch is not available");
            return null;
        }
    }

    public static Module loadModuleFromAssets(Context context, String assetModelFileName) {
        Log.w(TAG, "PyTorchMobileHelper.loadModuleFromAssets() called but PyTorch is not available");
        return null;
    }

    public static float[] runInference(Module module, float[] inputData, long[] inputShape) {
        Log.w(TAG, "PyTorchMobileHelper.runInference() called but PyTorch is not available");
        return new float[0];
    }
}