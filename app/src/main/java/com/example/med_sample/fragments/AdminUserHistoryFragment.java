package com.example.med_sample.fragments;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.med_sample.R;
import com.example.med_sample.fragments.adapters.SimpleStringAdapter;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.ArrayList;
import java.util.List;

public class AdminUserHistoryFragment extends Fragment {
    private static final String TAG = "AdminUserHistoryFrag";
    private static final String ARG_UID = "arg_uid";
    private static final String ARG_NAME = "arg_name";

    public static AdminUserHistoryFragment newInstance(String uid, String displayName) {
        AdminUserHistoryFragment f = new AdminUserHistoryFragment();
        Bundle b = new Bundle();
        b.putString(ARG_UID, uid);
        b.putString(ARG_NAME, displayName);
        f.setArguments(b);
        return f;
    }

    private String uid;
    private String displayName;
    private RecyclerView historyRecycler;
    private SimpleStringAdapter adapter;
    private List<String> historyItems = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_admin_user_history, container, false);
        historyRecycler = v.findViewById(R.id.admin_user_history_recycler);
        TextView title = v.findViewById(R.id.admin_user_history_title);

        if (getArguments() != null) {
            uid = getArguments().getString(ARG_UID);
            displayName = getArguments().getString(ARG_NAME);
        }

        title.setText("History for " + (displayName != null ? displayName : "user"));

        adapter = new SimpleStringAdapter(historyItems);
        historyRecycler.setLayoutManager(new LinearLayoutManager(getContext()));
        historyRecycler.setAdapter(adapter);

        loadHistoryFromFirebase();

        return v;
    }

    private void loadHistoryFromFirebase() {
        if (uid == null) return;
        Log.d(TAG, "Loading history for uid=" + uid);
        DatabaseReference ref = FirebaseDatabase.getInstance().getReference("users").child(uid).child("history");
        ref.get().addOnSuccessListener(snapshot -> {
            historyItems.clear();
            if (snapshot.exists()) {
                for (DataSnapshot child : snapshot.getChildren()) {
                    Object textObj = child.child("text").getValue();
                    if (textObj != null) historyItems.add(String.valueOf(textObj));
                }
            } else {
                historyItems.add("No history entries found.");
            }
            adapter.notifyDataSetChanged();
        }).addOnFailureListener(e -> {
            Log.e(TAG, "Failed to load history: " + e.getMessage());
            historyItems.clear();
            historyItems.add("Failed to load history: " + e.getMessage());
            adapter.notifyDataSetChanged();
        });
    }
}
