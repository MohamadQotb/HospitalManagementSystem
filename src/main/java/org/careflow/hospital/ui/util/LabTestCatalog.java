package org.careflow.hospital.ui.util;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Preset catalog of common hospital lab & diagnostic tests and their default prices
 * for use in consultation workflows and billing previews.
 */
public final class LabTestCatalog {
    private static final Map<String, Double> DEFAULT_TESTS;

    static {
        Map<String, Double> tests = new LinkedHashMap<>();
        tests.put("Complete Blood Count (CBC)", 35.00);
        tests.put("Lipid Panel", 50.00);
        tests.put("Blood Glucose (Fasting)", 25.00);
        tests.put("Urinalysis", 20.00);
        tests.put("Chest X-Ray", 85.00);
        tests.put("Electrocardiogram (ECG)", 65.00);
        tests.put("Liver Function Panel (LFT)", 55.00);
        tests.put("Kidney Function Panel (RFT)", 55.00);
        tests.put("Thyroid Panel (TSH/T3/T4)", 70.00);
        tests.put("HbA1c", 40.00);
        DEFAULT_TESTS = Collections.unmodifiableMap(tests);
    }

    private LabTestCatalog() {}

    public static Map<String, Double> getAllTests() {
        return DEFAULT_TESTS;
    }

    public static List<String> getTestNames() {
        return List.copyOf(DEFAULT_TESTS.keySet());
    }

    public static Optional<Double> getDefaultPrice(String testName) {
        if (testName == null || testName.isBlank()) {
            return Optional.empty();
        }
        String trimmed = testName.trim();
        Double exact = DEFAULT_TESTS.get(trimmed);
        if (exact != null) {
            return Optional.of(exact);
        }
        for (Map.Entry<String, Double> entry : DEFAULT_TESTS.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(trimmed)) {
                return Optional.of(entry.getValue());
            }
        }
        return Optional.empty();
    }

    public static double getDefaultPriceOrZero(String testName) {
        return getDefaultPrice(testName).orElse(0.0);
    }

    public static boolean contains(String testName) {
        return getDefaultPrice(testName).isPresent();
    }
}
