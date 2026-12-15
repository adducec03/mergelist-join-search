package it.mergelist.search;

import it.mergelist.importer.Normalizer;
import it.mergelist.index.ColumnIndexer;
import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.lucene.document.Document;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.LeafReaderContext;
import org.apache.lucene.index.PostingsEnum;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.index.Term;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.Bits;
import org.apache.lucene.util.BytesRef;

/**
 * Joinable table search with the MergeList algorithm (PLAN.md §6, slides "First solution (MergeList)").
 *
 * <p>For every value of the query column the whole posting list is read from the Lucene index and the
 * counter of every column found is incremented (set2count). The candidates are then sorted by counter,
 * i.e. by overlap |Q ∩ X|, and the first k are returned.
 */
public class MergeListSearcher implements Closeable {

    /** One column of the result. */
    public record Result(String id, String tableId, String header, String page, int overlap) {
    }

    /**
     * Results plus the cost of the search: how many query values were found in the dictionary
     * (posting lists read), how many postings were read in total and how many columns had overlap &gt; 0.
     */
    public record SearchResult(List<Result> results, int queryValues, int postingListsRead, long postingsRead,
                               int candidates) {
    }

    private final DirectoryReader reader;
    private final IndexSearcher searcher;

    /** Opens the index written by ColumnIndexer. */
    public MergeListSearcher(Path indexDir) throws IOException {
        reader = DirectoryReader.open(FSDirectory.open(indexDir));
        searcher = new IndexSearcher(reader);
    }

    /** Top-k columns joinable with the column columnId (e.g. "tableId:2"); its own table is excluded. */
    public SearchResult search(String columnId, int k) throws IOException {
        Document query = column(columnId);
        Set<String> values = Set.of(query.getValues(ColumnIndexer.VALUES));
        return search(values, query.get(ColumnIndexer.TABLE_ID), k);
    }

    /**
     * Top-k columns for a set of values. The values are normalized as in the index.
     * Columns of excludedTableId (may be null) are left out.
     */
    public SearchResult search(Set<String> queryValues, String excludedTableId, int k) throws IOException {
        Set<String> values = Normalizer.normalizeAll(queryValues);

        // 1. MergeList: read the whole posting list of every query value and count the columns
        Map<Integer, Integer> set2count = new HashMap<>();
        int postingListsRead = 0;
        long postingsRead = 0;
        for (String value : values) {
            BytesRef term = new BytesRef(value);
            boolean found = false;
            // the index is split into segments: the posting list of a value is spread over them
            for (LeafReaderContext segment : reader.leaves()) {
                Terms terms = segment.reader().terms(ColumnIndexer.VALUES);
                if (terms == null) {
                    continue;
                }
                TermsEnum dictionary = terms.iterator();
                if (!dictionary.seekExact(term)) {
                    continue;
                }
                found = true;
                PostingsEnum postings = dictionary.postings(null, PostingsEnum.NONE);
                Bits liveDocs = segment.reader().getLiveDocs(); // null = no deleted documents
                for (int doc = postings.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = postings.nextDoc()) {
                    postingsRead++;
                    if (liveDocs == null || liveDocs.get(doc)) {
                        set2count.merge(segment.docBase + doc, 1, Integer::sum);
                    }
                }
            }
            if (found) {
                postingListsRead++;
            }
        }

        // 2. leave out the columns of the query table
        if (excludedTableId != null) {
            for (int doc : docsOfTable(excludedTableId)) {
                set2count.remove(doc);
            }
        }

        // 3. sort the candidates by overlap (descending), ties by docId (ascending), and keep the first k
        List<Map.Entry<Integer, Integer>> candidates = new ArrayList<>(set2count.entrySet());
        candidates.sort((a, b) -> a.getValue().equals(b.getValue())
                ? Integer.compare(a.getKey(), b.getKey())
                : Integer.compare(b.getValue(), a.getValue()));

        List<Result> results = new ArrayList<>();
        StoredFields stored = reader.storedFields();
        for (Map.Entry<Integer, Integer> candidate : candidates.subList(0, Math.min(k, candidates.size()))) {
            Document doc = stored.document(candidate.getKey());
            results.add(new Result(doc.get(ColumnIndexer.ID), doc.get(ColumnIndexer.TABLE_ID),
                    doc.get(ColumnIndexer.HEADER), doc.get(ColumnIndexer.PAGE), candidate.getValue()));
        }
        return new SearchResult(results, values.size(), postingListsRead, postingsRead, candidates.size());
    }

    /** The values of the column columnId, as stored in the index (normalized). */
    public Set<String> values(String columnId) throws IOException {
        return Set.of(column(columnId).getValues(ColumnIndexer.VALUES));
    }

    /** The stored document of a column (id, table_id, header, page, values); fails if the id is not in the index. */
    public Document column(String columnId) throws IOException {
        TopDocs hits = searcher.search(new TermQuery(new Term(ColumnIndexer.ID, columnId)), 1);
        if (hits.scoreDocs.length == 0) {
            throw new IllegalArgumentException("colonna non trovata nell'indice: " + columnId);
        }
        return reader.storedFields().document(hits.scoreDocs[0].doc);
    }

    /**
     * DocIds of all the columns of a table: the posting list of the term tableId in the field table_id,
     * read like the posting lists of the values.
     */
    private Set<Integer> docsOfTable(String tableId) throws IOException {
        Set<Integer> docs = new HashSet<>();
        BytesRef term = new BytesRef(tableId);
        for (LeafReaderContext segment : reader.leaves()) {
            Terms terms = segment.reader().terms(ColumnIndexer.TABLE_ID);
            if (terms == null) {
                continue;
            }
            TermsEnum dictionary = terms.iterator();
            if (dictionary.seekExact(term)) {
                PostingsEnum postings = dictionary.postings(null, PostingsEnum.NONE);
                for (int doc = postings.nextDoc(); doc != DocIdSetIterator.NO_MORE_DOCS; doc = postings.nextDoc()) {
                    docs.add(segment.docBase + doc);
                }
            }
        }
        return docs;
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }
}
