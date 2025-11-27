package com.example.med_sample;

import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class MaintenanceActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_maintenance);

        TextView msg = findViewById(R.id.maintenanceMessage);
        Button close = findViewById(R.id.closeButton);
        close.setOnClickListener(v -> finish());
    }
}
