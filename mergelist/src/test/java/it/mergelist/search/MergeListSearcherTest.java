package it.mergelist.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.mergelist.index.ColumnIndexer;
import it.mergelist.models.TableColumn;
import it.mergelist.search.MergeListSearcher.Result;
import it.mergelist.search.MergeListSearcher.SearchResult;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The example of the slides: Query = {Roma, La Spezia, Milano, Vienna}. */
class MergeListSearcherTest {

    @TempDir
    Path dir;

    private static TableColumn column(String tableId, String header, String... values) {
        return new TableColumn(tableId + ":0", tableId, "Page " + tableId, header, Set.of(values), values.length, 0);
    }

    @BeforeEach
    void buildIndex() throws IOException {
        try (ColumnIndexer indexer = new ColumnIndexer(dir)) {
            indexer.add(column("Q", "city", "Roma", "La Spezia", "Milano", "Vienna"));  // the query column
            indexer.add(new TableColumn("Q:1", "Q", "Page Q", "same table", Set.of("roma", "milano"), 2, 0));
            indexer.add(column("X1", "city", "Roma", "La Spezia", "Milano", "Napoli")); // overlap 3
            indexer.add(column("X2", "city", "Roma"));                                  // overlap 1
            indexer.add(column("X11", "city", "roma", "MILANO", "Bari"));                // overlap 2
            indexer.add(column("X45", "city", "Roma", "Milano"));                        // overlap 2
            indexer.add(column("X5", "city", "Torino"));                                 // overlap 0
            indexer.add(column("X73", "city", "Roma", "La Spezia", "Milano"));           // overlap 3
        }
    }

    private static List<String> ids(SearchResult result) {
        return result.results().stream().map(Result::id).toList();
    }

    private static List<Integer> overlaps(SearchResult result) {
        return result.results().stream().map(Result::overlap).toList();
    }

    @Test
    void topKBySlidesExample() throws IOException {
        try (MergeListSearcher searcher = new MergeListSearcher(dir)) {
            SearchResult result = searcher.search("Q:0", 4);
            // ties are ordered by insertion order (docId): X1 before X73, X11 before X45
            assertEquals(List.of("X1:0", "X73:0", "X11:0", "X45:0"), ids(result));
            assertEquals(List.of(3, 3, 2, 2), overlaps(result));
        }
    }

    @Test
    void queryTableAndColumnsWithoutOverlapAreLeftOut() throws IOException {
        try (MergeListSearcher searcher = new MergeListSearcher(dir)) {
            SearchResult result = searcher.search("Q:0", 100);
            assertEquals(5, result.results().size()); // X1, X73, X11, X45, X2 (not Q:0, Q:1, X5)
            assertTrue(ids(result).stream().noneMatch(id -> id.startsWith("Q:") || id.equals("X5:0")));
            assertEquals(5, result.candidates());
        }
    }

    @Test
    void reportsTheCostOfTheSearch() throws IOException {
        try (MergeListSearcher searcher = new MergeListSearcher(dir)) {
            SearchResult result = searcher.search("Q:0", 10);
            assertEquals(4, result.queryValues());
            assertEquals(4, result.postingListsRead());  // also "vienna": it is in the query column itself
            // roma: Q:0, Q:1, X1, X2, X11, X45, X73 = 7; la spezia: Q:0, X1, X73 = 3;
            // milano: Q:0, Q:1, X1, X11, X45, X73 = 6; vienna: Q:0 = 1
            assertEquals(17, result.postingsRead());
        }
    }

    @Test
    void searchByValuesIsNormalized() throws IOException {
        try (MergeListSearcher searcher = new MergeListSearcher(dir)) {
            SearchResult result = searcher.search(Set.of(" ROMA", "Bari", "Oslo", "-"), null, 2);
            assertEquals(List.of("X11:0", "Q:0"), ids(result)); // X11 has roma + bari; then docId order
            assertEquals(List.of(2, 1), overlaps(result));
            assertEquals(3, result.queryValues());     // "-" is a null value
            assertEquals(2, result.postingListsRead()); // "oslo" is not in the dictionary
        }
    }

    @Test
    void resultsCarryHeaderAndPage() throws IOException {
        try (MergeListSearcher searcher = new MergeListSearcher(dir)) {
            Result first = searcher.search("Q:0", 1).results().get(0);
            assertEquals("X1", first.tableId());
            assertEquals("city", first.header());
            assertEquals("Page X1", first.page());
        }
    }

    @Test
    void unknownColumnIsAnError() throws IOException {
        try (MergeListSearcher searcher = new MergeListSearcher(dir)) {
            assertThrows(IllegalArgumentException.class, () -> searcher.search("nope:0", 10));
        }
    }
}
