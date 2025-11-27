package com.example.med_sample.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.example.med_sample.R;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Toast;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

public class TeachOcrFragment extends Fragment {
    private Uri selectedImageUri;
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        android.util.Log.d("TeachOcrFragment", "onCreateView - inflating TeachOcrFragment");
        View v = inflater.inflate(R.layout.fragment_teach_ocr, container, false);

    Button selectImage = v.findViewById(R.id.selectImageButton);
    Button submitBtn = v.findViewById(R.id.submitTrainingButton);
        EditText transcription = v.findViewById(R.id.transcriptionInput);
        ImageView preview = v.findViewById(R.id.selectedImagePreview);

        selectImage.setOnClickListener(view -> {
            // Simple image picker intent (user must handle permission in host activity if required)
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("image/*");
            startActivityForResult(intent, 1001);
        });

        submitBtn.setOnClickListener(view -> {
            String text = transcription.getText() != null ? transcription.getText().toString().trim() : "";
            if (selectedImageUri == null) {
                Toast.makeText(getContext(), "Please select an image to teach.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (text.isEmpty()) {
                Toast.makeText(getContext(), "Please provide transcription before submitting.", Toast.LENGTH_SHORT).show();
                return;
            }
            // TODO: wire this to your training pipeline or upload storage
            Toast.makeText(getContext(), "Training example submitted (local only).", Toast.LENGTH_SHORT).show();
            transcription.setText("");
            // clear preview
            preview.setImageDrawable(null);
            preview.setVisibility(View.GONE);
            selectedImageUri = null;
        });

        return v;
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1001 && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            android.util.Log.d("TeachOcrFragment", "Image selected: " + uri);
            Toast.makeText(getContext(), "Image selected", Toast.LENGTH_SHORT).show();
            try {
                // show preview
                ImageView preview = getView() != null ? getView().findViewById(R.id.selectedImagePreview) : null;
                if (preview != null && uri != null) {
                    preview.setImageURI(uri);
                    preview.setVisibility(View.VISIBLE);
                    selectedImageUri = uri;
                }
            } catch (Exception e) {
                android.util.Log.e("TeachOcrFragment", "Error showing selected image", e);
            }
        }
    }
}
