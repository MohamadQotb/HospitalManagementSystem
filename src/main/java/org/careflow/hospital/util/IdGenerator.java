package org.careflow.hospital.util;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Identifiable;

import java.util.List;

/**
 * Utility for generating sequential, prefix-based entity IDs (e.g. USR-1001).
 */
public final class IdGenerator {
    private static final int STARTING_NUMBER = 1001;

    private IdGenerator() {
    }

    /**
     * Generates the next ID in the format {@code <prefix>-<number>}, starting at 1001
     * or incrementing the highest existing numeric suffix for the given prefix.
     */
    public static String nextId(String prefix, List<? extends Identifiable> existingItems) {
        if (prefix == null || prefix.isBlank()) {
            throw new InvalidOperationException("ID prefix must not be empty.");
        }

        String normalizedPrefix = prefix.trim() + "-";
        int maxNumber = STARTING_NUMBER - 1;

        if (existingItems != null) {
            for (Identifiable item : existingItems) {
                if (item == null || item.getId() == null) {
                    continue;
                }
                String id = item.getId().trim();
                if (!id.startsWith(normalizedPrefix)) {
                    continue;
                }
                String suffix = id.substring(normalizedPrefix.length());
                try {
                    int parsed = Integer.parseInt(suffix);
                    if (parsed > maxNumber) {
                        maxNumber = parsed;
                    }
                } catch (NumberFormatException ignored) {
                    // Ignore non-numeric IDs so legacy/custom IDs do not break sequence generation.
                }
            }
        }

        return normalizedPrefix + (maxNumber + 1);
    }
}
