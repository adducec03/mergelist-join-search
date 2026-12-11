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

    @Test
    void bandsAndPercentiles() {
        assertEquals("1-10", Experiments.bandOf(1));
        assertEquals("11-50", Experiments.bandOf(11));
        assertEquals("51-200", Experiments.bandOf(200));
        assertEquals(">200", Experiments.bandOf(201));
        List<Double> sorted = List.of(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0);
        assertEquals(5.0, Experiments.percentile(sorted, 50));
        assertEquals(10.0, Experiments.percentile(sorted, 95));
    }

    @Test
    void e3MeasuresEveryMethodAndBand() throws IOException {
        Path index = dir.resolve("bands");
        Random random = new Random(3);
        int[] sizes = {5, 30, 120, 300};
        try (ColumnIndexer indexer = new ColumnIndexer(index)) {
            for (int table = 0; table < 40; table++) {
                Set<String> values = new HashSet<>();
                int size = sizes[table % 4];
                while (values.size() < size) {
                    values.add("v" + random.nextInt(1000));
                }
                indexer.add(new TableColumn("T" + table + ":0", "T" + table, "Page", "h", values, size, 0));
            }
        }
        Path out = dir.resolve("e3");
        List<String> summary = Experiments.e3(index, index, out, 3, 42, 10);

        List<String> measures = Files.readAllLines(out.resolve("measures.csv"));
        // full: 4 bands x 3 queries x 2 methods; p10: 4 x 3 x 3 methods
        assertEquals(1 + 24 + 36, measures.size());
        assertTrue(measures.stream().skip(1).allMatch(row -> row.endsWith(",true")), "all methods agree");
        assertTrue(summary.contains(summary.stream().filter(r -> r.startsWith("p10,bruteforce,all,12,")).findFirst()
                .orElseThrow()));
        assertTrue(Files.exists(out.resolve("latency_vs_query_size.png")));
        assertTrue(Files.exists(out.resolve("mergelist_latency_vs_postings.png")));
    }
}
