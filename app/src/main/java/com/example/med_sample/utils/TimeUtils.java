package com.example.med_sample.utils;

import android.content.Context;
import android.os.AsyncTask;
import android.util.Log;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

public class TimeUtils {
    private static long offset = 0L;
    private static final String NTP_SERVER = "time.google.com";
    private static final int NTP_PORT = 123;
    private static final String TAG = "TimeUtils";

    public interface TimeCallback {
        void onTimeSynced();
    }

    // Call this on app launch or periodically
    public static void syncTrustedTime(Context context, TimeCallback callback) {
        // Try NTP first
        new NtpTask((ntpSuccess) -> {
            if (!ntpSuccess) {
                // Fallback to Firebase
                fetchFirebaseServerTime(callback);
            } else {
                if (callback != null) callback.onTimeSynced();
            }
        }).execute();
    }

    public static long getCorrectedTimeMillis() {
        return System.currentTimeMillis() + offset;
    }

    // --- NTP ---
    private static class NtpTask extends AsyncTask<Void, Void, Boolean> {
        private final java.util.function.Consumer<Boolean> onDone;
        NtpTask(java.util.function.Consumer<Boolean> onDone) { this.onDone = onDone; }
        @Override
        protected Boolean doInBackground(Void... voids) {
            try {
                long ntpTime = getNtpTime();
                if (ntpTime > 0) {
                    offset = ntpTime - System.currentTimeMillis();
                    Log.d(TAG, "NTP offset set: " + offset);
                    return true;
                }
            } catch (Exception e) {
                Log.e(TAG, "NTP error: " + e.getMessage());
            }
            return false;
        }
        @Override
        protected void onPostExecute(Boolean result) {
            if (onDone != null) onDone.accept(result);
        }
    }

    private static long getNtpTime() throws Exception {
        // Simple SNTP client
        DatagramSocket socket = new DatagramSocket();
        InetAddress address = InetAddress.getByName(NTP_SERVER);
        byte[] buffer = new byte[48];
        buffer[0] = 0x1B;
        DatagramPacket request = new DatagramPacket(buffer, buffer.length, address, NTP_PORT);
        socket.setSoTimeout(3000);
        socket.send(request);
        DatagramPacket response = new DatagramPacket(buffer, buffer.length);
        socket.receive(response);
        socket.close();
        long seconds = ((buffer[40] & 0xFFL) << 24) | ((buffer[41] & 0xFFL) << 16) | ((buffer[42] & 0xFFL) << 8) | (buffer[43] & 0xFFL);
        long msb = ((buffer[44] & 0xFFL) << 24) | ((buffer[45] & 0xFFL) << 16) | ((buffer[46] & 0xFFL) << 8) | (buffer[47] & 0xFFL);
        long ntpTime = ((seconds - 2208988800L) * 1000) + (msb * 1000 / 0x100000000L);
        return ntpTime;
    }

    // --- Firebase fallback ---
    private static void fetchFirebaseServerTime(TimeCallback callback) {
        DatabaseReference ref = FirebaseDatabase.getInstance().getReference(".info/serverTimeOffset");
        ref.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                Object value = snapshot.getValue();
                if (value instanceof Long) {
                    offset = (Long) value;
                    Log.d(TAG, "Firebase offset set: " + offset);
                }
                if (callback != null) callback.onTimeSynced();
            }
            @Override
            public void onCancelled(DatabaseError error) {
                Log.e(TAG, "Firebase time fetch cancelled: " + error.getMessage());
                if (callback != null) callback.onTimeSynced();
            }
        });
    }
}