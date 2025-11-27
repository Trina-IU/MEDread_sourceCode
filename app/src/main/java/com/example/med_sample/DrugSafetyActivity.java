package com.example.med_sample;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.med_sample.adapters.InteractionAlertAdapter;
import com.example.med_sample.utils.DrugSafetyManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DrugSafetyActivity extends AppCompatActivity {
    private static final String TAG = "DrugSafetyActivity";

    private EditText medicationsInput, conditionsInput;
    private Button checkSafetyButton, addMedicationButton, addConditionButton;
    private TextView riskLevelText, safetyStatusText;
    private LinearLayout medicationChipsLayout, conditionChipsLayout;
    private LinearLayout interactionsLayout, sideEffectsLayout, contraindicationsLayout;
    private ProgressBar safetyCheckProgress;
    private RecyclerView interactionAlertsRecycler;

    private DrugSafetyManager safetyManager;
    private List<String> medications;
    private List<String> conditions;
    private InteractionAlertAdapter alertAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_drug_safety);

        initializeComponents();
        setupRecyclerView();
        setupClickListeners();

        // Check if medications were passed from OCR scan
        String scannedMedications = getIntent().getStringExtra("scanned_medications");
        if (scannedMedications != null && !scannedMedications.isEmpty()) {
            processScannedrganizations(scannedMedications);
        }
    }

    private void initializeComponents() {
        safetyManager = new DrugSafetyManager(this);
        medications = new ArrayList<>();
        conditions = new ArrayList<>();

        // Initialize views
        medicationsInput = findViewById(R.id.medicationsInput);
        conditionsInput = findViewById(R.id.conditionsInput);

        checkSafetyButton = findViewById(R.id.checkSafetyButton);
        addMedicationButton = findViewById(R.id.addMedicationButton);
        addConditionButton = findViewById(R.id.addConditionButton);

        riskLevelText = findViewById(R.id.riskLevelText);
        safetyStatusText = findViewById(R.id.safetyStatusText);

        medicationChipsLayout = findViewById(R.id.medicationChipsLayout);
        conditionChipsLayout = findViewById(R.id.conditionChipsLayout);

        interactionsLayout = findViewById(R.id.interactionsLayout);
        sideEffectsLayout = findViewById(R.id.sideEffectsLayout);
        contraindicationsLayout = findViewById(R.id.contraindicationsLayout);

        safetyCheckProgress = findViewById(R.id.safetyCheckProgress);
        interactionAlertsRecycler = findViewById(R.id.interactionAlertsRecycler);
    }

    private void setupRecyclerView() {
        alertAdapter = new InteractionAlertAdapter(new ArrayList<>());
        interactionAlertsRecycler.setLayoutManager(new LinearLayoutManager(this));
        interactionAlertsRecycler.setAdapter(alertAdapter);
    }

    private void setupClickListeners() {
        addMedicationButton.setOnClickListener(v -> {
            String medication = medicationsInput.getText().toString().trim();
            if (!medication.isEmpty()) {
                addMedication(medication);
                medicationsInput.setText("");
            }
        });

        addConditionButton.setOnClickListener(v -> {
            String condition = conditionsInput.getText().toString().trim();
            if (!condition.isEmpty()) {
                addCondition(condition);
                conditionsInput.setText("");
            }
        });

        checkSafetyButton.setOnClickListener(v -> performSafetyCheck());
    }

    private void addMedication(String medication) {
        if (!medications.contains(medication)) {
            medications.add(medication);
            addChip(medicationChipsLayout, medication, true);
            Log.d(TAG, "Added medication: " + medication);
        }
    }

    private void addCondition(String condition) {
        if (!conditions.contains(condition)) {
            conditions.add(condition);
            addChip(conditionChipsLayout, condition, false);
            Log.d(TAG, "Added condition: " + condition);
        }
    }

    private void addChip(LinearLayout layout, String text, boolean isMedication) {
        // Create a chip-like view for medications and conditions
        CardView chipCard = new CardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.setMargins(8, 4, 8, 4);
        chipCard.setLayoutParams(cardParams);
        chipCard.setRadius(16f);
        chipCard.setCardElevation(2f);
        chipCard.setCardBackgroundColor(getResources().getColor(
            isMedication ? R.color.primary_light : R.color.secondary_light));

        LinearLayout chipLayout = new LinearLayout(this);
        chipLayout.setOrientation(LinearLayout.HORIZONTAL);
        chipLayout.setPadding(16, 8, 16, 8);

        TextView chipText = new TextView(this);
        chipText.setText(text);
        chipText.setTextColor(getResources().getColor(android.R.color.black));
        chipText.setTextSize(14f);

        Button removeButton = new Button(this);
        removeButton.setText("×");
        removeButton.setTextSize(16f);
        removeButton.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        removeButton.setTextColor(getResources().getColor(android.R.color.darker_gray));
        removeButton.setPadding(8, 0, 0, 0);

        removeButton.setOnClickListener(v -> {
            if (isMedication) {
                medications.remove(text);
            } else {
                conditions.remove(text);
            }
            layout.removeView(chipCard);
        });

        chipLayout.addView(chipText);
        chipLayout.addView(removeButton);
        chipCard.addView(chipLayout);
        layout.addView(chipCard);
    }

    private void performSafetyCheck() {
        if (medications.isEmpty()) {
            Toast.makeText(this, "Please add at least one medication", Toast.LENGTH_SHORT).show();
            return;
        }

        safetyCheckProgress.setVisibility(View.VISIBLE);
        checkSafetyButton.setEnabled(false);

        // Perform safety check
        DrugSafetyManager.SafetyCheckResult result = safetyManager.checkDrugSafety(medications, conditions);

        // Display results
        displaySafetyResults(result);

        // Log the safety check for analytics
        safetyManager.logSafetyCheck(medications, result);

        safetyCheckProgress.setVisibility(View.GONE);
        checkSafetyButton.setEnabled(true);
    }

    private void displaySafetyResults(DrugSafetyManager.SafetyCheckResult result) {
        // Update risk level
        updateRiskLevel(result.getRiskLevel());

        // Display interactions
        if (!result.getInteractions().isEmpty()) {
            alertAdapter.updateInteractions(result.getInteractions());
            interactionsLayout.setVisibility(View.VISIBLE);
        } else {
            interactionsLayout.setVisibility(View.GONE);
        }

        // Display side effect warnings
        displayWarnings(sideEffectsLayout, "Side Effect Warnings", result.getSideEffectWarnings());

        // Display contraindication warnings
        displayWarnings(contraindicationsLayout, "Contraindication Warnings", result.getContraindicationWarnings());

        // Update overall status
        if (!result.hasWarnings()) {
            safetyStatusText.setText("No safety concerns detected");
            safetyStatusText.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
        } else {
            safetyStatusText.setText("Safety concerns detected - review warnings below");
            safetyStatusText.setTextColor(getResources().getColor(android.R.color.holo_orange_dark));
        }
    }

    private void updateRiskLevel(int riskLevel) {
        switch (riskLevel) {
            case 0:
                riskLevelText.setText("LOW RISK");
                riskLevelText.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
                break;
            case 1:
                riskLevelText.setText("MODERATE RISK");
                riskLevelText.setTextColor(getResources().getColor(android.R.color.holo_orange_dark));
                break;
            case 2:
                riskLevelText.setText("HIGH RISK");
                riskLevelText.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
                break;
        }
    }

    private void displayWarnings(LinearLayout layout, String title, List<String> warnings) {
        layout.removeAllViews();

        if (warnings.isEmpty()) {
            layout.setVisibility(View.GONE);
            return;
        }

        layout.setVisibility(View.VISIBLE);

        // Add title
        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextSize(16f);
        titleView.setTypeface(titleView.getTypeface(), android.graphics.Typeface.BOLD);
        titleView.setTextColor(getResources().getColor(android.R.color.black));
        titleView.setPadding(0, 16, 0, 8);
        layout.addView(titleView);

        // Add warnings
        for (String warning : warnings) {
            TextView warningView = new TextView(this);
            warningView.setText("• " + warning);
            warningView.setTextSize(14f);
            warningView.setTextColor(getResources().getColor(android.R.color.darker_gray));
            warningView.setPadding(16, 4, 0, 4);
            layout.addView(warningView);
        }
    }

    private void processScannedrganizations(String scannedText) {
        // Process scanned medications from OCR
        String[] potentialMeds = scannedText.split("[,;\\n]");
        for (String med : potentialMeds) {
            String cleanMed = med.trim();
            if (!cleanMed.isEmpty() && cleanMed.length() > 2) {
                addMedication(cleanMed);
            }
        }

        // Auto-perform safety check if medications were added
        if (!medications.isEmpty()) {
            Toast.makeText(this, "Medications detected from scan. Running safety check...", Toast.LENGTH_SHORT).show();
            performSafetyCheck();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Clean up resources if needed
    }
}
