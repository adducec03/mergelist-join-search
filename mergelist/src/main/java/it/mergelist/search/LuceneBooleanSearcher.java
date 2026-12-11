package it.mergelist.search;

import it.mergelist.importer.Normalizer;
import it.mergelist.index.ColumnIndexer;
import it.mergelist.search.MergeListSearcher.Result;
import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.apache.lucene.document.Document;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause.Occur;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.ConstantScoreQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.FSDirectory;

/**
 * Baseline: the same top-k search done by Lucene itself, to compare its speed with MergeList (PLAN.md §7).
 *
 * <p>The query is an OR of one clause per query value; every clause scores 1, so the score of a column is the
 * number of query values it contains, i.e. the overlap. Lucene sorts by score (descending) and breaks ties by
 * docId (ascending), the same order as MergeList.
 */
public class LuceneBooleanSearcher implements Closeable {

    private final DirectoryReader reader;
    private final IndexSearcher searcher;

    public LuceneBooleanSearcher(Path indexDir) throws IOException {
        reader = DirectoryReader.open(FSDirectory.open(indexDir));
        searcher = new IndexSearcher(reader);
        // default limit is 1,024 clauses; some columns have thousands of values (one clause each)
        IndexSearcher.setMaxClauseCount(Integer.MAX_VALUE);
    }

    /** Top-k columns joinable with the column columnId; its own table is excluded. */
    public List<Result> search(String columnId, int k) throws IOException {
        TopDocs hits = searcher.search(new TermQuery(new Term(ColumnIndexer.ID, columnId)), 1);
        if (hits.scoreDocs.length == 0) {
            throw new IllegalArgumentException("colonna non trovata nell'indice: " + columnId);
        }
        Document query = reader.storedFields().document(hits.scoreDocs[0].doc);
        return search(Set.of(query.getValues(ColumnIndexer.VALUES)), query.get(ColumnIndexer.TABLE_ID), k);
    }

    /** Top-k columns for a set of values (normalized as in the index); columns of excludedTableId are left out. */
    public List<Result> search(Set<String> queryValues, String excludedTableId, int k) throws IOException {
        Set<String> values = Normalizer.normalizeAll(queryValues);
        if (values.isEmpty()) {
            return List.of();
        }
        BooleanQuery.Builder query = new BooleanQuery.Builder();
        for (String value : values) {
            // a column matching this value gets +1
            query.add(new ConstantScoreQuery(new TermQuery(new Term(ColumnIndexer.VALUES, value))), Occur.SHOULD);
        }
        if (excludedTableId != null) {
            query.add(new TermQuery(new Term(ColumnIndexer.TABLE_ID, excludedTableId)), Occur.MUST_NOT);
        }

        List<Result> results = new ArrayList<>();
        StoredFields stored = reader.storedFields();
        for (ScoreDoc hit : searcher.search(query.build(), k).scoreDocs) {
            Document doc = stored.document(hit.doc);
            results.add(new Result(doc.get(ColumnIndexer.ID), doc.get(ColumnIndexer.TABLE_ID),
                    doc.get(ColumnIndexer.HEADER), doc.get(ColumnIndexer.PAGE), Math.round(hit.score)));
        }
        return results;
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }
}
