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

class BruteForceSearcherTest {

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
            indexer.add(column("X1", 0, Set.of("Roma", "La Spezia", "Milano", "Napoli")));
            indexer.add(column("X2", 0, Set.of("Roma")));
            indexer.add(column("X11", 0, Set.of("roma", "MILANO", "Bari")));
            indexer.add(column("X73", 0, Set.of("Roma", "La Spezia", "Milano")));
        }
        BruteForceSearcher bruteForce = new BruteForceSearcher(dir);
        assertEquals(5, bruteForce.size());
        List<Result> results = bruteForce.search("Q:0", 3);
        assertEquals(List.of("X1:0", "X73:0", "X11:0"), results.stream().map(Result::id).toList());
        assertEquals(List.of(3, 3, 2), results.stream().map(Result::overlap).toList());
        assertThrows(IllegalArgumentException.class, () -> bruteForce.search("nope:0", 3));
    }

    /**
     * 300 random columns (fixed seed) over a small vocabulary, so that overlaps and ties are frequent.
     * Every column is used as a query: MergeList must return exactly what brute force returns.
     */
    @Test
    void mergeListAgreesWithBruteForceOnRandomColumns() throws IOException {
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
        BruteForceSearcher bruteForce = new BruteForceSearcher(dir);
        try (MergeListSearcher mergeList = new MergeListSearcher(dir)) {
            for (int table = 0; table < 100; table++) {
                for (int col = 0; col < 3; col++) {
                    String id = "T" + table + ":" + col;
                    assertEquals(bruteForce.search(id, 10), mergeList.search(id, 10).results(), id);
                }
            }
        }
    }
}
