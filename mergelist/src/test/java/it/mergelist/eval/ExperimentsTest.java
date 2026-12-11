package it.mergelist.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.mergelist.index.ColumnIndexer;
import it.mergelist.models.TableColumn;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExperimentsTest {

    @TempDir
    Path dir;

    private Path randomIndex() throws IOException {
        Path index = dir.resolve("idx");
        Random random = new Random(7);
        try (ColumnIndexer indexer = new ColumnIndexer(index)) {
            for (int table = 0; table < 50; table++) {
                for (int col = 0; col < 2; col++) {
                    Set<String> values = new HashSet<>();
                    for (int i = 0; i < 1 + random.nextInt(10); i++) {
                        values.add("v" + random.nextInt(30));
                    }
                    String id = "T" + table + ",x:" + col; // a comma in the id, as in some DBpedia ids
                    indexer.add(new TableColumn(id, "T" + table + ",x", "Page", "h", values, values.size(), 0));
                }
            }
        }
        return index;
    }

    @Test
    void e2FindsMergeListEqualToBruteForce() throws IOException {
        Path out = dir.resolve("e2");
        Experiments.E2Summary summary = Experiments.e2(randomIndex(), out, 30, 42, 10);
        assertEquals(30, summary.queries());
        assertEquals(30, summary.identical());
        assertEquals(30, summary.sameOverlaps());

        List<String> rows = Files.readAllLines(out.resolve("queries.csv"));
        assertEquals(31, rows.size()); // header + 30 queries
        assertTrue(rows.get(1).startsWith("\"T"), rows.get(1)); // ids are quoted
        List<String> summaryRows = Files.readAllLines(out.resolve("summary.csv"));
        assertTrue(summaryRows.get(1).contains(",30,42,10,30,30,100.000,"), summaryRows.get(1));
    }

    @Test
    void randomQueriesAreReproducible() throws IOException {
        Path index = randomIndex();
        assertEquals(Experiments.randomColumnIds(index, 10, 42), Experiments.randomColumnIds(index, 10, 42));
    }
}
