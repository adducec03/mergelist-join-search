package it.mergelist.index;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.mergelist.models.TableColumn;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import org.apache.lucene.document.Document;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.FSDirectory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ColumnIndexerTest {

    @TempDir
    Path dir;

    private static TableColumn column(String tableId, int index, String header, Set<String> values) {
        return new TableColumn(tableId + ":" + index, tableId, "Page " + tableId, header, values, values.size(), 0);
    }

    /** Builds an index with three columns, one of which has only null values. */
    private void buildIndex() throws IOException {
        try (ColumnIndexer indexer = new ColumnIndexer(dir)) {
            assertTrue(indexer.add(column("T1", 0, "city", Set.of("Roma ", "Milano", "Torino"))));
            assertTrue(indexer.add(column("T2", 1, "capital", Set.of("ROMA", "Parigi"))));
            assertFalse(indexer.add(column("T3", 0, "notes", Set.of("-", "n/a", ""))));
            assertEquals(2, indexer.numDocs());
        }
    }

    private static long postingListLength(IndexSearcher searcher, String value) throws IOException {
        return searcher.count(new TermQuery(new Term(ColumnIndexer.VALUES, value)));
    }

    @Test
    void valuesAreNormalizedAndBecomePostingLists() throws IOException {
        buildIndex();
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(dir))) {
            IndexSearcher searcher = new IndexSearcher(reader);
            assertEquals(2, reader.numDocs());
            assertEquals(2, postingListLength(searcher, "roma"));   // "Roma " and "ROMA"
            assertEquals(1, postingListLength(searcher, "milano"));
            assertEquals(0, postingListLength(searcher, "Roma"));   // only the normalized form is indexed
            assertEquals(0, postingListLength(searcher, "n/a"));    // null values are not indexed
        }
    }

    @Test
    void storedFieldsCanBeReadBack() throws IOException {
        buildIndex();
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(dir))) {
            IndexSearcher searcher = new IndexSearcher(reader);
            TopDocs hits = searcher.search(new TermQuery(new Term(ColumnIndexer.ID, "T1:0")), 1);
            assertEquals(1, hits.totalHits.value);

            Document doc = reader.storedFields().document(hits.scoreDocs[0].doc);
            assertEquals("T1", doc.get(ColumnIndexer.TABLE_ID));
            assertEquals("city", doc.get(ColumnIndexer.HEADER));
            assertEquals("Page T1", doc.get(ColumnIndexer.PAGE));
            String[] values = doc.getValues(ColumnIndexer.VALUES);
            Arrays.sort(values);
            assertArrayEquals(new String[] {"milano", "roma", "torino"}, values);
        }
    }

    @Test
    void tooLongValuesAreSkipped() throws IOException {
        String huge = "x".repeat(40_000);
        try (ColumnIndexer indexer = new ColumnIndexer(dir)) {
            assertFalse(indexer.add(column("T1", 0, "text", Set.of(huge))));
            assertTrue(indexer.add(column("T2", 0, "text", Set.of(huge, "ok"))));
        }
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(dir))) {
            assertEquals(1, reader.numDocs());
        }
    }

    @Test
    void anExistingIndexIsReplaced() throws IOException {
        buildIndex();
        buildIndex();
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(dir))) {
            assertEquals(2, reader.numDocs());
        }
    }
}
