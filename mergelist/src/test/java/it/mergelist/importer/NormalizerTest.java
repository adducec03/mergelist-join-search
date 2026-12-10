package it.mergelist.importer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Set;
import org.junit.jupiter.api.Test;

class NormalizerTest {

    @Test
    void lowerCaseAndTrim() {
        assertEquals("roma", Normalizer.normalize("  Roma "));
        assertEquals("roma", Normalizer.normalize("ROMA"));
    }

    @Test
    void collapsesSpaces() {
        assertEquals("new york", Normalizer.normalize("New   York"));
        assertEquals("new york", Normalizer.normalize("New\tYork"));
        assertEquals("new york", Normalizer.normalize("New York")); // non-breaking space
    }

    @Test
    void keepsAccentsAndPunctuation() {
        assertEquals("città", Normalizer.normalize("Città"));
        assertEquals("u.s.a.", Normalizer.normalize("U.S.A."));
        assertEquals("1,234", Normalizer.normalize("1,234"));
    }

    @Test
    void unicodeCompatibilityFormsBecomeEqual() {
        assertEquals("fi", Normalizer.normalize("ﬁ"));   // ligature "fi"
        assertEquals("12", Normalizer.normalize("１２"));     // full-width digits
    }

    @Test
    void nullMarkersAreDropped() {
        for (String marker : new String[] {"", "   ", "-", "–", "—", "N/A", "na", "NULL", "None", "?"}) {
            assertNull(Normalizer.normalize(marker), marker);
        }
        assertNull(Normalizer.normalize(null));
    }

    @Test
    void normalizeAllMergesEqualValuesAndDropsNulls() {
        assertEquals(Set.of("roma", "milano"),
                Normalizer.normalizeAll(Set.of("Roma", "roma ", "Milano", "-", "")));
    }
}
