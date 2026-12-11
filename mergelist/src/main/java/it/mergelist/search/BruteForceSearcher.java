package it.mergelist.search;

import it.mergelist.importer.Normalizer;
import it.mergelist.index.ColumnIndexer;
import it.mergelist.search.MergeListSearcher.Result;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.lucene.document.Document;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.MultiBits;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.Bits;

/**
 * The obvious, slow way to find the top-k columns: compute |Q ∩ X| for every column X of the index.
 * No posting lists are used, so it is the oracle MergeList must agree with (CLAUDE.md).
 *
 * <p>All the columns of the index are loaded into memory once: use it on a small index (e.g. p10).
 */
public class BruteForceSearcher {

    /** A column loaded from the index. */
    private record Column(String id, String tableId, String header, String page, Set<String> values) {
    }

    /** Columns in docId order, so that ties are broken as in MergeList. */
    private final List<Column> columns = new ArrayList<>();
    private final Map<String, Column> byId = new HashMap<>();

    /** Loads every column of the index into memory. */
    public BruteForceSearcher(Path indexDir) throws IOException {
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir))) {
            StoredFields stored = reader.storedFields();
            Bits liveDocs = MultiBits.getLiveDocs(reader); // null = no deleted documents
            for (int doc = 0; doc < reader.maxDoc(); doc++) {
                if (liveDocs != null && !liveDocs.get(doc)) {
                    continue;
                }
                Document d = stored.document(doc);
                Column column = new Column(d.get(ColumnIndexer.ID), d.get(ColumnIndexer.TABLE_ID),
                        d.get(ColumnIndexer.HEADER), d.get(ColumnIndexer.PAGE),
                        Set.of(d.getValues(ColumnIndexer.VALUES)));
                columns.add(column);
                byId.put(column.id(), column);
            }
        }
    }

    /** Number of columns loaded. */
    public int size() {
        return columns.size();
    }

    /** Top-k columns joinable with the column columnId; its own table is excluded. */
    public List<Result> search(String columnId, int k) {
        Column query = byId.get(columnId);
        if (query == null) {
            throw new IllegalArgumentException("colonna non trovata nell'indice: " + columnId);
        }
        return search(query.values(), query.tableId(), k);
    }

    /** Top-k columns for a set of values (normalized as in the index); columns of excludedTableId are left out. */
    public List<Result> search(Set<String> queryValues, String excludedTableId, int k) {
        Set<String> query = Normalizer.normalizeAll(queryValues);
        List<Result> candidates = new ArrayList<>();
        for (Column column : columns) {
            if (column.tableId().equals(excludedTableId)) {
                continue;
            }
            int overlap = 0;
            for (String value : query) {
                if (column.values().contains(value)) {
                    overlap++;
                }
            }
            if (overlap > 0) {
                candidates.add(new Result(column.id(), column.tableId(), column.header(), column.page(), overlap));
            }
        }
        // stable sort: equal overlaps keep the docId order
        candidates.sort(Comparator.comparingInt(Result::overlap).reversed());
        return candidates.subList(0, Math.min(k, candidates.size()));
    }
}
