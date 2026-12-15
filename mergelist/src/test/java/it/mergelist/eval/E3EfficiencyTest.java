package it.mergelist.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class E3EfficiencyTest {

    @TempDir
    Path dir;

    @Test
    void measuresEveryMethodAndBand() throws IOException {
        Path index = TestIndexes.build(dir.resolve("bands"), TestIndexes.columnsInAllBands(3));
        Path out = dir.resolve("e3");
        List<String> summary = E3Efficiency.run(index, index, out, 3, 42, 10);

        List<String> measures = Files.readAllLines(out.resolve("measures.csv"));
        // full: 4 bands x 3 queries x 2 methods; p10: 4 x 3 x 3 methods
        assertEquals(1 + 24 + 36, measures.size());
        assertTrue(measures.stream().skip(1).allMatch(row -> row.endsWith(",true")), "all methods agree");
        assertTrue(summary.stream().anyMatch(r -> r.startsWith("p10,bruteforce,all,12,")));
        assertTrue(Files.exists(out.resolve("latency_vs_query_size.png")));
        assertTrue(Files.exists(out.resolve("mergelist_latency_vs_postings.png")));
    }
}
