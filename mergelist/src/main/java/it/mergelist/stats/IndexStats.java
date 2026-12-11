package it.mergelist.stats;

import it.mergelist.index.ColumnIndexer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.MultiTerms;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.BytesRef;

/**
 * Value frequency in the data lake, read from the index (PLAN.md D11): for every distinct value, the length of its
 * posting list (docFreq) is the number of columns that contain it, i.e. what MergeList reads when the value is in
 * the query.
 */
public final class IndexStats {

    /** How many of the most frequent values are kept (the top 20 go into top_values.csv). */
    static final int TOP = 1000;
    private static final int TOP_CSV = 20;

    /** A value and the number of columns that contain it. */
    public record ValueCount(String value, int columns) {
    }

    private long distinctValues;
    private long postings;
    private final TreeMap<Integer, Long> postingLengths = new TreeMap<>();
    private final List<ValueCount> top; // most frequent first

    private IndexStats(List<ValueCount> top) {
        this.top = top;
    }

    /** Reads the dictionary of the values field of the index in indexDir. */
    public static IndexStats compute(Path indexDir) throws IOException {
        // min-heap on the count: the least frequent of the kept values is dropped first
        PriorityQueue<ValueCount> heap = new PriorityQueue<>(Comparator.comparingInt(ValueCount::columns));
        IndexStats stats = new IndexStats(new ArrayList<>());
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir))) {
            Terms terms = MultiTerms.getTerms(reader, ColumnIndexer.VALUES);
            if (terms != null) {
                TermsEnum te = terms.iterator();
                BytesRef term;
                while ((term = te.next()) != null) {
                    int df = te.docFreq();
                    stats.distinctValues++;
                    stats.postings += df;
                    stats.postingLengths.merge(df, 1L, Long::sum);
                    if (heap.size() < TOP || df > heap.peek().columns()) {
                        heap.add(new ValueCount(term.utf8ToString(), df));
                        if (heap.size() > TOP) {
                            heap.poll();
                        }
                    }
                }
            }
        }
        stats.top.addAll(heap);
        stats.top.sort(Comparator.comparingInt(ValueCount::columns).reversed().thenComparing(ValueCount::value));
        return stats;
    }

    public long distinctValues() {
        return distinctValues;
    }

    /** Total number of postings = sum of the posting list lengths. */
    public long postings() {
        return postings;
    }

    /** Posting list length -> number of values with that length. */
    public Map<Integer, Long> postingLengths() {
        return postingLengths;
    }

    public double meanPostingLength() {
        return distinctValues == 0 ? 0 : (double) postings / distinctValues;
    }

    /** Median posting list length (nearest rank). */
    public int medianPostingLength() {
        long rank = (distinctValues + 1) / 2;
        long seen = 0;
        for (Map.Entry<Integer, Long> e : postingLengths.entrySet()) {
            seen += e.getValue();
            if (seen >= rank) {
                return e.getKey();
            }
        }
        return 0;
    }

    /** Values found in a single column: they can never produce a join. */
    public long singletonValues() {
        return postingLengths.getOrDefault(1, 0L);
    }

    /** The most frequent values, most frequent first (at most TOP). */
    public List<ValueCount> top() {
        return top;
    }

    /** Share of all postings that belong to the n most frequent values (n &lt;= TOP). */
    public double topShareOfPostings(int n) {
        long sum = top.stream().limit(n).mapToLong(ValueCount::columns).sum();
        return postings == 0 ? 0 : (double) sum / postings;
    }

    /** Writes values_summary.csv, posting_length_distribution.csv and top_values.csv into dir. */
    public void writeCsv(String indexName, Path dir) throws IOException {
        Files.createDirectories(dir);
        int max = postingLengths.isEmpty() ? 0 : postingLengths.lastKey();
        Files.write(dir.resolve("values_summary.csv"), List.of(
                "index,distinct_values,postings,mean_posting_length,median_posting_length,max_posting_length,"
                        + "singleton_values,singleton_share,top100_postings_share,top1000_postings_share",
                String.format(Locale.ROOT, "%s,%d,%d,%.2f,%d,%d,%d,%.4f,%.4f,%.4f", indexName, distinctValues,
                        postings, meanPostingLength(), medianPostingLength(), max, singletonValues(),
                        distinctValues == 0 ? 0 : (double) singletonValues() / distinctValues,
                        topShareOfPostings(100), topShareOfPostings(TOP))));

        List<String> lines = new ArrayList<>(List.of("posting_length,values"));
        postingLengths.forEach((length, count) -> lines.add(length + "," + count));
        Files.write(dir.resolve("posting_length_distribution.csv"), lines);

        List<String> topLines = new ArrayList<>(List.of("rank,value,columns,type"));
        for (int i = 0; i < Math.min(TOP_CSV, top.size()); i++) {
            ValueCount v = top.get(i);
            String type = DatasetStats.typeOf(Set.of(v.value())).name().toLowerCase(Locale.ROOT);
            topLines.add((i + 1) + ",\"" + v.value().replace("\"", "\"\"") + "\"," + v.columns() + "," + type);
        }
        Files.write(dir.resolve("top_values.csv"), topLines);
    }
}
