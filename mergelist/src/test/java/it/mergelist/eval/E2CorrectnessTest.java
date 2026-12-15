package it.mergelist.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class E2CorrectnessTest {

    @TempDir
    Path dir;

    @Test
    void mergeListEqualsBruteForce() throws IOException {
        Path out = dir.resolve("e2");
        E2Correctness.Summary summary = E2Correctness.run(TestIndexes.random(dir.resolve("idx")), out, 30, 42, 10);
        assertEquals(30, summary.queries());
        assertEquals(30, summary.identical());
        assertEquals(30, summary.sameOverlaps());

        List<String> rows = Files.readAllLines(out.resolve("queries.csv"));
        assertEquals(31, rows.size()); // header + 30 queries
        assertTrue(rows.get(1).startsWith("\"T"), rows.get(1)); // ids are quoted
        List<String> summaryRows = Files.readAllLines(out.resolve("summary.csv"));
        assertTrue(summaryRows.get(1).contains(",30,42,10,30,30,100.000,"), summaryRows.get(1));
    }
}
