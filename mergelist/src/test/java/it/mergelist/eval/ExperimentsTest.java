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

    @Test
    void e4MeasuresTheSameQueriesOnGrowingIndexes() throws IOException {
        Path indexes = dir.resolve("indexes");
        Path csvDir = dir.resolve("csv");
        Files.createDirectories(csvDir);
        Random random = new Random(5);
        int[] sizes = {5, 30, 120, 300};
        List<TableColumn> columns = new java.util.ArrayList<>();
        for (int table = 0; table < 40; table++) {
            Set<String> values = new HashSet<>();
            while (values.size() < sizes[table % 4]) {
                values.add("v" + random.nextInt(1000));
            }
            columns.add(new TableColumn("T" + table + ":0", "T" + table, "Page", "h", values, values.size(), 0));
        }
        // "small" = first 20 tables, "big" = all 40: every column of small is also in big
        for (String name : List.of("small", "big")) {
            int n = name.equals("small") ? 20 : 40;
            try (ColumnIndexer indexer = new ColumnIndexer(indexes.resolve(name))) {
                for (TableColumn c : columns.subList(0, n)) {
                    indexer.add(c);
                }
            }
            Files.write(csvDir.resolve(name + ".csv"), List.of("index,tables,columns_read,columns_indexed,seconds,size_mb",
                    name + "," + n + "," + n + "," + n + ",1,0.1"));
        }
        Path out = dir.resolve("e4");
        List<String> summary = Experiments.e4(indexes, List.of("small", "big"), csvDir, out, 2, 42, 10);
        assertEquals(1 + 4, summary.size()); // 2 indexes x 2 methods
        assertTrue(summary.get(1).startsWith("small,20,20,1,0.1,"), summary.get(1));
        assertTrue(summary.stream().skip(1).allMatch(r -> r.endsWith(",8")), "all 8 queries agree with MergeList");
        assertTrue(Files.exists(out.resolve("e4_indexing.png")));
        assertTrue(Files.exists(out.resolve("e4_latency.png")));
        assertTrue(Experiments.distinctValues(indexes.resolve("big")) > Experiments.distinctValues(indexes.resolve("small")));
    }
}
