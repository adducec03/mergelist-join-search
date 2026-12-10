package it.mergelist.index;

import it.mergelist.importer.Normalizer;
import it.mergelist.models.TableColumn;
import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Set;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field.Store;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.IndexWriterConfig.OpenMode;
import org.apache.lucene.store.FSDirectory;

/**
 * Writes the Lucene index used by MergeList: one document per column (PLAN.md §5).
 *
 * <p>Every distinct normalized value of a column is a term of the field "values", so Lucene builds
 * for each value the posting list of the columns that contain it.
 */
public class ColumnIndexer implements Closeable {

    public static final String ID = "id";
    public static final String TABLE_ID = "table_id";
    public static final String HEADER = "header";
    public static final String PAGE = "page";
    public static final String VALUES = "values";

    private final IndexWriter writer;

    /** Creates a new index in dir (an existing index there is replaced). */
    public ColumnIndexer(Path dir) throws IOException {
        IndexWriterConfig config = new IndexWriterConfig();
        config.setOpenMode(OpenMode.CREATE);
        config.setRAMBufferSizeMB(256); // fewer, larger flushes to disk
        writer = new IndexWriter(FSDirectory.open(dir), config);
    }

    /**
     * Adds one column. Returns false (and adds nothing) if no value is left after normalization:
     * such a column can never have an overlap with a query.
     */
    public boolean add(TableColumn column) throws IOException {
        Set<String> values = Normalizer.normalizeAll(column.getValues());
        Document doc = new Document();
        int indexedValues = 0;
        for (String value : values) {
            // Lucene cannot index a term longer than 32,766 bytes: such a value is skipped
            if (value.getBytes(StandardCharsets.UTF_8).length <= IndexWriter.MAX_TERM_LENGTH) {
                doc.add(new StringField(VALUES, value, Store.YES));
                indexedValues++;
            }
        }
        if (indexedValues == 0) {
            return false;
        }
        doc.add(new StringField(ID, column.getId(), Store.YES));
        doc.add(new StringField(TABLE_ID, column.getTableId(), Store.YES));
        doc.add(new StoredField(HEADER, column.getColumnName()));
        doc.add(new StoredField(PAGE, column.getTableName()));
        writer.addDocument(doc);
        return true;
    }

    /** Number of documents (columns) written so far. */
    public int numDocs() {
        return writer.getDocStats().numDocs;
    }

    /** Saves the index to disk. */
    @Override
    public void close() throws IOException {
        writer.close();
    }
}
