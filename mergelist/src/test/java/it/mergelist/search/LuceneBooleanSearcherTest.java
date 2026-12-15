package it.mergelist.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import it.mergelist.index.ColumnIndexer;
import it.mergelist.models.TableColumn;
import it.mergelist.search.MergeListSearcher.Result;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LuceneBooleanSearcherTest {

    @TempDir
    Path dir;

    private static TableColumn column(String tableId, int index, Set<String> values) {
        return new TableColumn(tableId + ":" + index, tableId, "Page " + tableId, "h" + index, values,
                values.size(), 0);
    }

    @Test
    void slidesExample() throws IOException {
        try (ColumnIndexer indexer = new ColumnIndexer(dir)) {
            indexer.add(column("Q", 0, Set.of("Roma", "La Spezia", "Milano", "Vienna")));
            indexer.add(column("Q", 1, Set.of("Roma", "Milano")));
            indexer.add(column("X1", 0, Set.of("Roma", "La Spezia", "Milano", "Napoli")));
            indexer.add(column("X2", 0, Set.of("Roma")));
            indexer.add(column("X11", 0, Set.of("roma", "MILANO", "Bari")));
            indexer.add(column("X73", 0, Set.of("Roma", "La Spezia", "Milano")));
        }
        try (LuceneBooleanSearcher lucene = new LuceneBooleanSearcher(dir)) {
            List<Result> results = lucene.search("Q:0", 10);
            assertEquals(List.of("X1:0", "X73:0", "X11:0", "X2:0"), results.stream().map(Result::id).toList());
            assertEquals(List.of(3, 3, 2, 1), results.stream().map(Result::overlap).toList());
            assertThrows(IllegalArgumentException.class, () -> lucene.search("nope:0", 3));
            assertEquals(List.of(), lucene.search(Set.of("-", ""), null, 3)); // only null values
        }
    }

    /** Same random columns as the brute force test: Lucene must return exactly what MergeList returns. */
    @Test
    void agreesWithMergeListOnRandomColumns() throws IOException {
        Random random = new Random(42);
        try (ColumnIndexer indexer = new ColumnIndexer(dir)) {
            for (int table = 0; table < 100; table++) {
                for (int col = 0; col < 3; col++) {
                    Set<String> values = new HashSet<>();
                    int size = 1 + random.nextInt(15);
                    for (int i = 0; i < size; i++) {
                        values.add("v" + random.nextInt(40));
                    }
                    indexer.add(column("T" + table, col, values));
                }
            }
        }
        try (MergeListSearcher mergeList = new MergeListSearcher(dir);
             LuceneBooleanSearcher lucene = new LuceneBooleanSearcher(dir)) {
            for (int table = 0; table < 100; table++) {
                for (int col = 0; col < 3; col++) {
                    String id = "T" + table + ":" + col;
                    assertEquals(mergeList.search(id, 10).results(), lucene.search(id, 10), id);
                }
            }
        }
    }

    /** A query with more values than Lucene's default limit of 1,024 clauses. */
    @Test
    void longQueries() throws IOException {
        Set<String> many = new HashSet<>();
        for (int i = 0; i < 3000; i++) {
            many.add("value" + i);
        }
        try (ColumnIndexer indexer = new ColumnIndexer(dir)) {
            indexer.add(column("A", 0, many));
            indexer.add(column("B", 0, Set.of("value1", "value2", "other")));
        }
        try (LuceneBooleanSearcher lucene = new LuceneBooleanSearcher(dir)) {
            List<Result> results = lucene.search("A:0", 10);
            assertEquals(1, results.size());
            assertEquals(2, results.get(0).overlap());
        }
    }
}
