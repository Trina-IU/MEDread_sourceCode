package com.example.med_sample.utils;

import android.content.Context;

import java.io.IOException;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * * Simple OkHttp client example that reads base URL from ServerConfig.
 */
public final class NetworkClient {
    private static final OkHttpClient CLIENT = new OkHttpClient();
    public static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    private NetworkClient() {}

    public static void getExample(Context context, String path, Callback callback) {
        String baseUrl = ServerConfig.getBaseUrl(context);
        String url = baseUrl + (path.startsWith("/") ? path : ("/" + path));
        Request request = new Request.Builder()
                .url(url)
                .get()
                .build();
        CLIENT.newCall(request).enqueue(callback);
    }

    public static void postJson(Context context, String path, String jsonBody, Callback callback) {
        String baseUrl = ServerConfig.getBaseUrl(context);
        String url = baseUrl + (path.startsWith("/") ? path : ("/" + path));
        RequestBody body = RequestBody.create(JSON, jsonBody != null ? jsonBody : "{}");
        Request request = new Request.Builder()
                .url(url)
                .post(body)
                .build();
        CLIENT.newCall(request).enqueue(callback);
    }

    public static String blockingGet(Context context, String path) throws IOException {
        String baseUrl = ServerConfig.getBaseUrl(context);
        String url = baseUrl + (path.startsWith("/") ? path : ("/" + path));
        Request request = new Request.Builder().url(url).build();
        try (Response response = CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("Unexpected code " + response.code());
            }
            return response.body() != null ? response.body().string() : "";
        }
    }
}



