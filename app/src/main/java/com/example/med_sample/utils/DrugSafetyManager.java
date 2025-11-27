package com.example.med_sample.utils;

import android.content.Context;
import android.util.Log;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Drug Safety Features - Interaction alerts and side effect information
 * Based on manuscript survey results indicating user need for safety features
 */
public class DrugSafetyManager {
    private static final String TAG = "DrugSafetyManager";

    private final Context context;
    private final FirebaseFirestore db;
    private Map<String, DrugInfo> drugDatabase;
    private Map<String, List<String>> interactionDatabase;

    public DrugSafetyManager(Context context) {
        this.context = context;
        this.db = FirebaseFirestore.getInstance();
        this.drugDatabase = new HashMap<>();
        this.interactionDatabase = new HashMap<>();
        loadDrugDatabase();
    }

    /**
     * Drug information model
     */
    public static class DrugInfo {
        private String name;
        private String genericName;
        private List<String> commonSideEffects;
        private List<String> seriousSideEffects;
        private List<String> contraindications;
        private List<String> warnings;
        private String category;
        private boolean requiresPrescription;

        public DrugInfo() {
            this.commonSideEffects = new ArrayList<>();
            this.seriousSideEffects = new ArrayList<>();
            this.contraindications = new ArrayList<>();
            this.warnings = new ArrayList<>();
        }

        // Getters and setters
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getGenericName() { return genericName; }
        public void setGenericName(String genericName) { this.genericName = genericName; }

        public List<String> getCommonSideEffects() { return commonSideEffects; }
        public void setCommonSideEffects(List<String> commonSideEffects) { this.commonSideEffects = commonSideEffects; }

        public List<String> getSeriousSideEffects() { return seriousSideEffects; }
        public void setSeriousSideEffects(List<String> seriousSideEffects) { this.seriousSideEffects = seriousSideEffects; }

        public List<String> getContraindications() { return contraindications; }
        public void setContraindications(List<String> contraindications) { this.contraindications = contraindications; }

        public List<String> getWarnings() { return warnings; }
        public void setWarnings(List<String> warnings) { this.warnings = warnings; }

        public String getCategory() { return category; }
        public void setCategory(String category) { this.category = category; }

        public boolean isRequiresPrescription() { return requiresPrescription; }
        public void setRequiresPrescription(boolean requiresPrescription) { this.requiresPrescription = requiresPrescription; }
    }

    /**
     * Drug interaction alert model
     */
    public static class InteractionAlert {
        private String drug1;
        private String drug2;
        private String severity; // "minor", "moderate", "severe"
        private String description;
        private String recommendation;

        public InteractionAlert(String drug1, String drug2, String severity, String description, String recommendation) {
            this.drug1 = drug1;
            this.drug2 = drug2;
            this.severity = severity;
            this.description = description;
            this.recommendation = recommendation;
        }

        // Getters
        public String getDrug1() { return drug1; }
        public String getDrug2() { return drug2; }
        public String getSeverity() { return severity; }
        public String getDescription() { return description; }
        public String getRecommendation() { return recommendation; }
    }

    /**
     * Safety check result
     */
    public static class SafetyCheckResult {
        private List<InteractionAlert> interactions;
        private List<String> sideEffectWarnings;
        private List<String> contraindicationWarnings;
        private int riskLevel; // 0 = low, 1 = moderate, 2 = high

        public SafetyCheckResult() {
            this.interactions = new ArrayList<>();
            this.sideEffectWarnings = new ArrayList<>();
            this.contraindicationWarnings = new ArrayList<>();
            this.riskLevel = 0;
        }

        // Getters
        public List<InteractionAlert> getInteractions() { return interactions; }
        public List<String> getSideEffectWarnings() { return sideEffectWarnings; }
        public List<String> getContraindicationWarnings() { return contraindicationWarnings; }
        public int getRiskLevel() { return riskLevel; }

        // Setters
        public void setRiskLevel(int riskLevel) { this.riskLevel = riskLevel; }

        public boolean hasWarnings() {
            return !interactions.isEmpty() || !sideEffectWarnings.isEmpty() || !contraindicationWarnings.isEmpty();
        }
    }

    /**
     * Check for drug interactions and safety issues
     */
    public SafetyCheckResult checkDrugSafety(List<String> medications, List<String> userConditions) {
        SafetyCheckResult result = new SafetyCheckResult();

        // Check for drug-drug interactions
        for (int i = 0; i < medications.size(); i++) {
            for (int j = i + 1; j < medications.size(); j++) {
                InteractionAlert interaction = checkInteraction(medications.get(i), medications.get(j));
                if (interaction != null) {
                    result.interactions.add(interaction);

                    // Update risk level based on interaction severity
                    if ("severe".equals(interaction.getSeverity()) && result.riskLevel < 2) {
                        result.setRiskLevel(2);
                    } else if ("moderate".equals(interaction.getSeverity()) && result.riskLevel < 1) {
                        result.setRiskLevel(1);
                    }
                }
            }
        }

        // Check for contraindications with user conditions
        for (String medication : medications) {
            DrugInfo drugInfo = getDrugInfo(medication);
            if (drugInfo != null) {
                for (String condition : userConditions) {
                    if (drugInfo.getContraindications().contains(condition.toLowerCase())) {
                        result.contraindicationWarnings.add(
                            medication + " is contraindicated for " + condition);
                        result.setRiskLevel(2); // High risk for contraindications
                    }
                }

                // Add serious side effect warnings
                if (!drugInfo.getSeriousSideEffects().isEmpty()) {
                    result.sideEffectWarnings.add(
                        medication + " may cause: " + String.join(", ", drugInfo.getSeriousSideEffects()));
                }
            }
        }

        return result;
    }

    /**
     * Check for interaction between two drugs
     */
    private InteractionAlert checkInteraction(String drug1, String drug2) {
        String normalizedDrug1 = drug1.toLowerCase().trim();
        String normalizedDrug2 = drug2.toLowerCase().trim();

        // Check interaction database
        List<String> interactions1 = interactionDatabase.get(normalizedDrug1);
        if (interactions1 != null && interactions1.contains(normalizedDrug2)) {
            return createInteractionAlert(drug1, drug2);
        }

        List<String> interactions2 = interactionDatabase.get(normalizedDrug2);
        if (interactions2 != null && interactions2.contains(normalizedDrug1)) {
            return createInteractionAlert(drug1, drug2);
        }

        return null;
    }

    /**
     * Create interaction alert with details
     */
    private InteractionAlert createInteractionAlert(String drug1, String drug2) {
        // In a real implementation, this would query a comprehensive drug interaction database
        // For now, we'll create sample interactions for common medications

        String severity = "moderate";
        String description = "These medications may interact.";
        String recommendation = "Consult your healthcare provider.";

        // Sample specific interactions
        if ((drug1.toLowerCase().contains("warfarin") && drug2.toLowerCase().contains("aspirin")) ||
            (drug2.toLowerCase().contains("warfarin") && drug1.toLowerCase().contains("aspirin"))) {
            severity = "severe";
            description = "Increased risk of bleeding when warfarin is combined with aspirin.";
            recommendation = "Monitor INR levels closely. Consider alternative pain relief options.";
        } else if ((drug1.toLowerCase().contains("lisinopril") && drug2.toLowerCase().contains("potassium")) ||
                   (drug2.toLowerCase().contains("lisinopril") && drug1.toLowerCase().contains("potassium"))) {
            severity = "moderate";
            description = "ACE inhibitors can increase potassium levels.";
            recommendation = "Monitor potassium levels regularly.";
        }

        return new InteractionAlert(drug1, drug2, severity, description, recommendation);
    }

    /**
     * Get drug information
     */
    public DrugInfo getDrugInfo(String drugName) {
        return drugDatabase.get(drugName.toLowerCase().trim());
    }

    /**
     * Load drug database from Firebase or local storage
     */
    private void loadDrugDatabase() {
        // Load from Firebase first, then fall back to local database
        db.collection("drug_information")
            .get()
            .addOnSuccessListener(queryDocumentSnapshots -> {
                for (QueryDocumentSnapshot document : queryDocumentSnapshots) {
                    DrugInfo drugInfo = document.toObject(DrugInfo.class);
                    drugDatabase.put(drugInfo.getName().toLowerCase(), drugInfo);
                }
                Log.d(TAG, "Loaded " + drugDatabase.size() + " drugs from Firebase");
            })
            .addOnFailureListener(e -> {
                Log.w(TAG, "Failed to load drug database from Firebase, using local data", e);
                loadLocalDrugDatabase();
            });

        // Also load local database as backup
        loadLocalDrugDatabase();
        loadLocalInteractionDatabase();
    }

    /**
     * Load local drug database (fallback)
     */
    private void loadLocalDrugDatabase() {
        // Sample drug information - in real implementation, this would be loaded from assets or database
        DrugInfo aspirin = new DrugInfo();
        aspirin.setName("aspirin");
        aspirin.setGenericName("acetylsalicylic acid");
        aspirin.getCommonSideEffects().addAll(List.of("stomach upset", "nausea", "heartburn"));
        aspirin.getSeriousSideEffects().addAll(List.of("stomach bleeding", "allergic reactions"));
        aspirin.getContraindications().addAll(List.of("peptic ulcer", "severe liver disease"));
        aspirin.getWarnings().addAll(List.of("take with food", "avoid alcohol"));
        aspirin.setCategory("pain reliever");
        aspirin.setRequiresPrescription(false);
        drugDatabase.put("aspirin", aspirin);

        DrugInfo lisinopril = new DrugInfo();
        lisinopril.setName("lisinopril");
        lisinopril.setGenericName("lisinopril");
        lisinopril.getCommonSideEffects().addAll(List.of("dry cough", "dizziness", "headache"));
        lisinopril.getSeriousSideEffects().addAll(List.of("angioedema", "kidney problems", "high potassium"));
        lisinopril.getContraindications().addAll(List.of("pregnancy", "bilateral renal artery stenosis"));
        lisinopril.getWarnings().addAll(List.of("monitor kidney function", "check potassium levels"));
        lisinopril.setCategory("ace inhibitor");
        lisinopril.setRequiresPrescription(true);
        drugDatabase.put("lisinopril", lisinopril);

        DrugInfo warfarin = new DrugInfo();
        warfarin.setName("warfarin");
        warfarin.setGenericName("warfarin sodium");
        warfarin.getCommonSideEffects().addAll(List.of("easy bruising", "bleeding"));
        warfarin.getSeriousSideEffects().addAll(List.of("major bleeding", "stroke", "skin necrosis"));
        warfarin.getContraindications().addAll(List.of("active bleeding", "pregnancy"));
        warfarin.getWarnings().addAll(List.of("regular INR monitoring", "avoid vitamin K rich foods"));
        warfarin.setCategory("anticoagulant");
        warfarin.setRequiresPrescription(true);
        drugDatabase.put("warfarin", warfarin);

        // Add more drugs as needed
        Log.d(TAG, "Loaded local drug database with " + drugDatabase.size() + " entries");
    }

    /**
     * Load local interaction database
     */
    private void loadLocalInteractionDatabase() {
        // Sample interactions
        interactionDatabase.put("warfarin", List.of("aspirin", "ibuprofen", "clopidogrel"));
        interactionDatabase.put("lisinopril", List.of("potassium", "spironolactone"));
        interactionDatabase.put("aspirin", List.of("warfarin", "ibuprofen"));

        Log.d(TAG, "Loaded interaction database");
    }

    /**
     * Get side effects for a medication
     */
    public List<String> getSideEffects(String medication) {
        DrugInfo drugInfo = getDrugInfo(medication);
        if (drugInfo != null) {
            List<String> allSideEffects = new ArrayList<>();
            allSideEffects.addAll(drugInfo.getCommonSideEffects());
            allSideEffects.addAll(drugInfo.getSeriousSideEffects());
            return allSideEffects;
        }
        return new ArrayList<>();
    }

    /**
     * Save safety check result to Firebase for analytics
     */
    public void logSafetyCheck(List<String> medications, SafetyCheckResult result) {
        Map<String, Object> logData = new HashMap<>();
        logData.put("medications", medications);
        logData.put("interaction_count", result.getInteractions().size());
        logData.put("risk_level", result.getRiskLevel());
        logData.put("has_warnings", result.hasWarnings());
        logData.put("timestamp", com.google.firebase.firestore.FieldValue.serverTimestamp());

        db.collection("safety_checks")
            .add(logData)
            .addOnSuccessListener(documentReference ->
                Log.d(TAG, "Safety check logged: " + documentReference.getId()))
            .addOnFailureListener(e ->
                Log.e(TAG, "Error logging safety check", e));
    }
}
