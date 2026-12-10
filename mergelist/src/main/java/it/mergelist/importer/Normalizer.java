package it.mergelist.importer;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Normalizes cell values so that "Roma", " roma " and "ROMA" become the same value "roma" (PLAN.md §4).
 * The same normalization must be used when building the index and when running a query.
 */
public final class Normalizer {

    /** Values meaning "no value": they are dropped. */
    private static final Set<String> NULL_VALUES = Set.of("", "-", "–", "—", "n/a", "na", "null", "none", "?");

    private static final Pattern SPACES = Pattern.compile("\\s+");

    private Normalizer() {
    }

    /**
     * Returns the normalized value, or null if the value is empty or a null marker.
     * Steps: Unicode NFKC (e.g. non-breaking space -> space), lower case, trim, collapse spaces.
     * Accents and punctuation are kept.
     */
    public static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String v = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFKC);
        v = v.toLowerCase(Locale.ROOT).trim();
        v = SPACES.matcher(v).replaceAll(" ");
        return NULL_VALUES.contains(v) ? null : v;
    }

    /** Normalizes every value and drops the null ones; values that become equal are kept once. */
    public static Set<String> normalizeAll(Set<String> values) {
        Set<String> result = new HashSet<>();
        for (String value : values) {
            String normalized = normalize(value);
            if (normalized != null) {
                result.add(normalized);
            }
        }
        return result;
    }
}
