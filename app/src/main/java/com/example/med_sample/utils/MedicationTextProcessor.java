package com.example.med_sample.utils;

import android.content.Context;
import android.util.Log;
import android.widget.Toast;
import android.os.Handler;
import android.os.Looper;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.example.med_sample.utils.TimeUtils;
import com.example.med_sample.data.PhilippineMedicationDatabase;
import com.example.med_sample.utils.PediatricValidator;

public class MedicationTextProcessor {
    private static final String TAG = "MedicationTextProcessor";
    private static final int DEFAULT_DURATION_DAYS = 1; // Default to 1 day for conditional/as-needed medications
    private final DatabaseReference dbRef;
    private final String userId;
    private final Context context;
    private final PhilippineMedicationDatabase medicationDatabase;
    private final PediatricValidator pediatricValidator;

    public MedicationTextProcessor(Context context, String userId) {
        this.context = context;
        this.userId = userId;
        this.dbRef = FirebaseDatabase.getInstance().getReference("users")
                .child(userId)
                .child("medicine_schedule");
        this.medicationDatabase = PhilippineMedicationDatabase.getInstance(context);
        this.pediatricValidator = new PediatricValidator(context);
    }
    
    /**
     * Helper method to show Toast messages for remote debugging
     * Uses Handler to ensure it runs on UI thread
     */
    private void showToast(String message) {
        if (context != null) {
            new Handler(Looper.getMainLooper()).post(() -> {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
            });
        }
    }    public void processAndScheduleMedications(String text) {
        if (text == null || text.isEmpty()) {
            Log.e(TAG, "Empty text provided");
            return;
        }

        if (userId == null || userId.isEmpty()) {
            Log.e(TAG, "Invalid user ID");
            return;
        }

        try {
            Log.d(TAG, "=== PROCESSING SCANNED TEXT ===");
            Log.d(TAG, "Full text: " + text);
            
            // * Clean up garbled OCR text before processing
            text = cleanGarbledOcrText(text);
            Log.d(TAG, "Cleaned text: " + text);

            // NEW: Pre-process multi-line text to group related medication information
            String[] groupedMedications = preprocessMultiLineText(text);
            int processedCount = 0;
            int skippedCount = 0;

            for (String medicationGroup : groupedMedications) {
                if (medicationGroup.trim().isEmpty()) continue;

                MedicationInfo info = parseMedicationLine(medicationGroup);
                if (info != null) {
                    // * VALIDATION: Ensure duration is valid before scheduling (prevent 0 duration)
                    if (info.duration <= 0) {
                        Log.w(TAG, "⚠️ Medication has invalid duration (" + info.duration + "), correcting: " + info.name);
                        showToast("⚠️ Invalid duration: " + info.duration);
                        // Re-check if it's vitamin to apply correct default (check original text too)
                        String originalGroup = medicationGroup;
                        boolean isVitamin = isVitaminMedication(originalGroup) || isVitaminMedication(info.name);
                        if (isVitamin) {
                            info.duration = 7;
                            Log.d(TAG, "✓ Corrected vitamin duration to 7 days");
                            showToast("✓ Vitamin: Corrected to 7 days");
                        } else if (info.isConditional) {
                            info.duration = 1;
                            Log.d(TAG, "✓ Corrected conditional medication duration to 1 day");
                            showToast("✓ Conditional: Corrected to 1 day");
                        } else {
                            info.duration = DEFAULT_DURATION_DAYS;
                            Log.d(TAG, "✓ Corrected medication duration to " + DEFAULT_DURATION_DAYS + " day(s)");
                            showToast("✓ Corrected to " + DEFAULT_DURATION_DAYS + " day");
                        }
                    }
                    
                    // * FINAL CHECK: If vitamin detected anywhere, force 7 days (unless conditional)
                    boolean isVitaminFinal = isVitaminMedication(medicationGroup) || isVitaminMedication(info.name);
                    if (isVitaminFinal && !info.isConditional && info.duration != 7) {
                        Log.w(TAG, "⚠️ Final check: Vitamin detected but duration is " + info.duration + ", forcing to 7 days");
                        info.duration = 7;
                        showToast("✓ Vitamin: Final check - Set to 7 days");
                    }
                    
                    Log.d(TAG, "✓ Processing medication: " + info.name + " " + info.intakeSchedule + " for " + info.duration + " days");
                    if (isVitaminFinal) {
                        showToast("Processing vitamin: " + info.name + " (" + info.duration + " days)");
                    }
                    scheduleMedicationUnified(info);
                    processedCount++;
                } else {
                    Log.d(TAG, "✗ Skipped: " + medicationGroup.trim());
                    skippedCount++;
                }
            }

            Log.d(TAG, "=== PROCESSING SUMMARY ===");
            Log.d(TAG, "Total medication groups: " + groupedMedications.length);
            Log.d(TAG, "Medications processed: " + processedCount);
            Log.d(TAG, "Groups skipped: " + skippedCount);
            Log.d(TAG, "===============================");

            // SAFETY NET: If nothing got scheduled, try a robust single-pass extractor on full text
            if (processedCount == 0) {
                Log.w(TAG, "No medications parsed via grouping. Attempting robust fallback extractor...");
                MedicationInfo fallback = extractFromFullText(text);
                if (fallback != null) {
                    Log.d(TAG, "Fallback succeeded. Scheduling: " + fallback.name + " - " + fallback.intakeSchedule);
                    scheduleMedicationUnified(fallback);
                } else {
                    Log.w(TAG, "Fallback extractor also failed to detect medication instruction.");
                }
            }

        } catch (Exception e) {
            Log.e(TAG, "Error processing medications", e);
            throw new RuntimeException("Failed to process medications: " + e.getMessage());
        }
    }

    /**
     * Robust single-pass extractor to handle long, noisy full-prescription strings.
     */
    private MedicationInfo extractFromFullText(String text) {
        if (text == null) return null;
        String lower = text.toLowerCase();

        // * PRIORITY 1: Check for common medication names and vitamins FIRST (before requiring suffixes)
        // This allows detection of medications without standard suffixes like "ascorbic acid", "tiki-tiki"
        // * Added: ORS, Erceflora, Cefine for detection
        String commonMedPattern = "(?i)\\b(ascorbic\\s+acid|ascorbic|tiki-tiki|ceelin|cefuroxime|cefixime|paracetamol|aspirin|ibuprofen|acetaminophen|azithromycin|cefalexin|penicillin|amoxicillin|metformin|loratadine|cetirizine|montelukast|ambroxol|salbutamol|albuterol|ferrous|vitamin|multivitamin|ORS|Erceflora|erceflora|Cefine|cefine)\\b";
        Matcher commonMedMatcher = Pattern.compile(commonMedPattern).matcher(lower);
        boolean hasCommonMed = commonMedMatcher.find();
        // * Store detected medication name for fallback if cleanMedicationName() strips it
        String detectedCommonMed = hasCommonMed ? commonMedMatcher.group(1) : null;
        
        // * PRIORITY 2: Check for vitamin keywords in original text
        boolean isVitaminInOriginal = isVitaminMedication(text);
        
        // * PRIORITY 3: Check for dosage + frequency (indicates medication even without suffix)
        boolean hasDosage = lower.matches(".*\\d+\\s*(mg|ml|mcg|g|tablet|tablets|capsule|capsules|tab|tabs|cap|caps|drop|drops)\\b.*");
        boolean hasFrequency = lower.matches(".*\\b(once|twice|thrice|three times|two times|one time|\\d+ times?|\\d+x|daily|day|morning|evening|night|bedtime|bid|tid|qid|qd|od|hs|prn)\\b.*");
        
        // * If no common med, vitamin, or dosage+frequency found, try medication suffix patterns as fallback
        int start = -1;
        String tail = lower;
        String leading = "";
        String dosage = "";
        
        if (hasCommonMed) {
            // Use common medication as anchor
            start = commonMedMatcher.start();
            tail = lower.substring(start);
            Matcher doseMatcher = Pattern.compile("(?i)^([^\n]*?)(?:\\s(\\d+\\s*(?:mg|ml|mcg|g|tablet|tablets|capsule|capsules|tab|tabs|cap|caps|drop|drops)(?:\\/\\d+\\s*(?:mg|ml))?))?").matcher(tail);
            if (doseMatcher.find()) {
                leading = doseMatcher.group(1) != null ? doseMatcher.group(1).trim() : "";
                dosage = doseMatcher.group(2) != null ? doseMatcher.group(2).trim() : "";
            }
        } else if (hasDosage && hasFrequency) {
            // Even without suffix match, if dosage and frequency exist, try to extract
            // Find the first occurrence of dosage pattern
            Matcher dosageAnchor = Pattern.compile("(?i)\\b(\\d+\\s*(?:mg|ml|mcg|g|tablet|tablets|capsule|capsules|tab|tabs|cap|caps|drop|drops))\\b").matcher(lower);
            if (dosageAnchor.find()) {
                start = Math.max(0, dosageAnchor.start() - 50); // Look 50 chars before dosage
                tail = lower.substring(start);
                dosage = dosageAnchor.group(1).trim();
                // Try to find medication name before dosage
                Pattern nameBeforeDosage = Pattern.compile("(?i)([a-z][a-z\\s-]{2,30}?)\\s+" + Pattern.quote(dosage));
                Matcher nameMatcher = nameBeforeDosage.matcher(tail);
                if (nameMatcher.find()) {
                    leading = nameMatcher.group(1).trim();
                }
            }
        } else {
            // Fallback: Try medication suffix patterns (original behavior)
            Matcher medMatcher = Pattern.compile("(?i)\\b([a-z][a-z-]{2,}(cillin|mycin|oxin|pril|sartan|statin|zole|phen|codone|morphine|amine|steroid|zepam|pam|fen|lol|ide|azole|ine|ol|al|ium|ate|butamol|tirizine|fixime|uroxime|acid|ceflora|ors))\\b").matcher(lower);
            if (!medMatcher.find()) {
                // * If still no match and no dosage+frequency, return null
                if (!hasDosage || !hasFrequency) {
                    return null;
                }
            } else {
                start = medMatcher.start();
                tail = lower.substring(start);
                Matcher doseMatcher = Pattern.compile("(?i)^([^\n]*?)(?:\\s(\\d+\\s*(?:mg|ml|mcg|g|tablet|tablets|capsule|capsules|tab|tabs|cap|caps|drop|drops)(?:\\/\\d+\\s*(?:mg|ml))?))?)").matcher(tail);
                if (doseMatcher.find()) {
                    leading = doseMatcher.group(1) != null ? doseMatcher.group(1).trim() : "";
                    dosage = doseMatcher.group(2) != null ? doseMatcher.group(2).trim() : "";
                }
            }
        }
        
        if (start < 0) {
            // If we couldn't find a starting point, try to extract from beginning
            start = 0;
            tail = lower;
        }

        // Detect frequency anywhere after the medication name
        String freq = determineFrequency(tail, tail);

        // Check for conditional medication
        ConditionalNote conditionalNote = isConditionalMedication(text);
        boolean isConditional = conditionalNote.isConditional;

        // Extract and check cleaned name
        MedicationInfo info = new MedicationInfo();
        String medName = "";
        if (start >= 0 && start < lower.length()) {
            medName = lower.substring(start, Math.min(lower.length(), start + Math.max(leading.length(), 60))).trim();
            if (medName.isEmpty() && !leading.isEmpty()) {
                medName = leading;
            }
        }
        if (medName.isEmpty() && !leading.isEmpty()) {
            medName = leading;
        }
        medName = cleanMedicationName((medName + (dosage.isEmpty() ? "" : (" " + dosage))).trim());
        
        // * FALLBACK: If cleanMedicationName() stripped the name but we detected a common medication, use it
        if (medName.isEmpty() && detectedCommonMed != null && !detectedCommonMed.isEmpty()) {
            // Capitalize first letter of detected medication
            medName = detectedCommonMed.substring(0, 1).toUpperCase() + detectedCommonMed.substring(1).toLowerCase();
            // If dosage was found, append it
            if (!dosage.isEmpty()) {
                medName = medName + " " + dosage;
            }
            Log.d(TAG, "Fallback: Using detected common medication name: '" + medName + "'");
        }
        
        boolean isVitaminInCleaned = isVitaminMedication(medName);
        
        // Check BOTH original text and cleaned name
        boolean isVitamin = isVitaminInOriginal || isVitaminInCleaned;
        if (isVitamin) {
            showToast("✓ Vitamin detected: " + (medName.isEmpty() ? "in text" : medName));
        }

        // 7) Parse duration from whole text (for conditional: 1 day, for vitamins: 7 days, regular: 1 day)
        int durationDays = parseDuration(tail, isConditional, isVitamin);
        if (medName.isEmpty()) return null;
        
        // * FORCE VITAMIN DURATION: If vitamin detected, ensure duration is 7 days (unless conditional)
        if (isVitamin && !isConditional) {
            if (durationDays != 7) {
                Log.w(TAG, "⚠️ Vitamin detected but duration is " + durationDays + " days, forcing to 7 days");
                durationDays = 7;
                showToast("✓ Vitamin: Set duration to 7 days");
            } else {
                showToast("✓ Vitamin: 7 days duration confirmed");
            }
        }
        
        // * VALIDATION: Ensure duration is never 0 (critical for scheduling)
        if (durationDays <= 0) {
            Log.w(TAG, "⚠️ Invalid duration (" + durationDays + ") from extractFromFullText for: '" + medName + "'");
            showToast("⚠️ Invalid duration: " + durationDays);
            if (isVitamin) {
                durationDays = 7; // * Force vitamins to 7 days
                Log.d(TAG, "✓ Corrected vitamin duration to 7 days");
                showToast("✓ Vitamin: Corrected to 7 days");
            } else if (isConditional) {
                durationDays = 1; // * Force conditional to 1 day
                Log.d(TAG, "✓ Corrected conditional medication duration to 1 day");
                showToast("✓ Conditional: Corrected to 1 day");
            } else {
                durationDays = DEFAULT_DURATION_DAYS; // * Force regular medications to 1 day default
                Log.d(TAG, "✓ Corrected medication duration to " + DEFAULT_DURATION_DAYS + " day(s)");
                showToast("✓ Corrected to " + DEFAULT_DURATION_DAYS + " day");
            }
        }
        
        info.name = medName;
        info.intakeSchedule = freq.contains("for") ? freq : (freq + " for " + durationDays + " days");
        info.duration = durationDays;
        
        // * Toast message for vitamin detection and duration
        if (isVitamin) {
            Log.d(TAG, "✓ VITAMIN DETECTED (extractFromFullText) - Medication: '" + medName + "', Duration: " + durationDays + " days");
            showToast("Vitamin: " + medName + " - " + durationDays + " days");
        }
        
        return info;
    }
    
    /**
     * * Clean up garbled OCR text to make it parseable
     */
    private String cleanGarbledOcrText(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        
        String cleaned = text;
        
        // * Fix drug name duplications (generalized patterns)
        cleaned = cleaned.replaceAll("(?i)\\bamoxicillin(?:cillin)+\\b", "Amoxicillin");
        cleaned = cleaned.replaceAll("(?i)\\bparacetamol(?:tamol)+\\b", "Paracetamol");
        
        // * Fix OCR misread: Opening parenthesis "(" misread as "c"
        // Pattern: "c-[word]-[word]" -> "[word]-[word]" (e.g., "c-tiki-tiki" -> "tiki-tiki")
        cleaned = cleaned.replaceAll("(?i)\\bc-([a-z]+-[a-z]+)\\b", "$1");
        // Also handle "c-ceelin" -> "ceelin" or "(ceelin)"
        cleaned = cleaned.replaceAll("(?i)\\bc-([a-z]+)\\b(?![a-z-])", "$1");
        // Fix "c-ceelin" -> "(ceelin)" when it appears in brand name context
        cleaned = cleaned.replaceAll("(?i)\\bc-ceelin\\b", "(ceelin)");
        
        // * Normalize common OCR misspellings to canonical medication tokens
        // cefixime variants
        cleaned = cleaned.replaceAll("(?i)\\b(cefixme|cefixim|cefixine|cefixin)\\b", "cefixime");
        // erceflora variants (including leading ece-)
        cleaned = cleaned.replaceAll("(?i)\\b(eceflora|erceflor|erceflra)\\b", "erceflora");

        // * Fix temperature symbols
        cleaned = cleaned.replaceAll(">\\s*37\\.6°C°C", "> 37.6°C");
        cleaned = cleaned.replaceAll("37\\.6°C°C", "37.6°C");
        
        // * Fix common garbled patterns
        cleaned = cleaned.replaceAll("(?i)\\bAge:\\s*lylo\\b", ""); // Remove erroneous age
        cleaned = cleaned.replaceAll("(?i)\\bGender:\\s*malt\\b", "Gender: male");
        
        // * Normalize line endings and collapse intra-line spaces while preserving newlines
        cleaned = cleaned.replaceAll("\r\n?", "\n");
        // Collapse spaces and tabs but DO NOT remove newlines (use unicode for vertical tab)
        cleaned = cleaned.replaceAll("[\\t\\f\\u000B\\r ]+", " ");
        // Trim spaces around newlines
        cleaned = cleaned.replaceAll("\n +", "\n");
        cleaned = cleaned.replaceAll(" +\n", "\n");
        // Collapse multiple blank lines
        cleaned = cleaned.replaceAll("\n{2,}", "\n");
        
        Log.d(TAG, "OCR text cleaned: '" + text + "' -> '" + cleaned + "'");
        return cleaned.trim();
    }

    /**
     * NEW: Pre-processes multi-line text to intelligently group related medication information
     * Handles cases where medication name and frequency are on separate lines
     * Also parses multiple medications where each group represents a different medication
     */
    private String[] preprocessMultiLineText(String text) {
        String[] lines = text.split("\n");
        java.util.List<String> medicationGroups = new java.util.ArrayList<>();

        Log.d(TAG, "=== MULTI-LINE PREPROCESSING ===");
        Log.d(TAG, "Input lines: " + lines.length);

        String currentGroup = "";
        boolean hasIncompleteMedication = false;
        String lastDetectedMedication = ""; // * Track last medication name to detect new medications

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                // Empty line - finalize current group if any
                if (!currentGroup.isEmpty()) {
                    medicationGroups.add(currentGroup.trim());
                    Log.d(TAG, "Group finalized by empty line: '" + currentGroup.trim() + "'");
                    currentGroup = "";
                    hasIncompleteMedication = false;
                    lastDetectedMedication = "";
                }
                continue;
            }

            String lowerLine = line.toLowerCase();

            // * Detect medication name in this line
            String detectedMedication = extractMedicationNameFromLine(lowerLine);
            boolean isNewMedication = !detectedMedication.isEmpty() && 
                                    !detectedMedication.equals(lastDetectedMedication) &&
                                    !lastDetectedMedication.isEmpty();

            // Check if this line has medication name/dosage info
            boolean hasMedicationInfo = hasMedicationNameOrDosage(lowerLine);

            // Check if this line has frequency/instruction info
            boolean hasFrequencyInfo = hasFrequencyOrInstructions(lowerLine);
            
            // * Check if line contains "Sig:" - this often marks start of new medication instructions
            boolean hasSigMarker = lowerLine.contains("sig:");

            Log.d(TAG, "Line " + (i+1) + ": '" + line + "' -> Med:" + hasMedicationInfo + " Freq:" + hasFrequencyInfo + 
                  " DetectedMed:" + detectedMedication + " NewMed:" + isNewMedication);

            // * If we detect a new distinct medication name, finalize previous group
            if (isNewMedication && !currentGroup.isEmpty()) {
                medicationGroups.add(currentGroup.trim());
                Log.d(TAG, "New medication detected - finalized previous group: '" + currentGroup.trim() + "'");
                currentGroup = "";
                hasIncompleteMedication = false;
            }

            if (hasMedicationInfo && !hasFrequencyInfo) {
                // This line has medication info but no frequency - might be incomplete
                if (!currentGroup.isEmpty() && !isNewMedication) {
                    // Previous group exists, finalize it first (unless this is continuation of same med)
                    medicationGroups.add(currentGroup.trim());
                    Log.d(TAG, "Previous group finalized: '" + currentGroup.trim() + "'");
                    currentGroup = "";
                }
                currentGroup = line;
                hasIncompleteMedication = true;
                lastDetectedMedication = detectedMedication;
                Log.d(TAG, "Started new medication group: '" + line + "'");

            } else if (hasFrequencyInfo && hasIncompleteMedication) {
                // This line has frequency info and we have an incomplete medication
                currentGroup += " " + line;
                medicationGroups.add(currentGroup.trim());
                Log.d(TAG, "Completed medication group: '" + currentGroup.trim() + "'");
                currentGroup = "";
                hasIncompleteMedication = false;
                lastDetectedMedication = "";

            } else if (hasMedicationInfo && hasFrequencyInfo) {
                // Complete medication info on one line
                if (!currentGroup.isEmpty() && !isNewMedication) {
                    medicationGroups.add(currentGroup.trim());
                    Log.d(TAG, "Previous group finalized: '" + currentGroup.trim() + "'");
                }
                medicationGroups.add(line);
                Log.d(TAG, "Complete medication on one line: '" + line + "'");
                currentGroup = "";
                hasIncompleteMedication = false;
                lastDetectedMedication = detectedMedication;

            } else if (hasSigMarker && !currentGroup.isEmpty()) {
                // * Sig: marker found - likely start of new medication instructions
                // Finalize current group and start new one with Sig: line
                medicationGroups.add(currentGroup.trim());
                Log.d(TAG, "Sig: marker found - finalized previous group: '" + currentGroup.trim() + "'");
                currentGroup = line;
                hasIncompleteMedication = true;
                lastDetectedMedication = "";

            } else if (hasFrequencyInfo && !hasMedicationInfo && currentGroup.isEmpty()) {
                // Standalone frequency line without context - treat as separate item
                medicationGroups.add(line);
                Log.d(TAG, "Standalone frequency line: '" + line + "'");

            } else {
                // Other cases - append to current group or start new one
                if (currentGroup.isEmpty()) {
                    currentGroup = line;
                    Log.d(TAG, "Started new group: '" + line + "'");
                } else {
                    currentGroup += " " + line;
                    Log.d(TAG, "Appended to current group: '" + currentGroup + "'");
                }
            }
        }

        // Finalize any remaining group
        if (!currentGroup.isEmpty()) {
            medicationGroups.add(currentGroup.trim());
            Log.d(TAG, "Final group added: '" + currentGroup.trim() + "'");
        }

        Log.d(TAG, "Total medication groups created: " + medicationGroups.size());
        for (int i = 0; i < medicationGroups.size(); i++) {
            Log.d(TAG, "Group " + (i+1) + ": '" + medicationGroups.get(i) + "'");
        }
        Log.d(TAG, "===============================");

        return medicationGroups.toArray(new String[0]);
    }
    
    /**
     * * Extract medication name from a line to detect when a new medication appears
     */
    private String extractMedicationNameFromLine(String line) {
        if (line == null || line.trim().isEmpty()) {
            return "";
        }
        
        // * Try to find medication token using common patterns
        // * Added: uroxime (for cefuroxime), acid (for ascorbic acid)
        Pattern medTokenPattern = Pattern.compile("(?i)\\b([a-z][a-z-]{2,}(?:cillin|mycin|oxin|pril|sartan|statin|zole|phen|codone|morphine|amine|steroid|zepam|pam|fen|lol|ide|azole|ine|ol|al|ium|ate|butamol|tirizine|fixime|uroxime|acid|ceflora|ors))\\b");
        Matcher medMatcher = medTokenPattern.matcher(line);
        if (medMatcher.find()) {
            return medMatcher.group(1).toLowerCase();
        }
        
        // * Also check for common medication names without standard suffixes
        // * Added: ascorbic acid, tiki-tiki (and OCR variant c-tiki-tiki), ceelin, cefuroxime
        // * Added: ORS, Erceflora, Cefine for detection
        Pattern commonMedsPattern = Pattern.compile("(?i)\\b(ferrous|ascorbic\\s+acid|ascorbic|paracetamol|aspirin|ibuprofen|vitamin|multivitamin|cetirizine|loratadine|montelukast|ambroxol|azithromycin|salbutamol|albuterol|cefuroxime|cefixime|tiki-tiki|c-tiki-tiki|ceelin|ORS|Erceflora|erceflora|Cefine|cefine)\\b");
        Matcher commonMatcher = commonMedsPattern.matcher(line);
        if (commonMatcher.find()) {
            return commonMatcher.group(1).toLowerCase();
        }
        
        return "";
    }

    /**
     * Enhanced method to detect if a line contains medication name or dosage information
     * * Strengthened pattern matching to reliably identify when a new medication name appears
     */
    private boolean hasMedicationNameOrDosage(String line) {
        // Check for dosage patterns
        boolean hasDosage = line.matches(".*\\d+\\s*(mg|ml|mcg|microgram|gram|g|tablet|tablets|capsule|capsules|tab|tabs|cap|caps|drop|drops|tsp|tbsp|teaspoon|tablespoon|cc|iu|unit|units)\\b.*");

        // * Enhanced medication name patterns - more specific to catch distinct medications
        // Check for medication suffix patterns (more reliable for distinct medication detection)
        // * Added: uroxime (for cefuroxime), acid (for ascorbic acid)
        boolean hasMedicationPattern = line.matches(".*\\b[a-z]+(?:cillin|mycin|oxin|pril|sartan|statin|stat|zole|phen|codone|morphine|amine|steroid|zepam|pam|fen|lol|ide|azole|ine|ol|al|ium|ate|butamol|tirizine|fixime|uroxime|acid|ceflora|ors)\\b.*");

        // * Check for common medication names (explicit list for better detection)
        // * Added: ascorbic acid, tiki-tiki (and OCR variant c-tiki-tiki), ceelin
        // * Added: ORS, Erceflora, Cefine for detection
        boolean hasCommonMedName = line.matches(".*\\b(paracetamol|amoxicillin|aspirin|ibuprofen|acetaminophen|azithromycin|cefalexin|cefuroxime|cefixime|penicillin|amoxicillin|metformin|loratadine|cetirizine|montelukast|ambroxol|salbutamol|albuterol|ferrous|ascorbic\\s+acid|ascorbic|vitamin|multivitamin|tiki-tiki|c-tiki-tiki|ceelin|ORS|Erceflora|erceflora|Cefine|cefine)\\b.*");

        // Check for medication keywords
        boolean hasMedicationKeywords = line.matches(".*(\\bmedication\\b|\\bdrug\\b|\\bprescription\\b|\\bpill\\b|\\bsupplement\\b|\\bvitamin\\b|\\bantibiotic\\b|\\bpainkillers?\\b|\\bmedicine\\b|\\bnebule\\b|\\bdrops\\b|\\bsachet\\b).*");

        // Check for colon-separated medication names (common in prescriptions)
        // * But exclude patient info like "Name:", "Age:", "Date:"
        boolean hasColonFormat = line.matches(".*\\b(?!name|age|gender|weight|date|patient|medications?)[a-z]+\\s*:\\s*.*");

        return hasDosage || hasMedicationPattern || hasCommonMedName || hasMedicationKeywords || hasColonFormat;
    }

    /**
     * Enhanced method to detect if a line contains frequency or instruction information
     */
    private boolean hasFrequencyOrInstructions(String line) {
        // Check for frequency patterns (enhanced for prescription samples)
        boolean hasFrequency = line.matches(".*(\\b(once|twice|thrice|three times|two times|1x|2x|3x|4x)\\b|\\b(daily|day|days)\\b|\\b(morning|evening|night|noon|bedtime)\\b|\\btimes?\\s+(a\\s+)?day\\b|\\bper\\s+day\\b|\\btimes\\s+daily\\b|\\bevery\\s+\\d+\\s+hour|\\bevery\\s+\\d+\\s+hours?\\b).*");

        // Check for medical instruction terms (enhanced for prescription samples)
        // * Include all medical abbreviations (OD, BD, BID, TID, QID, QD, HS, PRN)
        boolean hasInstructions = line.matches(".*(\\btake\\b|\\bconsume\\b|\\bapply\\b|\\buse\\b|\\badminister\\b|\\binject\\b|\\binhale\\b|\\bswallow\\b|\\bchew\\b|\\bdissolve\\b|\\bnebulize\\b|\\bgive\\b|\\bmix\\b|\\bas\\s+needed\\b|\\bp\\.r\\.n\\b|\\ba\\.c\\b|\\bp\\.c\\b|\\bb\\.i\\.d\\b|\\bt\\.i\\.d\\b|\\bq\\.d\\b|\\bq\\.i\\.d\\b|\\bo\\.d\\b|\\bb\\.d\\b|\\bh\\.s\\b|\\bprn\\b|\\bac\\b|\\bpc\\b|\\bbid\\b|\\btid\\b|\\bqd\\b|\\bqid\\b|\\bod\\b|\\bbd\\b|\\bhs\\b).*");

        // Check for meal timing
        boolean hasMealTiming = line.matches(".*(\\bbefore meal|\\bafter meal|\\bwith food|\\bon empty stomach|\\bbefore eating|\\bafter eating|\\bafter meals\\b).*");

        // Check for duration (enhanced for prescription samples)
        boolean hasDuration = line.matches(".*(\\bfor\\s+\\d+|\\d+\\s+(day|days|week|weeks|month|months)\\b|\\bcourse\\s+of|\\btreatment\\s+period|\\bfor\\s+\\d+\\s+days?\\b|\\bfor\\s+\\d+\\s+weeks?\\b).*");

        // Check for specific prescription patterns
        boolean hasPrescriptionPatterns = line.matches(".*(\\bby mouth\\b|\\bby month\\b|\\bas tolerated\\b|\\bin\\s+\\d+ml\\b|\\bsachet\\b).*");

        return hasFrequency || hasInstructions || hasMealTiming || hasDuration || hasPrescriptionPatterns;
    }

    private static class MedicationInfo {
        String name;
        String intakeSchedule; // Changed to use full intake schedule like "thrice a day"
        int duration; // in days
        boolean isPediatric = false;
        String category = "";
        boolean isConditional = false; // * Indicates if medication is conditional (e.g., "if temperature > 38°C")
        String conditionalNote = ""; // * Stores the conditional condition if detected
    }    private MedicationInfo parseMedicationLine(String line) {
        String originalLine = line;
        line = line.toLowerCase().trim();

        if (line.isEmpty()) return null;

        // ENHANCED: Use the smart filter but be more lenient for grouped text
        if (!isMedicationInstruction(line)) {
            Log.d(TAG, "Skipping non-medication text: " + originalLine);
            return null;
        }

        MedicationInfo info = new MedicationInfo();

        // * PRIORITY: Check for vitamins in ORIGINAL text BEFORE name cleaning
        // This ensures we catch vitamins even if name cleaning removes "vitamin" keywords
        boolean isVitaminInOriginalText = isVitaminMedication(originalLine);
        if (isVitaminInOriginalText) {
            Log.d(TAG, "✓ VITAMIN detected in ORIGINAL text: '" + originalLine + "'");
            // Show Toast for remote debugging
            showToast("✓ Vitamin detected in original text");
        }

        // ENHANCED APPROACH: Better parsing for grouped medication text
        // Handle cases where medication name and frequency were on separate lines but now combined

        String medNamePart = line;
        String frequencyPart = "";

        // Find frequency patterns and split accordingly (broadened to include Nx forms)
        Pattern frequencyPattern = Pattern.compile("\\b(once|twice|thrice|three times|two times|one time|\\d+ times?|\\d+x)\\s+(a\\s+)?(day|daily)\\b");
        Matcher freqMatcher = frequencyPattern.matcher(line);

        // Try to locate the medication token first (more reliable in long lines)
        // * Added: uroxime (for cefuroxime), acid (for ascorbic acid)
        int medStartIndex = -1;
        Matcher medTokenMatcher = Pattern.compile("(?i)\\b([a-z][a-z-]{2,}(cillin|mycin|oxin|pril|sartan|statin|zole|phen|codone|morphine|amine|steroid|zepam|pam|fen|lol|ide|azole|ine|ol|al|ium|ate|butamol|tirizine|fixime|uroxime|acid|ceflora|ors))\\b").matcher(line);
        if (medTokenMatcher.find()) {
            medStartIndex = medTokenMatcher.start();
        }

        // Prefer anchoring around the detected medication token; otherwise, instruction verbs
        if (medStartIndex >= 0) {
            medNamePart = line.substring(medStartIndex).trim();
            frequencyPart = line.substring(medStartIndex).trim();
        } else {
            Pattern instructionAnchor = Pattern.compile("\\b(take|give|administer|apply|use|consume|inject|inhale|swallow|chew|dissolve|nebulize)\\b");
            Matcher anchorMatcher = instructionAnchor.matcher(line);
            if (anchorMatcher.find()) {
                int ix = anchorMatcher.end();
                medNamePart = line.substring(ix).trim();
                frequencyPart = line.substring(ix).trim();
            } else if (freqMatcher.find()) {
            // Split at the frequency pattern
            medNamePart = line.substring(0, freqMatcher.start()).trim();
            frequencyPart = freqMatcher.group().trim();
            } else {
            // Look for simpler patterns including medical instructions
            Pattern simpleFreq = Pattern.compile("\\b(daily|day|morning|evening|night|bedtime|take|consume|apply|use|before meal|after meal|with food|bid|tid|qd)\\b");
            Matcher simpleMatcher = simpleFreq.matcher(line);
            if (simpleMatcher.find()) {
                int splitIndex = simpleMatcher.start();
                medNamePart = line.substring(0, splitIndex).trim();
                frequencyPart = line.substring(splitIndex).trim();
            }
            }
        }

        // Extract medication name - clean up any residual dosage info that might be mixed in
        info.name = cleanMedicationName(medNamePart);
        if (info.name.isEmpty()) {
            // Fallback: extract medication name directly from the full line
            String fallbackName = extractMedicationNameFromFullLine(line);
            if (!fallbackName.isEmpty()) {
                info.name = fallbackName;
            }
        }
        // * OPTIMIZED: Fast check if name looks like instructions (use contains instead of regex)
        if (!info.name.isEmpty()) {
            String lowerName = info.name.toLowerCase();
            // Fast check: starts with digit or contains common instruction words
            boolean looksLikeInstruction = (info.name.length() > 0 && Character.isDigit(info.name.charAt(0))) ||
                lowerName.contains("by mouth") || lowerName.contains("mix") || 
                lowerName.contains("give") || lowerName.contains("take") || 
                lowerName.contains("administer") || lowerName.contains("nebulize");
            
            if (looksLikeInstruction) {
                // Quick check for simple medication names first (faster than full extraction)
                String lowerOriginal = originalLine.toLowerCase();
                if (lowerOriginal.contains("ors")) {
                    info.name = "ORS";
                } else if (lowerOriginal.contains("erceflora")) {
                    info.name = "Erceflora";
                } else if (lowerOriginal.contains("cefixime")) {
                    info.name = "Cefixime";
                } else {
                    // Only do expensive extraction if simple check didn't work
                    String retry = extractMedicationNameFromLine(lowerOriginal);
                    if (retry != null && !retry.isEmpty()) {
                        info.name = retry.substring(0, 1).toUpperCase() + retry.substring(1);
                    }
                }
            }
        }
        if (info.name.isEmpty()) {
            Log.d(TAG, "Could not extract valid medication name from: " + originalLine);
            return null;
        }
        
        // * ENHANCEMENT: Extract dosage from Sig: instructions if not already in medication name
        // Check if medication name doesn't have dosage number but Sig: instructions contain dosage
        // Allow form words (nebule, drops) but check if dosage number is missing
        boolean hasDosageNumber = info.name.matches(".*\\d+\\s*(mg|ml|mcg|g|microgram|gram|nebule|nebules|drop|drops|tablet|tablets|capsule|capsules).*");
        if (!hasDosageNumber) {
            // Try to extract dosage from Sig: instructions
            Pattern sigPattern = Pattern.compile("(?i)(?:sig|signature)\\s*:\\s*(.+?)(?=\\s+(?:sig|signature)\\s*:|$)", Pattern.DOTALL);
            Matcher sigMatcher = sigPattern.matcher(originalLine);
            if (sigMatcher.find()) {
                String sigInstructions = sigMatcher.group(1).trim();
                Log.d(TAG, "Checking Sig: instructions for dosage: '" + sigInstructions + "'");
                
                // Look for dosage patterns in Sig: instructions (e.g., "nebulize 1 nebule", "100mg/ml", "500mg")
                // * Pattern for nebule formats (e.g., "1 nebule", "nebulize 1 nebule")
                Pattern sigNebulePattern = Pattern.compile("(?i)\\b(nebulize\\s+)?(\\d+)\\s+(nebule|nebules)\\b");
                Matcher sigNebuleMatcher = sigNebulePattern.matcher(sigInstructions);
                
                // Pattern for standard dosages (mg/ml formats)
                Pattern sigDosagePattern = Pattern.compile("(?i)\\b(\\d+\\s*(?:mg|ml|mcg|g|microgram|gram)(?:\\/\\d+\\s*(?:mg|ml))?)\\b");
                Matcher sigDosageMatcher = sigDosagePattern.matcher(sigInstructions);
                
                // Pattern for form + dosage (e.g., "drops 100mg/ml")
                Pattern sigFormDosagePattern = Pattern.compile("(?i)\\b(drops?|tablets?|capsules?|caps?|tabs?)\\s+(\\d+\\s*(?:mg|ml|mcg|g)(?:\\/\\d+\\s*(?:mg|ml))?)\\b");
                Matcher sigFormDosageMatcher = sigFormDosagePattern.matcher(sigInstructions);
                
                if (sigNebuleMatcher.find()) {
                    // * Found nebule format - check if name already has "nebule" form word
                    String nebuleNumber = sigNebuleMatcher.group(2);
                    String nebuleForm = sigNebuleMatcher.group(3).toLowerCase();
                    if (info.name.toLowerCase().contains("nebule")) {
                        // Name already has "nebule", just add the number
                        info.name = info.name + " " + nebuleNumber;
                    } else {
                        // Add both number and form
                        String nebuleDosage = nebuleNumber + " " + nebuleForm;
                        info.name = info.name + " " + nebuleDosage;
                    }
                    Log.d(TAG, "Added nebule dosage from Sig: to medication name: '" + info.name + "'");
                } else if (sigDosageMatcher.find()) {
                    String dosage = sigDosageMatcher.group(1).trim();
                    info.name = info.name + " " + dosage;
                    Log.d(TAG, "Added dosage from Sig: to medication name: '" + info.name + "'");
                } else if (sigFormDosageMatcher.find()) {
                    String form = sigFormDosageMatcher.group(1).toLowerCase();
                    String dosage = sigFormDosageMatcher.group(2).trim();
                    // Check if name already has the form word
                    if (info.name.toLowerCase().contains(form)) {
                        info.name = info.name + " " + dosage;
                    } else {
                        info.name = info.name + " " + form + " " + dosage;
                    }
                    Log.d(TAG, "Added form + dosage from Sig: to medication name: '" + info.name + "'");
                }
            }
        }
        
        // Validate medication name against Philippine database
        PhilippineMedicationDatabase.MedicationInfo dbMedication = medicationDatabase.findMedicationByName(info.name);
        if (dbMedication != null) {
            // Use database information for better accuracy
            info.name = dbMedication.name;
            info.isPediatric = dbMedication.isPediatric;
            info.category = dbMedication.category;
            Log.d(TAG, "Medication validated in database: " + dbMedication.name + " (pediatric: " + dbMedication.isPediatric + ")");
        } else {
            Log.w(TAG, "Medication not found in Philippine database: " + info.name);
        }

        // * PRIORITY: Check if line contains "Sig:" instructions
        // If present, extract and use Sig: instructions for frequency determination
        String sigInstructions = "";
        Pattern sigPattern = Pattern.compile("(?i)(?:^|\\s)(?:sig|signature)\\s*:\\s*(.+?)(?=\\s+(?:sig|signature)\\s*:|$)", Pattern.DOTALL);
        Matcher sigMatcher = sigPattern.matcher(originalLine);
        if (sigMatcher.find()) {
            sigInstructions = sigMatcher.group(1).trim();
            Log.d(TAG, "Found Sig: instructions in parseMedicationLine: '" + sigInstructions + "'");
            // Use the full line including Sig: for frequency determination
            // determineFrequency will prioritize Sig: instructions
            info.intakeSchedule = determineFrequency(originalLine, sigInstructions);
        } else {
            // ENHANCED frequency detection with better pattern matching (standard path)
            info.intakeSchedule = determineFrequency(line, frequencyPart);
        }

        // * Detect conditional medications (e.g., "if temperature > 38°C", "if diarrhea")
        ConditionalNote conditionalNote = isConditionalMedication(originalLine);
        info.isConditional = conditionalNote.isConditional;
        info.conditionalNote = conditionalNote.conditionText;
        
        if (info.isConditional) {
            Log.d(TAG, "Conditional medication detected: '" + info.conditionalNote + "'");
        }

        // * Detect if medication is vitamin-related
        // Check BOTH original text (before cleaning) and cleaned name
        // This catches cases where "multivitamin" appears in original but gets lost during cleaning
        boolean isVitamin = isVitaminInOriginalText || isVitaminMedication(info.name);
        if (isVitamin) {
            if (isVitaminInOriginalText && !isVitaminMedication(info.name)) {
                Log.w(TAG, "⚠️ Vitamin was detected in original text but lost during name cleaning!");
                Log.w(TAG, "Original: '" + originalLine + "' -> Cleaned: '" + info.name + "'");
                showToast("⚠️ Vitamin detected but name lost during cleaning");
            } else {
                Log.d(TAG, "✓ Vitamin medication detected: '" + info.name + "'");
            }
            showToast("✓ Vitamin detected: " + info.name);
        }

        // Enhanced duration parsing to match unified approach
        // * For conditional medications: 1 day, for vitamins: 7 days, regular: 1 day
        info.duration = parseDuration(line, info.isConditional, isVitamin);
        
        // * FORCE VITAMIN DURATION: If vitamin detected, ensure duration is 7 days (unless conditional)
        if (isVitamin && !info.isConditional) {
            if (info.duration != 7) {
                Log.w(TAG, "⚠️ Vitamin detected but duration is " + info.duration + " days, forcing to 7 days");
                info.duration = 7;
                showToast("✓ Vitamin: Set duration to 7 days");
            } else {
                showToast("✓ Vitamin: 7 days duration confirmed");
            }
        }
        
        // * VALIDATION: Ensure duration is never 0 (critical for scheduling)
        if (info.duration <= 0) {
            Log.w(TAG, "⚠️ Invalid duration (" + info.duration + ") detected for medication: '" + info.name + "'");
            showToast("⚠️ Invalid duration: " + info.duration);
            if (isVitamin) {
                info.duration = 7; // * Force vitamins to 7 days if duration is invalid
                Log.d(TAG, "✓ Corrected vitamin duration to 7 days");
                showToast("✓ Vitamin: Corrected to 7 days");
            } else if (info.isConditional) {
                info.duration = 1; // * Force conditional to 1 day if duration is invalid
                Log.d(TAG, "✓ Corrected conditional medication duration to 1 day");
                showToast("✓ Conditional: Corrected to 1 day");
            } else {
                info.duration = DEFAULT_DURATION_DAYS; // * Force regular medications to 1 day default
                Log.d(TAG, "✓ Corrected medication duration to " + DEFAULT_DURATION_DAYS + " day(s)");
                showToast("✓ Corrected to " + DEFAULT_DURATION_DAYS + " day");
            }
        }
        
        // * Toast message for vitamin detection and duration assignment
        if (isVitamin) {
            Log.d(TAG, "✓ VITAMIN DETECTED - Medication: '" + info.name + "', Duration: " + info.duration + " days, Conditional: " + info.isConditional);
            showToast("Vitamin: " + info.name + " - " + info.duration + " days");
        }

        // Add duration to intake schedule if not already there
        if (!info.intakeSchedule.contains("for")) {
            info.intakeSchedule += " for " + info.duration + " days";
        }
        
        // * Add conditional note to intake schedule if conditional medication
        if (info.isConditional && !info.conditionalNote.isEmpty() && !info.intakeSchedule.toLowerCase().contains("if") && !info.intakeSchedule.toLowerCase().contains("when")) {
            // Append condition to schedule (e.g., "twice a day for 1 day (if temperature > 38°C)")
            info.intakeSchedule += " (" + info.conditionalNote + ")";
            Log.d(TAG, "Added conditional note to intake schedule: '" + info.intakeSchedule + "'");
        }

        Log.d(TAG, "=== ENHANCED MEDICATION PARSING ===");
        Log.d(TAG, "Original line: '" + originalLine + "'");
        Log.d(TAG, "Med name part: '" + medNamePart + "'");
        Log.d(TAG, "Frequency part: '" + frequencyPart + "'");
        Log.d(TAG, "Clean medication name: '" + info.name + "'");
        Log.d(TAG, "Final schedule: '" + info.intakeSchedule + "'");
        Log.d(TAG, "Duration: " + info.duration + " days");
        Log.d(TAG, "===============================");

        return info;
    }

    /**
     * Attempts to extract a medication name from the full line using robust suffix patterns.
     */
    private String extractMedicationNameFromFullLine(String fullLowerLine) {
        if (fullLowerLine == null || fullLowerLine.trim().isEmpty()) {
            return "";
        }

        // * Added: uroxime (for cefuroxime), acid (for ascorbic acid)
        Matcher m = Pattern.compile("(?i)\\b([a-z][a-z-]{2,}(cillin|mycin|oxin|pril|sartan|statin|zole|phen|codone|morphine|amine|steroid|zepam|pam|fen|lol|ide|azole|ine|ol|al|ium|ate|butamol|tirizine|fixime|uroxime|acid|ceflora|ors))\\b(?:[^\n]*?)((?:\\d+\\s*(?:mg|ml|mcg|g|tablet|tablets|capsule|capsules|tab|tabs|cap|caps|drop|drops))?)").matcher(fullLowerLine);
        if (m.find()) {
            String name = m.group(1);
            String dosage = m.group(3) != null ? m.group(3).trim() : "";
            String combined = (dosage.isEmpty() ? name : name + " " + dosage).trim();
            // Capitalize first letter
            if (!combined.isEmpty()) {
                combined = combined.substring(0, 1).toUpperCase() + combined.substring(1);
            }
            return combined;
        }
        return "";
    }

    /**
     * Cleans and extracts the medication name from the medication part of the text
     * * Prioritizes medication name tokens over dosage amounts
     */
    private String cleanMedicationName(String medNamePart) {
        if (medNamePart == null || medNamePart.trim().isEmpty()) {
            return "";
        }

        // * EARLY CHECK: Preserve simple medication names (ORS, Erceflora, Cefine) before complex processing
        // These medications might get stripped by the complex extraction logic, so handle them early
        String lowerInput = medNamePart.toLowerCase().trim();
        Pattern simpleMedPattern = Pattern.compile("(?i)\\b(ORS|Erceflora|erceflora|Cefine|cefine|Cefixime|cefixime)\\b");
        Matcher simpleMedMatcher = simpleMedPattern.matcher(medNamePart);
        if (simpleMedMatcher.find()) {
            String simpleMedName = simpleMedMatcher.group(1);
            // Extract dosage if present (keep it with the medication name)
            Pattern dosagePattern = Pattern.compile("(?i)\\s+(\\d+\\s*(?:mg|ml|mcg|g|tablet|tablets|capsule|capsules|tab|tabs|cap|caps|drop|drops))\\b");
            Matcher dosageMatcher = dosagePattern.matcher(medNamePart);
            String dosage = "";
            if (dosageMatcher.find()) {
                dosage = " " + dosageMatcher.group(1);
            }
            // Capitalize first letter and return
            String result = simpleMedName.substring(0, 1).toUpperCase() + simpleMedName.substring(1).toLowerCase() + dosage;
            Log.d(TAG, "Preserved simple medication name: '" + result + "' from input: '" + medNamePart + "'");
            return result;
        }

        // Strip common patient/metadata prefixes to avoid polluting medication name
        medNamePart = medNamePart.replaceAll("(?i)^(name|patient name|age|gender|date)\\s*:\\s*", "");
        
        // * Strip "sig:" and "signature:" markers early to prevent them from appearing in medication name
        medNamePart = medNamePart.replaceAll("(?i)\\s*(?:sig|signature)\\s*:\\s*", " ");
        medNamePart = medNamePart.replaceAll("(?i)\\b(?:sig|signature)\\s*:\\s*", "");

        // If an instruction verb exists inside this segment, STOP - we're in instruction territory
        // Medication name should come BEFORE instruction verbs like "Give", "Take", etc.
        // * Also detect "sig:" and "signature:" as instruction markers
        java.util.regex.Matcher instrMatcher = java.util.regex.Pattern
            .compile("(?i)\\b(take|give|administer|apply|use|consume|inject|inhale|swallow|chew|dissolve|nebulize|sig|signature)\\s*:?")
            .matcher(medNamePart);
        if (instrMatcher.find()) {
            // Cut off everything from the instruction verb onward - that's not the medication name
            medNamePart = medNamePart.substring(0, instrMatcher.start()).trim();
        }

        // * PRIORITY 1: Try to extract medication name using known medication suffix patterns
        // This is more reliable than trying to parse dosage
        // * Added: uroxime (for cefuroxime), acid (for ascorbic acid)
        Pattern medTokenPattern = Pattern.compile("(?i)\\b([a-z][a-z-]{2,}(?:cillin|mycin|oxin|pril|sartan|statin|zole|phen|codone|morphine|amine|steroid|zepam|pam|fen|lol|ide|azole|ine|ol|al|ium|ate|butamol|tirizine|fixime|uroxime|acid|ceflora|ors))\\b");
        Matcher medTokenMatcher = medTokenPattern.matcher(medNamePart);
        
        // * Also check for common medication names without standard suffixes
        String medToken = null;
        int medTokenEnd = -1;
        
        if (medTokenMatcher.find()) {
            medToken = medTokenMatcher.group(1);
            medTokenEnd = medTokenMatcher.end();
        } else {
            // * Added: ascorbic acid, tiki-tiki (and OCR variant c-tiki-tiki), ceelin, cefuroxime
            // * Added: ORS, Erceflora, Cefine for detection
            Pattern commonMedsPattern = Pattern.compile("(?i)\\b(ferrous|ascorbic\\s+acid|ascorbic|paracetamol|aspirin|ibuprofen|vitamin|multivitamin|cetirizine|loratadine|montelukast|ambroxol|azithromycin|salbutamol|albuterol|cefuroxime|cefixime|tiki-tiki|c-tiki-tiki|ceelin|ORS|Erceflora|erceflora|Cefine|cefine)\\b");
            Matcher commonMedsMatcher = commonMedsPattern.matcher(medNamePart);
            if (commonMedsMatcher.find()) {
                medToken = commonMedsMatcher.group(1);
                medTokenEnd = commonMedsMatcher.end();
            }
        }
        
        if (medToken != null && medTokenEnd > 0) {
            // * Extract everything from medication token until frequency/schedule markers
            String afterMed = medNamePart.substring(medTokenEnd).trim();
            
            // * Strip any "sig:" markers that might still be in afterMed
            afterMed = afterMed.replaceAll("(?i)\\s*(?:sig|signature)\\s*:\\s*", " ");
            
            // * Stop at frequency indicators (x, times, for, etc.) or sig: markers - don't include those in name
            Pattern stopPattern = Pattern.compile("(?i)\\s+(\\d+x|\\d+\\s*times?|once|twice|thrice|for\\s+\\d+|daily|a\\s+day|sig|signature)\\s*:?");
            Matcher stopMatcher = stopPattern.matcher(afterMed);
            int stopIndex = afterMed.length();
            if (stopMatcher.find()) {
                stopIndex = stopMatcher.start();
            }
            String medAndDosage = afterMed.substring(0, stopIndex).trim();
            
            // * Enhanced dosage extraction: Extract dosage even if separated by "sig:" or instruction words
            // Look for patterns like "500mg", "100mg/ml", "drops 100mg/ml", "tab 500mg", "1 nebule", "2 nebules"
            // First try standard mg/ml patterns
            Pattern dosagePattern = Pattern.compile("(?i)^(?:\\s*(?:drops?|tablets?|capsules?|caps?|tabs?|nebule|nebules?))?\\s*(\\d+\\s*(?:mg|ml|mcg|g|microgram|gram)(?:\\/\\d+\\s*(?:mg|ml))?)(?:\\s|$)");
            Matcher doseMatcher = dosagePattern.matcher(medAndDosage);
            
            // * Also check for nebule formats (e.g., "1 nebule", "2 nebules")
            Pattern nebulePattern = Pattern.compile("(?i)\\b(\\d+)\\s+(nebule|nebules)\\b");
            Matcher nebuleMatcher = nebulePattern.matcher(medAndDosage);
            
            String cleanName = medToken;
            if (doseMatcher.find()) {
                String dosage = doseMatcher.group(1).trim();
                cleanName = medToken + " " + dosage;
            } else if (nebuleMatcher.find()) {
                // * Found nebule format, extract it
                String nebuleDosage = nebuleMatcher.group(1) + " " + nebuleMatcher.group(2).toLowerCase();
                cleanName = medToken + " " + nebuleDosage;
            } else if (!medAndDosage.isEmpty()) {
                // * Check if medAndDosage contains form type (drops, nebule, etc.) which might be part of name
                // But strip any instruction words first
                String remaining = medAndDosage.replaceAll("(?i)\\b(nebulize|give|take|administer|apply)\\s+", "").trim();
                if (remaining.length() < 20 && !remaining.matches(".*\\b(for|times?|x|daily|day|every)\\b.*")) {
                    // Check if it contains a number followed by form (like "1 nebule" or "drops")
                    Pattern formPattern = Pattern.compile("(?i)\\b(\\d+)\\s+(nebule|nebules|drop|drops|tablet|tablets|cap|capsule|capsules)\\b");
                    Matcher formMatcher = formPattern.matcher(remaining);
                    if (formMatcher.find()) {
                        String formDosage = formMatcher.group(1) + " " + formMatcher.group(2).toLowerCase();
                        cleanName = medToken + " " + formDosage;
                    } else if (remaining.matches("(?i)^(drops?|nebule|nebules?|tablets?|capsules?)$")) {
                        // Just a form word without number - include it
                        cleanName = medToken + " " + remaining.toLowerCase();
                    }
                }
            }
            
            // * Additional check: If no dosage found in medAndDosage, check if form word exists (e.g., "nebule", "drops")
            // This captures cases like "Salbutamol nebule" even without explicit dosage number
            if (cleanName.equals(medToken)) {
                // Check if there's a form word that should be part of the name
                Pattern formWordPattern = Pattern.compile("(?i)\\b(nebule|nebules|drops?|tablets?|capsules?|caps?)\\b");
                Matcher formWordMatcher = formWordPattern.matcher(medAndDosage);
                if (formWordMatcher.find()) {
                    String formWord = formWordMatcher.group(1).toLowerCase();
                    cleanName = medToken + " " + formWord;
                }
            }
            
            // Capitalize and return
            if (!cleanName.isEmpty()) {
                cleanName = cleanName.substring(0, 1).toUpperCase() + cleanName.substring(1);
            }
            return cleanName;
        }

        // * Handle brand names in parentheses - preserve them if they're vitamin brands
        // Extract brand name from parentheses (e.g., "(Ceelin)", "(tiki-tiki)")
        String brandName = "";
        Pattern brandPattern = Pattern.compile("(?i)\\(([^)]+)\\)");
        Matcher brandMatcher = brandPattern.matcher(medNamePart);
        if (brandMatcher.find()) {
            brandName = brandMatcher.group(1).trim();
            // Check if brand is vitamin-related (Ceelin, tiki-tiki, etc.)
            if (isVitaminMedication(brandName) || brandName.toLowerCase().matches(".*(tiki-tiki|c-tiki-tiki|ceelin|ce-tiki).*")) {
                // Keep brand name for vitamins - will be appended later
                // Extract the part before the parentheses as the main medication name
                String beforeParen = medNamePart.substring(0, medNamePart.indexOf("(")).trim();
                if (!beforeParen.isEmpty()) {
                    medNamePart = beforeParen;
                }
            } else {
                // For non-vitamin brands, just extract generic name (original behavior)
                String beforeParen = medNamePart.substring(0, medNamePart.indexOf("(")).trim();
                if (!beforeParen.isEmpty()) {
                    medNamePart = beforeParen;
                }
                brandName = ""; // Don't preserve non-vitamin brands
            }
        }

        // If input contains line breaks, use the first line as the name if it is not a dosage or schedule
        String[] lines = medNamePart.split("\\n");
        if (lines.length > 1) {
            String firstLine = lines[0].trim();
            // If the first line does not look like a dosage or schedule, use it as the name
            if (!firstLine.matches(".*\\d+\\s*(mg|ml|mcg|microgram|gram|g|tablet|tablets|capsule|capsules|tab|tabs|cap|caps|drop|drops|tsp|tbsp|teaspoon|tablespoon|cc|iu|unit|units)\\b.*") &&
                !firstLine.matches(".*(once|twice|thrice|three times|two times|one time|\\d+ times?|daily|day|morning|evening|night|bedtime|take|consume|apply|use|before meal|after meal|with food|bid|tid|qd).*")) {
                return firstLine.substring(0, 1).toUpperCase() + firstLine.substring(1);
            }
        }

        // Remove common prefixes that might be OCR artifacts or instructions
        medNamePart = medNamePart.replaceAll("^(take\\s+|consume\\s+|use\\s+|apply\\s+)", "");

        // * PRIORITY 2: Find medication name before dosage pattern
        // Look for dosage pattern and extract everything BEFORE it (not including dosage)
        Pattern dosagePattern = Pattern.compile("\\s+(\\d+\\s*(mg|ml|mcg|microgram|gram|g|tablet|tablets|capsule|capsules|tab|tabs|cap|caps|drop|drops|tsp|tbsp|teaspoon|tablespoon|cc|iu|unit|units))\\b");
        Matcher dosageMatcher = dosagePattern.matcher(medNamePart);

        String cleanName;
        if (dosageMatcher.find()) {
            // Extract name part BEFORE dosage (don't include the dosage itself in the name)
            cleanName = medNamePart.substring(0, dosageMatcher.start()).trim();
        } else {
            // No clear dosage found, use the whole part but clean it up
            cleanName = medNamePart.trim();
            // Remove trailing non-alphabetic/non-numeric characters
            cleanName = cleanName.replaceAll("[^a-zA-Z0-9\\s]+$", "").trim();
        }

        // * Remove any remaining instruction phrases that might have leaked in
        cleanName = cleanName.replaceAll("(?i)\\b(give|take|administer|apply|use|consume|inject|inhale|swallow|chew|dissolve|nebulize)\\s+.*", "");
        // * Aggressively strip "sig:" and "signature:" markers and any trailing text after them
        cleanName = cleanName.replaceAll("(?i)\\s*(?:sig|signature|instructions?)\\s*:.*$", "");
        cleanName = cleanName.replaceAll("(?i)\\b(?:sig|signature|instructions?)\\s*:?\\s*", "");
        // * Remove "sig:" if it appears at the end of the name
        cleanName = cleanName.replaceAll("(?i)\\s+(?:sig|signature)\\s*:?\\s*$", "");
        cleanName = cleanName.trim();
        
        // * Preserve vitamin brand names in parentheses if found earlier
        if (!brandName.isEmpty() && isVitaminMedication(brandName)) {
            cleanName = cleanName + " (" + brandName + ")";
        }

        // * FINAL FALLBACK: If cleanName is empty but we found a medToken earlier, use it
        // This handles cases where simple medications like ORS, Erceflora, Cefine get stripped
        if (cleanName.isEmpty() && medToken != null && !medToken.isEmpty()) {
            // Check if medToken is one of the simple medications we need to preserve
            String lowerMedToken = medToken.toLowerCase();
            if (lowerMedToken.equals("ors") || lowerMedToken.equals("erceflora") || lowerMedToken.equals("cefine")) {
                cleanName = medToken.substring(0, 1).toUpperCase() + medToken.substring(1).toLowerCase();
                Log.d(TAG, "Final fallback: Using medToken for simple medication: '" + cleanName + "'");
            }
        }

        // Capitalize first letter if valid name found
        if (!cleanName.isEmpty()) {
            cleanName = cleanName.substring(0, 1).toUpperCase() + cleanName.substring(1);
        }

        return cleanName;
    }

    /**
     * Enhanced frequency detection with better timing patterns from prescription samples
     * * Extracts and uses instructions from "Sig:" when present
     */
    private String determineFrequency(String fullLine, String frequencyPart) {
        String lowerLine = fullLine.toLowerCase();
        
        // * PRIORITY: Extract instructions from "Sig:" or "sig:" marker
        // Pattern: "Sig:" or "sig:" followed by instructions up to end of line or next medication
        Pattern sigPattern = Pattern.compile("(?i)(?:^|\\s)(?:sig|signature)\\s*:\\s*(.+?)(?=\\s+(?:sig|signature)\\s*:|$)", Pattern.DOTALL);
        Matcher sigMatcher = sigPattern.matcher(fullLine);
        if (sigMatcher.find()) {
            String sigInstructions = sigMatcher.group(1).trim();
            Log.d(TAG, "Found Sig: instructions: '" + sigInstructions + "'");
            
            // Parse the Sig: instructions to extract frequency and timing
            // Examples: "Give 1.2ml every 4 hours for temp > 37.6°C" or "Give 1.2ml three times a day after meals for 7 days"
            
            // Check for frequency patterns in Sig: instructions
            String sigLower = sigInstructions.toLowerCase();
            
            // Extract hour intervals from Sig:
            Pattern sigHourPattern = Pattern.compile("every\\s+(\\d+)\\s+hours?");
            Matcher sigHourMatcher = sigHourPattern.matcher(sigLower);
            if (sigHourMatcher.find()) {
                int hours = Integer.parseInt(sigHourMatcher.group(1));
                String result = "every " + hours + " hours";
                if (hours == 4) result = "every 4 hours (6 times daily)";
                else if (hours == 6) result = "every 6 hours (4 times daily)";
                else if (hours == 8) result = "every 8 hours (3 times daily)";
                else if (hours == 12) result = "every 12 hours (twice daily)";
                else if (hours == 24) result = "once daily";
                
                // Add meal timing if present in Sig:
                if (sigLower.contains("before meal") || sigLower.contains("before eating")) {
                    result += " (before meals)";
                } else if (sigLower.contains("after meal") || sigLower.contains("after eating")) {
                    result += " (after meals)";
                } else if (sigLower.contains("with food") || sigLower.contains("with meal")) {
                    result += " (with food)";
                }
                
                Log.d(TAG, "Using Sig: frequency: " + result);
                return result;
            }
            
            // Extract frequency terms from Sig: instructions
            if (sigLower.contains("thrice") || sigLower.contains("three times") ||
                sigLower.contains("3 times") || sigLower.contains("3x")) {
                String base = "thrice a day";
                if (sigLower.contains("after meal") || sigLower.contains("after eating")) {
                    base += " (after meals)";
                } else if (sigLower.contains("before meal") || sigLower.contains("before eating")) {
                    base += " (before meals)";
                } else if (sigLower.contains("with food")) {
                    base += " (with food)";
                }
                Log.d(TAG, "Using Sig: frequency: " + base);
                return base;
            } else if (sigLower.contains("twice") || sigLower.contains("two times") ||
                       sigLower.contains("2 times") || sigLower.contains("2x")) {
                String base = "twice a day";
                if (sigLower.contains("after meal") || sigLower.contains("after eating")) {
                    base += " (after meals)";
                } else if (sigLower.contains("before meal") || sigLower.contains("before eating")) {
                    base += " (before meals)";
                } else if (sigLower.contains("with food")) {
                    base += " (with food)";
                }
                Log.d(TAG, "Using Sig: frequency: " + base);
                return base;
            } else if (sigLower.contains("once") || sigLower.contains("1 time") || 
                       sigLower.contains("1x")) {
                String base = "once a day";
                if (sigLower.contains("after meal") || sigLower.contains("after eating")) {
                    base += " (after meals)";
                } else if (sigLower.contains("before meal") || sigLower.contains("before eating")) {
                    base += " (before meals)";
                } else if (sigLower.contains("with food")) {
                    base += " (with food)";
                }
                Log.d(TAG, "Using Sig: frequency: " + base);
                return base;
            }
            
            // If Sig: has "give" instructions but no clear frequency, use the full Sig: text
            if (sigLower.contains("give")) {
                // Extract the instruction part after "give"
                Pattern givePattern = Pattern.compile("(?i)give\\s+(.+?)(?:\\s+for|$)", Pattern.DOTALL);
                Matcher giveMatcher = givePattern.matcher(sigInstructions);
                if (giveMatcher.find()) {
                    String givePart = giveMatcher.group(1).trim();
                    // If it contains frequency info, extract it
                    if (givePart.matches(".*\\d+.*(times?|x).*day.*")) {
                        // Continue to regular frequency detection below
                        Log.d(TAG, "Sig: contains frequency info, continuing with standard detection");
                    } else {
                        // Return the give instruction as-is
                        Log.d(TAG, "Using Sig: instruction text: " + sigInstructions);
                        return sigInstructions;
                    }
                }
            }
        }
        
        // Check for specific hour intervals (e.g., "every 4 hours", "every 6 hours", "every 8 hours")
        Pattern hourPattern = Pattern.compile("every\\s+(\\d+)\\s+hours?");
        Matcher hourMatcher = hourPattern.matcher(lowerLine);
        if (hourMatcher.find()) {
            int hours = Integer.parseInt(hourMatcher.group(1));
            if (hours == 4) {
                return "every 4 hours (6 times daily)";
            } else if (hours == 6) {
                return "every 6 hours (4 times daily)";
            } else if (hours == 8) {
                return "every 8 hours (3 times daily)";
            } else if (hours == 12) {
                return "every 12 hours (twice daily)";
            } else if (hours == 24) {
                return "once daily";
            } else {
                return "every " + hours + " hours";
            }
        }
        
        // Check for specific timing patterns from prescription samples
        if (lowerLine.contains("nebulize") || lowerLine.contains("nebulizer")) {
            // For nebulizer treatments, often every 6 hours
            if (lowerLine.contains("6 hours") || lowerLine.contains("every 6")) {
                return "every 6 hours (4 times daily)";
            }
        }
        
        // Check for meal timing patterns
        boolean beforeMeals = lowerLine.contains("before meal") || lowerLine.contains("before eating");
        boolean afterMeals = lowerLine.contains("after meal") || lowerLine.contains("after eating");
        boolean withFood = lowerLine.contains("with food") || lowerLine.contains("with meal");
        
        // * PRIORITY: Check for medical abbreviations first (OD, BD, BID, TID, QID, QD, HS, PRN)
        // Use centralized MedicalAbbreviations utility for consistent detection
        String detectedAbbrev = MedicalAbbreviations.extractFirstAbbreviation(fullLine);
        if (detectedAbbrev != null) {
            String abbrevLower = detectedAbbrev.toLowerCase();
            Log.d(TAG, "Detected medical abbreviation: '" + detectedAbbrev + "'");
            
            // OD (once daily) or QD (once daily)
            if (abbrevLower.equals("od") || abbrevLower.equals("o.d") || abbrevLower.equals("qd") || abbrevLower.equals("q.d")) {
                String base = MedicalAbbreviations.getFrequencyText(detectedAbbrev);
                if (base == null) base = "once a day";
                if (beforeMeals) return base + " (before meals)";
                if (afterMeals) return base + " (after meals)";
                if (withFood) return base + " (with food)";
                return base;
            }
            // BD (twice daily) or BID (twice daily)
            else if (abbrevLower.equals("bd") || abbrevLower.equals("b.d") || abbrevLower.equals("bid") || abbrevLower.equals("b.i.d")) {
                String base = MedicalAbbreviations.getFrequencyText(detectedAbbrev);
                if (base == null) base = "twice a day";
                if (beforeMeals) return base + " (before meals)";
                if (afterMeals) return base + " (after meals)";
                if (withFood) return base + " (with food)";
                return base;
            }
            // TID (three times daily)
            else if (abbrevLower.equals("tid") || abbrevLower.equals("t.i.d")) {
                String base = MedicalAbbreviations.getFrequencyText(detectedAbbrev);
                if (base == null) base = "thrice a day";
                if (beforeMeals) return base + " (before meals)";
                if (afterMeals) return base + " (after meals)";
                if (withFood) return base + " (with food)";
                return base;
            }
            // QID (four times daily)
            else if (abbrevLower.equals("qid") || abbrevLower.equals("q.i.d")) {
                String base = MedicalAbbreviations.getFrequencyText(detectedAbbrev);
                if (base == null) base = "four times a day";
                if (beforeMeals) return base + " (before meals)";
                if (afterMeals) return base + " (after meals)";
                if (withFood) return base + " (with food)";
                return base;
            }
            // HS (at bedtime)
            else if (abbrevLower.equals("hs") || abbrevLower.equals("h.s")) {
                String base = MedicalAbbreviations.getFrequencyText(detectedAbbrev);
                if (base == null) base = "at bedtime";
                if (beforeMeals) return base + " (before meals)";
                if (afterMeals) return base + " (after meals)";
                if (withFood) return base + " (with food)";
                return base;
            }
            // PRN (as needed) - variable frequency, handle specially
            else if (abbrevLower.equals("prn") || abbrevLower.equals("p.r.n")) {
                String base = MedicalAbbreviations.getFrequencyText(detectedAbbrev);
                if (base == null) base = "as needed";
                return base;
            }
        }
        
        // Enhanced frequency detection with more patterns
        if (lowerLine.contains("thrice") || lowerLine.contains("three times") ||
            lowerLine.contains("3 times") || lowerLine.contains("3x") ||
            lowerLine.contains("three time") || lowerLine.contains("3 time") ||
            lowerLine.contains("tid") || lowerLine.contains("t.i.d")) {
            String base = "thrice a day";
            if (beforeMeals) return base + " (before meals)";
            if (afterMeals) return base + " (after meals)";
            if (withFood) return base + " (with food)";
            return base;
        } else if (lowerLine.contains("twice") || lowerLine.contains("two times") ||
                   lowerLine.contains("2 times") || lowerLine.contains("2x") ||
                   lowerLine.contains("two time") || lowerLine.contains("2 time") ||
                   lowerLine.contains("bid") || lowerLine.contains("b.i.d")) {
            String base = "twice a day";
            if (beforeMeals) return base + " (before meals)";
            if (afterMeals) return base + " (after meals)";
            if (withFood) return base + " (with food)";
            return base;
        } else if (lowerLine.contains("four times") || lowerLine.contains("4 times") ||
                   lowerLine.contains("4x") || lowerLine.contains("qid") || lowerLine.contains("q.i.d")) {
            String base = "four times a day";
            if (beforeMeals) return base + " (before meals)";
            if (afterMeals) return base + " (after meals)";
            if (withFood) return base + " (with food)";
            return base;
        } else if (lowerLine.contains("once") || lowerLine.contains("1 time") || 
                   lowerLine.contains("1x") || lowerLine.contains("daily")) {
            String base = "once a day";
            if (beforeMeals) return base + " (before meals)";
            if (afterMeals) return base + " (after meals)";
            if (withFood) return base + " (with food)";
            return base;
        } else {
            // * Handle generic "Nx" patterns (e.g., "5x", "6x", etc.) that weren't caught above
            Pattern genericXPattern = Pattern.compile("(\\d+)x\\s+(?:a\\s+)?day");
            Matcher genericXMatcher = genericXPattern.matcher(lowerLine);
            if (genericXMatcher.find()) {
                int frequency = Integer.parseInt(genericXMatcher.group(1));
                String base = frequency + " times a day";
                if (beforeMeals) return base + " (before meals)";
                if (afterMeals) return base + " (after meals)";
                if (withFood) return base + " (with food)";
                return base;
            }
            
            // Default to once a day for single frequency or unclear patterns
            return "once a day";
        }
    }

    /**
     * Detects if medication is conditional (e.g., "if temperature > 38°C", "if diarrhea", etc.)
     * 
     * @param line The medication instruction line to check
     * @return ConditionalNote object containing whether it's conditional and the condition text
     */
    private static class ConditionalNote {
        boolean isConditional;
        String conditionText;
        
        ConditionalNote(boolean isConditional, String conditionText) {
            this.isConditional = isConditional;
            this.conditionText = conditionText;
        }
    }
    
    private ConditionalNote isConditionalMedication(String line) {
        if (line == null || line.trim().isEmpty()) {
            return new ConditionalNote(false, "");
        }
        
        String lowerLine = line.toLowerCase();
        String conditionText = "";
        
        // * Temperature conditions
        // Patterns: "if temperature reaches 38", "if temp > 37.6", "if fever", "if high temp"
        Pattern tempPattern = Pattern.compile("(?i)(?:if|when|in case of)\\s+(?:temperature|temp|fever)\\s*(?:reaches?|exceeds?|is\\s+(?:above|over|higher than)|>|>=)?\\s*(?:\\d+(?:\\.\\d+)?)?", Pattern.CASE_INSENSITIVE);
        Matcher tempMatcher = tempPattern.matcher(lowerLine);
        if (tempMatcher.find()) {
            // Extract the full temperature condition
            Pattern fullTempPattern = Pattern.compile("(?i)(?:if|when|in case of)\\s+(?:temperature|temp|fever).*?(?=\\.|,|$|for|\\s+(?:take|give|consume))", Pattern.CASE_INSENSITIVE);
            Matcher fullTempMatcher = fullTempPattern.matcher(line);
            if (fullTempMatcher.find()) {
                conditionText = fullTempMatcher.group(0).trim();
                Log.d(TAG, "Detected temperature condition: '" + conditionText + "'");
                return new ConditionalNote(true, conditionText);
            }
        }
        
        // * Symptom-based conditions
        // Patterns: "if diarrhea", "if vomiting", "if symptoms persist", "if you have [symptom]"
        String[] symptomKeywords = {"diarrhea", "vomiting", "nausea", "cough", "pain", "fever", "headache", "symptoms"};
        for (String symptom : symptomKeywords) {
            Pattern symptomPattern = Pattern.compile("(?i)(?:if|when|in case of|should you experience)\\s+(?:you have|you're having|there is|there's|patient has|patient experiences?|persistent|persists?|continues?)\\s+(?:a\\s+)?(?:severe\\s+)?(?:persistent\\s+)?(?:constant\\s+)?\\b" + Pattern.quote(symptom) + "\\b", Pattern.CASE_INSENSITIVE);
            Matcher symptomMatcher = symptomPattern.matcher(lowerLine);
            if (symptomMatcher.find()) {
                // Extract surrounding context
                int start = Math.max(0, symptomMatcher.start() - 20);
                int end = Math.min(line.length(), symptomMatcher.end() + 20);
                conditionText = line.substring(start, end).trim();
                Log.d(TAG, "Detected symptom condition: '" + conditionText + "'");
                return new ConditionalNote(true, conditionText);
            }
        }
        
        // * Simple "if [symptom]" patterns
        Pattern simpleSymptomPattern = Pattern.compile("(?i)\\bif\\s+(?:you have|there is|patient has)\\s+(?:a\\s+)?(?:severe\\s+)?(diarrhea|vomiting|fever|pain|cough|headache)\\b", Pattern.CASE_INSENSITIVE);
        Matcher simpleSymptomMatcher = simpleSymptomPattern.matcher(lowerLine);
        if (simpleSymptomMatcher.find()) {
            conditionText = simpleSymptomMatcher.group(0).trim();
            Log.d(TAG, "Detected simple symptom condition: '" + conditionText + "'");
            return new ConditionalNote(true, conditionText);
        }
        
        // * General conditional patterns
        // "if needed", "when necessary", "in case of", "should you experience"
        Pattern generalConditionalPattern = Pattern.compile("(?i)\\b(?:if|when|in case of)\\s+(?:needed|necessary|required|symptoms persist|condition persists?)\\b", Pattern.CASE_INSENSITIVE);
        Matcher generalMatcher = generalConditionalPattern.matcher(lowerLine);
        if (generalMatcher.find()) {
            conditionText = generalMatcher.group(0).trim();
            Log.d(TAG, "Detected general conditional: '" + conditionText + "'");
            return new ConditionalNote(true, conditionText);
        }
        
        // * Temperature comparison patterns (e.g., "if temp > 37.6", "if temperature reaches 38")
        Pattern tempComparisonPattern = Pattern.compile("(?i)(?:if|when)\\s+(?:temperature|temp|fever|febrile)\\s*(?:reaches?|exceeds?|is\\s+(?:above|over|higher than|greater than)|>|>=|>=?)\\s*\\d+(?:\\.\\d+)?", Pattern.CASE_INSENSITIVE);
        Matcher tempCompMatcher = tempComparisonPattern.matcher(lowerLine);
        if (tempCompMatcher.find()) {
            conditionText = tempCompMatcher.group(0).trim();
            Log.d(TAG, "Detected temperature comparison condition: '" + conditionText + "'");
            return new ConditionalNote(true, conditionText);
        }
        
        return new ConditionalNote(false, "");
    }

    /**
     * Detects if medication is vitamin-related (e.g., "vitamin", "multivitamin", "Vitamin C", etc.)
     * * Enhanced to detect more variations and work on partially extracted names
     * 
     * @param medicationName The medication name to check (can be partial or full name)
     * @return true if medication is vitamin-related, false otherwise
     */
    private boolean isVitaminMedication(String medicationName) {
        if (medicationName == null || medicationName.trim().isEmpty()) {
            return false;
        }
        
        String lowerName = medicationName.toLowerCase().trim();
        
        // * Check for common vitamin-related keywords with more variations
        // Patterns: "multivitamin", "multi-vitamin", "multi vitamin", "vitamin", "vitamins", "multi-vitamins"
        Pattern vitaminPattern = Pattern.compile("(?i)\\b(multi[-\\s]?vitamin|vitamin|vitamins)\\b", Pattern.CASE_INSENSITIVE);
        Matcher vitaminMatcher = vitaminPattern.matcher(lowerName);
        if (vitaminMatcher.find()) {
            Log.d(TAG, "✓ Detected vitamin medication: '" + medicationName + "'");
            return true;
        }
        
        // * Check for specific vitamin names (Vitamin A, B, C, D, E, K, B1, B2, B12, etc.)
        Pattern specificVitaminPattern = Pattern.compile("(?i)\\bvitamin\\s+[a-z0-9]+\\b|\\bvit\\s+[a-z0-9]+\\b", Pattern.CASE_INSENSITIVE);
        Matcher specificMatcher = specificVitaminPattern.matcher(lowerName);
        if (specificMatcher.find()) {
            Log.d(TAG, "✓ Detected specific vitamin: '" + medicationName + "' (matched: '" + specificMatcher.group() + "')");
            return true;
        }
        
        // * Check for common vitamin supplement names and abbreviations
        // * Also include brand names: tiki-tiki (and OCR misread variant c-tiki-tiki), Ceelin (ascorbic acid brand)
        String[] vitaminKeywords = {
            "ascorbic", "ascorbic acid", "vitamin c",
            "ferrous", "iron supplement", "iron", "ferrous sulfate",
            "folic acid", "folate",
            "b-complex", "vit b", "vitamin b", "vitamin b1", "vitamin b2", "vitamin b12",
            "calcium", "calcium supplement",
            "zinc supplement", "zinc",
            "vit d", "vitamin d",
            "vit c", "vitamin c",
            "vit e", "vitamin e",
            "vitamin a", "vit a",
            "vitamin k", "vit k",
            "thiamine", "riboflavin", "niacin", "pyridoxine", "cyanocobalamin",
            "tiki-tiki", "c-tiki-tiki", // Multivitamin brand (c-tiki-tiki is OCR misread of (tiki-tiki))
            "ceelin", "ce-tiki" // Brand names for ascorbic acid/multivitamins
        };
        
        for (String keyword : vitaminKeywords) {
            String lowerKeyword = keyword.toLowerCase();
            // Use word boundary matching to avoid false positives
            Pattern keywordPattern = Pattern.compile("(?i)\\b" + Pattern.quote(lowerKeyword) + "\\b", Pattern.CASE_INSENSITIVE);
            Matcher keywordMatcher = keywordPattern.matcher(lowerName);
            if (keywordMatcher.find()) {
                Log.d(TAG, "✓ Detected vitamin-related medication: '" + medicationName + "' (keyword: " + keyword + ")");
                return true;
            }
        }
        
        // * Also check if the name starts with common vitamin prefixes
        if (lowerName.startsWith("vit ") || lowerName.startsWith("vitamin ") || lowerName.startsWith("multi")) {
            Log.d(TAG, "✓ Detected vitamin by prefix: '" + medicationName + "'");
            return true;
        }
        
        // * Check for brand names in parentheses (e.g., "(Ceelin)", "(tiki-tiki)")
        // Also check without parentheses for OCR variants
        Pattern brandPattern = Pattern.compile("(?i)(?:\\()?\\b(tiki-tiki|c-tiki-tiki|ceelin|ce-tiki)\\b(?:\\s*\\))?", Pattern.CASE_INSENSITIVE);
        Matcher brandMatcher = brandPattern.matcher(lowerName);
        if (brandMatcher.find()) {
            Log.d(TAG, "✓ Detected vitamin brand name: '" + medicationName + "' (matched: '" + brandMatcher.group() + "')");
            return true;
        }
        
        return false;
    }

    /**
     * Parses duration information from the medication line
     * * Strictly only parses explicit duration phrases like "for 7 days" or "for 1 week"
     * * Ignores numbers from temperatures, conditions, or other contexts
     * * For conditional medications, defaults to 1 day
     * * For vitamins/multivitamins, defaults to 7 days instead of 1 day
     */
    private int parseDuration(String line, boolean isConditional, boolean isVitamin) {
        // * Determine default duration:
        // - Conditional medications: 1 day
        // - Vitamins/multivitamins: 7 days
        // - Regular medications: 1 day (DEFAULT_DURATION_DAYS)
        int duration;
        if (isConditional) {
            // * Conditional medications default to 1 day (even if vitamin)
            duration = 1;
        } else if (isVitamin) {
            // * Vitamins default to 7 days
            duration = 7;
        } else {
            duration = DEFAULT_DURATION_DAYS; // 1 day for regular medications
        }

        // * Only look for "for" followed by number + days/weeks/months - ignore "for temp", "for condition", etc.
        Pattern strictDurationPattern = Pattern.compile("(?i)\\bfor\\s+(\\d+)\\s+(day|days|week|weeks|month|months)\\b");
        Matcher matcher = strictDurationPattern.matcher(line);

        if (matcher.find()) {
            try {
                int parsedDuration = Integer.parseInt(matcher.group(1));
                String unit = matcher.group(2).toLowerCase();

                if (unit.startsWith("week")) {
                    duration = parsedDuration * 7;
                } else if (unit.startsWith("month")) {
                    duration = parsedDuration * 30; // Approximate 30 days per month
                } else {
                    duration = parsedDuration;
                }
                Log.d(TAG, "Parsed duration: " + duration + " days from '" + matcher.group(0) + "'");
            } catch (Exception e) {
                Log.e(TAG, "Error parsing duration: " + e.getMessage());
                // * Reset to appropriate default based on medication type
                if (isConditional) {
                    duration = 1;
                } else if (isVitamin) {
                    duration = 7;
                } else {
                    duration = DEFAULT_DURATION_DAYS;
                }
            }
        } else {
            if (isConditional) {
                Log.d(TAG, "Conditional medication - no explicit duration found in: '" + line + "' - using 1 day default");
            } else if (isVitamin) {
                Log.d(TAG, "Vitamin medication - no explicit duration found in: '" + line + "' - using 7 days default");
            } else {
                Log.d(TAG, "No explicit duration pattern found in: '" + line + "' - using default " + DEFAULT_DURATION_DAYS + " days");
            }
        }

        return duration;
    }    /**
     * ENHANCED SMART FILTER: Determines if a line of text represents a valid medication instruction
     * More lenient for grouped text while still filtering out non-medical content
     */
    private boolean isMedicationInstruction(String line) {
        if (line == null || line.trim().isEmpty()) {
            return false;
        }

        String lowerLine = line.toLowerCase().trim();        // **ENHANCED RULE 1: Must have clear dosage indicators**
        // Added support for real prescription formats like "cap#21", "tab #12", "Sig:", etc.
        boolean hasDosage = lowerLine.matches(".*\\d+\\s*(mg|ml|mcg|microgram|gram|g|tablet|tablets|capsule|capsules|tab|tabs|cap|caps|drop|drops|tsp|tbsp|teaspoon|tablespoon|cc|iu|unit|units)\\b.*") ||
                           lowerLine.matches(".*\\b(cap|tab|tablet|capsule)\\s*#\\s*\\d+\\b.*") ||  // cap#21, tab #12 format
                           lowerLine.matches(".*\\bsig:\\s*.*") ||  // Sig: format
                           lowerLine.matches(".*\\d+\\s*pieces?\\b.*") ||  // 12 pieces format
                           lowerLine.matches(".*\\bointment\\b.*") ||  // Topical applications like ointment
                           lowerLine.matches(".*\\bcream\\b.*") ||    // Topical applications like cream
                           lowerLine.matches(".*\\bgel\\b.*");       // Topical applications like gel        // **ENHANCED RULE 2: Must have explicit medical instruction words**
        // Enhanced to include topical application terms and prescription signature format
        boolean hasMedicalTerms = lowerLine.matches(".*(\\btake\\b|\\bconsume\\b|\\bapply\\b|\\buse\\b|\\badminister\\b|\\binject\\b|\\binhale\\b|\\bswallow\\b|\\bchew\\b|\\bdissolve\\b|\\brub\\b|\\bsmear\\b|\\bmassage\\b|\\bspread\\b|\\baffected\\s+area\\b|\\bas\\s+needed\\b|\\bp\\.r\\.n\\b|\\ba\\.c\\b|\\bp\\.c\\b|\\bb\\.i\\.d\\b|\\bt\\.i\\.d\\b|\\bq\\.d\\b|\\bq\\.i\\.d\\b|\\bprn\\b|\\bac\\b|\\bpc\\b|\\bbid\\b|\\btid\\b|\\bqd\\b|\\bqid\\b|\\bsig:\\b).*");// **ENHANCED RULE 3: Recognizable medication name patterns (more strict)**
        boolean hasMedicationPattern = lowerLine.matches(".*(\\b\\w*(cillin|mycin|oxin|pril|sartan|statin|zole|phen|codone|morphine|amine|steroid|zepam|pam|fen|lol|ide|azole|ine|ol|ium|ate)\\b|\\b(aspirin|tylenol|ibuprofen|advil|motrin|acetaminophen|paracetamol|penicillin|amoxicillin|metformin|insulin|lisinopril|atorvastatin|omeprazole|simvastatin|amlodipine|metoprolol|hydrochlorothiazide|losartan|levothyroxine|furosemide|prednisone|gabapentin|tramadol|sertraline|citalopram|fluoxetine|paroxetine|escitalopram|venlafaxine|duloxetine|bupropion|trazodone|mirtazapine|lorazepam|alprazolam|clonazepam|diazepam|temazepam|zolpidem|eszopiclone|warfarin|clopidogrel|rivaroxaban|apixaban|dabigatran)\\b).*");

        // **ENHANCED RULE 4: Check for explicit medication/drug/supplement keywords**
        // * Enhanced to include vitamin-related keywords for better vitamin detection
        boolean hasStrongMedicationIndicators = lowerLine.matches(".*(\\bmedication\\b|\\bdrug\\b|\\bprescription\\b|\\bpill\\b|\\bsupplement\\b|\\bvitamin\\b|\\bvitamins\\b|\\bmultivitamin\\b|\\bmulti-vitamin\\b|\\bvit\\s+[a-z0-9]\\b|\\bantibiotic\\b|\\bpainkillers?\\b|\\bmedicine\\b|\\btherapy\\b|\\btreatment\\b).*");
        
        // * Check specifically for vitamin patterns (vitamins might not have typical medication patterns)
        boolean hasVitaminPattern = lowerLine.matches(".*\\b(multi[-\\s]?vitamin|vitamin|vitamins|vit\\s+[a-z0-9]+)\\b.*") ||
                                   lowerLine.matches(".*\\b(ascorbic|ferrous|folic acid|folate|b-complex|calcium|zinc|thiamine|riboflavin|niacin|pyridoxine|cyanocobalamin)\\b.*");        // **ENHANCED FREQUENCY CHECK (more lenient for grouped text)**
        // Enhanced to support prescription notation like "3x a day", "1 cap 3x a day", "per day", etc.
        // * Include all medical abbreviations (OD, BD, BID, TID, QID, QD, HS, PRN) in frequency detection
        boolean hasFrequency = lowerLine.matches(".*(\\b(once|twice|thrice|three times|two times|four times|1x|2x|3x|4x)\\b|\\b(daily|day|days)\\b|\\b(morning|evening|night|noon|bedtime)\\b|\\b(before meal|after meal|with food|on empty stomach)\\b|\\btimes?\\s+(a\\s+)?day\\b|\\bper\\s+day\\b|\\btimes\\s+daily\\b|\\bevery\\s+\\d+\\s+hour|\\bb\\.i\\.d\\b|\\bt\\.i\\.d\\b|\\bq\\.i\\.d\\b|\\bo\\.d\\b|\\bb\\.d\\b|\\bh\\.s\\b|\\bbid\\b|\\btid\\b|\\bqid\\b|\\bqd\\b|\\bod\\b|\\bbd\\b|\\bhs\\b|\\bprn\\b|\\b\\d+\\s*(cap|tab|tablet|capsule|pill)\\s+\\d+x\\s+a\\s+day\\b|\\b\\d+\\s*(cap|tab|tablet|capsule|pill)\\s+per\\s+day\\b).*");        // **ENHANCED DURATION CHECK**
        // Enhanced to calculate duration from quantity notation like "cap#21" = 21 days if taken once daily
        boolean hasDuration = lowerLine.matches(".*(\\bfor\\s+\\d+|\\d+\\s+(day|days|week|weeks|month|months)\\b|\\bcourse\\s+of|\\btreatment\\s+period).*") ||
                             lowerLine.matches(".*\\b(cap|tab|tablet|capsule)\\s*#\\s*\\d+\\b.*");  // Implicit duration from quantity// **ADDITIONAL VALIDATION: Reject obvious non-medication patterns**
        // Reject lines that look like code/UI structure patterns
        if (lowerLine.matches(".*\\b(private|public|protected)\\s+(static\\s+)?(final\\s+)?\\w+\\s+\\w+.*") ||
            lowerLine.matches(".*\\w*layout\\w*\\s+(\\w*container|\\w*schedule|\\w*view).*") ||
            lowerLine.matches(".*\\d+usaces.*") ||
            lowerLine.matches(".*[a-z]+\\d+[a-z]+.*") ||  // Mixed alphanumeric that looks like code
            lowerLine.matches(".*\\b[a-z]+\\d{2,}[a-z]+\\b.*") ||  // FIXED: More specific pattern for code-like terms (letters+digits+letters)
            lowerLine.matches(".*[;{}\\[\\]()]+.*")) {  // Contains programming syntax characters
            Log.d(TAG, "Non-medication pattern detected in line: " + line);
            return false;
        }

        // **ENHANCED VALIDATION RULES (more strict to prevent false positives):**
        // Accept if one of these conditions is met:
        // 1. Has clear dosage information (most important)
        // 2. Has medication pattern AND (medical terms OR frequency OR duration)
        // 3. Has medical terms AND frequency
        // 4. Has strong medication indicators AND (frequency OR duration)
        // 5. Has frequency AND duration AND at least one other medical indicator

        // * Enhanced validation: Allow vitamins even if they don't have typical medication patterns
        // Vitamins are valid if they:
        // 1. Have vitamin pattern AND (frequency OR duration OR medical terms), OR
        // 2. Meet standard medication validation rules
        boolean isValidMedication = hasDosage ||
                                   (hasMedicationPattern && (hasMedicalTerms || hasFrequency || hasDuration)) ||
                                   (hasMedicalTerms && hasFrequency) ||
                                   (hasStrongMedicationIndicators && (hasFrequency || hasDuration)) ||
                                   (hasFrequency && hasDuration && (hasMedicalTerms || hasStrongMedicationIndicators || hasMedicationPattern)) ||
                                   (hasVitaminPattern && (hasFrequency || hasDuration || hasMedicalTerms || hasStrongMedicationIndicators)); // * Vitamins can pass with just pattern + frequency/duration// **ENHANCED BLACKLIST CHECK: More targeted exclusions**
        // First check for programming/UI/technical terms that should NEVER be medications
        String[] programmingTerms = {
            "private", "public", "protected", "static", "class", "interface", "void", "int", "string", "boolean",
            "linearlayout", "relativelayout", "constraintlayout", "framelayout", "scrollview", "recyclerview",
            "textview", "imageview", "button", "edittext", "listview", "gridview", "webview", "videoview",
            "container", "adapter", "fragment", "activity", "intent", "bundle", "context", "view", "widget",
            "onclick", "ontouch", "oncreate", "onresume", "onpause", "onstop", "ondestroy", "onstart",
            "android", "java", "kotlin", "xml", "json", "html", "css", "javascript", "php", "sql", "database",
            "arraylist", "hashmap", "vector", "iterator", "exception", "try", "catch", "finally", "throw",
            "import", "export", "extends", "implements", "override", "super", "this", "new", "delete",
            "usaces", "9usaces", "layout", "margin", "padding", "gravity", "orientation", "visibility",
            "drawable", "bitmap", "canvas", "paint", "animation", "transition", "drawable", "selector",
            "manifest", "gradle", "build", "compile", "debug", "release", "version", "sdk", "api",
            "firebase", "notification", "broadcast", "service", "receiver", "provider", "permission"
        };        for (String programmingTerm : programmingTerms) {
            // Use word boundary matching to avoid false positives like "ointment" containing "int"
            if (lowerLine.matches(".*\\b" + programmingTerm.toLowerCase() + "\\b.*")) {
                Log.d(TAG, "Programming/UI term detected: " + programmingTerm + " in line: " + line);
                return false;
            }
        }

        // Then check for other non-medical blacklisted terms only if no strong medical indicators
        if (!hasDosage && !hasMedicalTerms && !hasStrongMedicationIndicators && !hasMedicationPattern) {
            String[] generalBlacklistedTerms = {"facebook", "messenger", "youtube", "instagram", "whatsapp", "google", "settings", "camera", "app", "browser", "email", "social", "media", "network", "wifi", "bluetooth", "phone", "contacts", "gallery", "music", "video", "games", "entertainment", "download", "install", "update", "software"};            for (String blacklisted : generalBlacklistedTerms) {
                // Use word boundary matching for consistent behavior
                if (lowerLine.matches(".*\\b" + blacklisted.toLowerCase() + "\\b.*")) {
                    Log.d(TAG, "General blacklisted term detected: " + blacklisted + " in line: " + line);
                    return false;
                }
            }
        }

        Log.d(TAG, String.format("Enhanced medication check for '%s': dosage=%b, medical=%b, pattern=%b, strong=%b, freq=%b, duration=%b -> %b",
               line, hasDosage, hasMedicalTerms, hasMedicationPattern, hasStrongMedicationIndicators, hasFrequency, hasDuration, isValidMedication));

        return isValidMedication;
    }

    // Enhanced scheduling with meal timing and hour-based intervals
    private void scheduleMedicationUnified(MedicationInfo info) {
        if (info == null) {
            return;
        }
        // * Last-resort name inference: if name was stripped earlier, try to infer from intakeSchedule
        if (info.name == null || info.name.isEmpty()) {
            String scheduleLine = info.intakeSchedule == null ? "" : info.intakeSchedule.toLowerCase();
            String inferred = extractMedicationNameFromLine(scheduleLine);
            if (inferred == null || inferred.isEmpty()) {
                java.util.regex.Matcher inferSimple = java.util.regex.Pattern
                    .compile("(?i)\\b(ors|erceflora|cefixime|ceelin|tiki-tiki)\\b")
                    .matcher(scheduleLine);
                if (inferSimple.find()) {
                    String token = inferSimple.group(1);
                    inferred = token.substring(0, 1).toUpperCase() + token.substring(1).toLowerCase();
                }
            }
            if (inferred != null && !inferred.isEmpty()) {
                info.name = inferred;
            }
            if (info.name == null || info.name.isEmpty()) {
                return;
            }
        }
        
        // * Log conditional medication status
        if (info.isConditional) {
            Log.d(TAG, "Scheduling conditional medication: '" + info.name + "' - Condition: '" + info.conditionalNote + "'");
            // * Ensure conditional medications use 1 day duration unless explicitly specified
            if (info.duration > 1 && info.conditionalNote.isEmpty()) {
                Log.d(TAG, "Conditional medication with duration > 1 day, but keeping explicit duration: " + info.duration);
            }
        }

        String lower = info.intakeSchedule.toLowerCase().trim();
        
        // Check for meal timing
        boolean beforeMeals = lower.contains("before meal") || lower.contains("before eating");
        boolean afterMeals = lower.contains("after meal") || lower.contains("after eating");
        boolean withFood = lower.contains("with food") || lower.contains("with meal");
        
        // Check for specific hour intervals
        boolean isEvery6Hours = lower.contains("every 6 hours") || lower.contains("6 hours");
        boolean isEvery8Hours = lower.contains("every 8 hours") || lower.contains("8 hours");
        boolean isEvery12Hours = lower.contains("every 12 hours") || lower.contains("12 hours");
        
        // Enhanced frequency detection
        boolean isSixTimesDaily = lower.contains("every 4 hours") || lower.contains("4 hours");
        boolean isFourTimesDaily = lower.contains("four times") || lower.contains("4 times") ||
                                  lower.contains("4x") || lower.contains("qid") ||
                                  lower.contains("q.i.d") || lower.contains("four time") ||
                                  lower.contains("4 time") || lower.contains("4 daily") ||
                                  isEvery6Hours;

        boolean isThriceDaily = lower.contains("thrice") || lower.contains("three times") ||
                               lower.contains("3 times") || lower.contains("3x") ||
                               lower.contains("three time") || lower.contains("3 time") ||
                               lower.contains("3 daily") || lower.contains("three daily") ||
                               lower.contains("tid") || lower.contains("t.i.d") ||
                               isEvery8Hours;

        boolean isTwiceDaily = lower.contains("twice") || lower.contains("two times") ||
                              lower.contains("2 times") || lower.contains("2x") ||
                              lower.contains("two time") || lower.contains("2 time") ||
                              lower.contains("2 daily") || lower.contains("two daily") ||
                              lower.contains("bid") || lower.contains("b.i.d") ||
                              isEvery12Hours;

        // * Check for generic "N times a day" patterns (e.g., "5 times a day", "6 times a day")
        int genericFrequency = 0;
        Pattern genericFreqPattern = Pattern.compile("(\\d+)\\s+times?\\s+(?:a\\s+)?day");
        Matcher genericFreqMatcher = genericFreqPattern.matcher(lower);
        if (genericFreqMatcher.find()) {
            genericFrequency = Integer.parseInt(genericFreqMatcher.group(1));
            Log.d(TAG, "Detected generic frequency: " + genericFrequency + " times a day");
        }

        boolean isOnceDaily = !isSixTimesDaily && !isFourTimesDaily && !isThriceDaily && !isTwiceDaily && genericFrequency == 0;

        Log.d(TAG, "Enhanced frequency detection:");
        Log.d(TAG, "  Six times daily: " + isSixTimesDaily + " (every 4 hours)");
        Log.d(TAG, "  Four times daily: " + isFourTimesDaily + " (every 6 hours: " + isEvery6Hours + ")");
        Log.d(TAG, "  Thrice daily: " + isThriceDaily + " (every 8 hours: " + isEvery8Hours + ")");
        Log.d(TAG, "  Twice daily: " + isTwiceDaily + " (every 12 hours: " + isEvery12Hours + ")");
        Log.d(TAG, "  Generic frequency: " + genericFrequency + " times a day");
        Log.d(TAG, "  Once daily: " + isOnceDaily);
        Log.d(TAG, "  Meal timing - Before: " + beforeMeals + ", After: " + afterMeals + ", With food: " + withFood);

        // Create all medications using enhanced scheduling
        Calendar today = Calendar.getInstance();
        today.setTimeInMillis(TimeUtils.getCorrectedTimeMillis());
        Calendar currentTime = Calendar.getInstance();
        currentTime.setTimeInMillis(TimeUtils.getCorrectedTimeMillis());

        int totalCreated = 0;
        int currentHour = currentTime.get(Calendar.HOUR_OF_DAY);

        Log.d(TAG, "=== ENHANCED SMART SCHEDULING (SCAN) ===");
        Log.d(TAG, "Medication: '" + info.name + "'");
        Log.d(TAG, "Duration: " + info.duration + " days");
        Log.d(TAG, "Current time: " + currentHour + ":" + String.format("%02d", currentTime.get(Calendar.MINUTE)));
        
        // Pediatric validation if medication is pediatric
        if (info.isPediatric) {
            Log.d(TAG, "Pediatric medication detected: " + info.name);
            // Apply pediatric priority boost
            double priorityBoost = pediatricValidator.getPediatricPriorityBoost(info.name);
            Log.d(TAG, "Pediatric priority boost: " + priorityBoost);
        }

        for (int day = 0; day < info.duration; day++) {
            Calendar dayCal = (Calendar) today.clone();
            dayCal.add(Calendar.DAY_OF_MONTH, day);
            String dateKey = dayCal.get(Calendar.YEAR) + "-" +
                    String.format("%02d", (dayCal.get(Calendar.MONTH) + 1)) + "-" +
                    String.format("%02d", dayCal.get(Calendar.DAY_OF_MONTH));
            
            boolean isToday = (day == 0);
            
            if (info.isConditional) {
                // * Conditional/PRN meds: always create at least one entry per day
                // Do not gate by current time to ensure visibility even if scanned late in the day
                int prnHour = 8; // default morning time
                createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, prnHour, "8am");
                totalCreated++;
            } else if (isSixTimesDaily) {
                // 6 times daily: 6am, 10am, 2pm, 6pm, 10pm, 2am (every 4 hours)
                if (!isToday || currentHour < 6) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 6, "6am");
                    totalCreated++;
                }
                if (!isToday || currentHour < 10) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 10, "10am");
                    totalCreated++;
                }
                if (!isToday || currentHour < 14) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 14, "2pm");
                    totalCreated++;
                }
                if (!isToday || currentHour < 18) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 18, "6pm");
                    totalCreated++;
                }
                if (!isToday || currentHour < 22) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 22, "10pm");
                    totalCreated++;
                }
                if (!isToday || currentHour < 24) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 2, "2am");
                    totalCreated++;
                }
            } else if (isFourTimesDaily) {
                // 4 times daily: 6am, 12pm, 6pm, 12am (or every 6 hours)
                if (!isToday || currentHour < 6) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 6, "6am");
                    totalCreated++;
                }
                if (!isToday || currentHour < 12) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 12, "12pm");
                    totalCreated++;
                }
                if (!isToday || currentHour < 18) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 18, "6pm");
                    totalCreated++;
                }
                if (!isToday || currentHour < 24) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 0, "12am");
                    totalCreated++;
                }
            } else if (isThriceDaily) {
                // 3 times daily: 8am, 2pm, 8pm (or every 8 hours)
                if (!isToday || currentHour < 8) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 8, "8am");
                    totalCreated++;
                }
                if (!isToday || currentHour < 14) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 14, "2pm");
                    totalCreated++;
                }
                if (!isToday || currentHour < 20) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 20, "8pm");
                    totalCreated++;
                }
            } else if (isTwiceDaily) {
                // 2 times daily: 8am, 8pm (or every 12 hours)
                if (!isToday || currentHour < 8) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 8, "8am");
                    totalCreated++;
                }
                if (!isToday || currentHour < 20) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, 20, "8pm");
                    totalCreated++;
                }
            } else if (genericFrequency > 0) {
                // * Handle generic frequencies (e.g., 5x, 6x, etc.) - distribute evenly throughout the day
                int hoursBetweenDoses = 24 / genericFrequency;
                for (int dose = 0; dose < genericFrequency; dose++) {
                    int doseHour = dose * hoursBetweenDoses;
                    if (!isToday || currentHour < doseHour) {
                        String timeLabel = formatTimeLabel(doseHour);
                        createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, doseHour, timeLabel);
                        totalCreated++;
                    }
                }
                Log.d(TAG, "Scheduled " + genericFrequency + " times daily at " + hoursBetweenDoses + " hour intervals");
            } else {
                // Once daily: 8am (or adjust based on meal timing)
                int morningHour = 8;
                if (beforeMeals) {
                    morningHour = 7; // 7am before breakfast
                } else if (afterMeals) {
                    morningHour = 9; // 9am after breakfast
                } else if (withFood) {
                    morningHour = 8; // 8am with breakfast
                }
                
                if (!isToday || currentHour < morningHour) {
                    createUnifiedMedicationEntry(dateKey, info.name, info.intakeSchedule, info.duration, dayCal, morningHour, morningHour + "am");
                    totalCreated++;
                }
            }

            Log.d(TAG, "  Day " + (day + 1) + " running total: " + totalCreated);
        }

        Log.d(TAG, "=== ENHANCED SCAN SCHEDULING COMPLETE ===");
        Log.d(TAG, "Total created: " + totalCreated + " doses for " + info.name);
        Log.d(TAG, "Duration scheduled: " + info.duration + " days");
        
        // * Verify vitamin scheduling with Toast
        boolean isVitamin = isVitaminMedication(info.name);
        if (isVitamin) {
            Log.d(TAG, "✓ VITAMIN SCHEDULING VERIFIED - Medication: '" + info.name + "', Duration: " + info.duration + " days, Total doses: " + totalCreated);
            if (info.duration != 7 && !info.isConditional) {
                Log.w(TAG, "⚠️ WARNING: Vitamin has duration " + info.duration + " days (expected 7 days default)");
                showToast("⚠️ Vitamin duration warning: " + info.duration + " days");
            } else {
                showToast("✓ Vitamin scheduled: " + info.name + " (" + totalCreated + " doses, " + info.duration + " days)");
            }
        } else {
            // Show success toast for non-vitamins too
            showToast("✓ Scheduled: " + info.name + " (" + totalCreated + " doses, " + info.duration + " days)");
        }
        
        Log.d(TAG, "Enhanced scheduling applied: Meal timing and hour intervals considered");
        Log.d(TAG, "===============================");
    }

    /**
     * * Helper method to format hour (0-23) into readable time label (e.g., "8am", "2pm", "12am")
     */
    private String formatTimeLabel(int hour) {
        if (hour == 0) {
            return "12am";
        } else if (hour < 12) {
            return hour + "am";
        } else if (hour == 12) {
            return "12pm";
        } else {
            return (hour - 12) + "pm";
        }
    }

    // NEW: Unified entry creation matching MedicinescheduleActivity
    private void createUnifiedMedicationEntry(String dateKey, String medName, String intakeSchedule,
                                              int duration, Calendar dayCal, int hour, String timeLabel) {
        try {
            // * Validate Firebase reference is available
            if (dbRef == null) {
                Log.e(TAG, "✗ Firebase database reference is null - cannot save medication");
                return;
            }

            // Create proper calendar for time calculation
            Calendar medicationTime = Calendar.getInstance();
            medicationTime.setTimeInMillis(TimeUtils.getCorrectedTimeMillis());

            // Set the date from dayCal properly
            medicationTime.set(Calendar.YEAR, dayCal.get(Calendar.YEAR));
            medicationTime.set(Calendar.MONTH, dayCal.get(Calendar.MONTH));
            medicationTime.set(Calendar.DAY_OF_MONTH, dayCal.get(Calendar.DAY_OF_MONTH));

            // Set the specific time
            medicationTime.set(Calendar.HOUR_OF_DAY, hour);
            medicationTime.set(Calendar.MINUTE, 0);
            medicationTime.set(Calendar.SECOND, 0);
            medicationTime.set(Calendar.MILLISECOND, 0);

            String uniqueId = java.util.UUID.randomUUID().toString() + "_" + timeLabel;

            // Create the medication entry using Firebase's MedicineSchedule structure
            java.util.Map<String, Object> medicationData = new java.util.HashMap<>();
            medicationData.put("id", uniqueId);
            medicationData.put("medicineName", medName);
            medicationData.put("intakeSchedule", intakeSchedule);
            medicationData.put("time", medicationTime.getTimeInMillis());
            medicationData.put("durationInDays", duration); // IMPORTANT: Include duration
            medicationData.put("isDeleted", false);
            medicationData.put("isCompleted", false);
            medicationData.put("completionDate", "");
            medicationData.put("userId", com.example.med_sample.utils.PasswordHasher.hashPassword(userId));

            // Save to Firebase with enhanced error handling
            dbRef.child(dateKey).child(uniqueId).setValue(medicationData)
                .addOnSuccessListener(aVoid -> {
                    Log.d(TAG, "✓ Saved: " + uniqueId + " (" + medName + ") at " + hour + ":00 for " + dateKey);
                })
                .addOnFailureListener(e -> {
                    // * Enhanced error logging for Firebase/Google Play Services issues
                    String errorMsg = e.getMessage();
                    String errorClass = e.getClass().getSimpleName();
                    Log.e(TAG, "✗ Failed to save: " + uniqueId + " (" + medName + ")");
                    Log.e(TAG, "   Error type: " + errorClass);
                    Log.e(TAG, "   Error message: " + errorMsg);
                    
                    // * Log stack trace for SecurityException (Google Play Services issues)
                    if (e instanceof SecurityException) {
                        Log.e(TAG, "   SECURITY EXCEPTION - Google Play Services issue detected:");
                        Log.e(TAG, "   This may indicate Firebase/Google services configuration problem");
                        e.printStackTrace();
                    }
                });
        } catch (Exception e) {
            // * Catch any unexpected errors during entry creation
            Log.e(TAG, "✗ Exception creating medication entry: " + e.getMessage());
            Log.e(TAG, "   Medicine: " + medName + ", Date: " + dateKey + ", Time: " + hour + ":00");
            e.printStackTrace();
        }
    }
}