package it.mergelist.eval;

import it.mergelist.index.ColumnIndexer;
import it.mergelist.search.BruteForceSearcher;
import it.mergelist.search.LuceneBooleanSearcher;
import it.mergelist.search.MergeListSearcher;
import it.mergelist.search.MergeListSearcher.Result;
import it.mergelist.search.MergeListSearcher.SearchResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.store.FSDirectory;

/**
 * What the experiments have in common: choosing the query columns, timing the search methods,
 * percentiles and CSV output.
 */
final class Measurements {

    /** Bands of query size (number of values): [min, max]. */
    static final int[][] BANDS = {{1, 10}, {11, 50}, {51, 200}, {201, Integer.MAX_VALUE}};

    /** A query column and its band. */
    record Query(String id, int values, String band) {
    }

    /** One measured search. postingsRead and candidates are -1 for the methods that do not report them. */
    record Measure(String index, Query query, String method, double ms, long postingsRead, int candidates,
                   boolean sameAsMergeList) {
    }

    private Measurements() {
    }

    // ------------------------------------------------------------------ choosing the queries

    /** n distinct column ids drawn at random (fixed seed) from the index. */
    static List<String> randomColumnIds(Path indexDir, int n, long seed) throws IOException {
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir))) {
            List<Integer> docs = shuffledDocs(reader, seed);
            StoredFields stored = reader.storedFields();
            List<String> ids = new ArrayList<>();
            for (int doc : docs.subList(0, Math.min(n, docs.size()))) {
                ids.add(stored.document(doc).get(ColumnIndexer.ID));
            }
            return ids;
        }
    }

    /** perBand random columns (fixed seed) for every band, read from the index in shuffled order. */
    static List<Query> queriesByBand(Path indexDir, int perBand, long seed) throws IOException {
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir))) {
            Map<String, List<Query>> byBand = new TreeMap<>();
            StoredFields stored = reader.storedFields();
            int full = 0;
            for (int doc : shuffledDocs(reader, seed)) {
                var d = stored.document(doc);
                int values = d.getValues(ColumnIndexer.VALUES).length;
                String band = bandOf(values);
                List<Query> list = byBand.computeIfAbsent(band, b -> new ArrayList<>());
                if (list.size() < perBand) {
                    list.add(new Query(d.get(ColumnIndexer.ID), values, band));
                    if (list.size() == perBand && ++full == BANDS.length) {
                        break;
                    }
                }
            }
            List<Query> queries = new ArrayList<>();
            for (int[] band : BANDS) {
                queries.addAll(byBand.getOrDefault(bandName(band), List.of()));
            }
            return queries;
        }
    }

    private static List<Integer> shuffledDocs(DirectoryReader reader, long seed) {
        List<Integer> docs = new ArrayList<>();
        for (int doc = 0; doc < reader.maxDoc(); doc++) {
            docs.add(doc);
        }
        Collections.shuffle(docs, new Random(seed));
        return docs;
    }

    static String bandOf(int values) {
        for (int[] band : BANDS) {
            if (values >= band[0] && values <= band[1]) {
                return bandName(band);
            }
        }
        throw new IllegalArgumentException("query senza valori");
    }

    private static String bandName(int[] band) {
        return band[1] == Integer.MAX_VALUE ? ">" + (band[0] - 1) : band[0] + "-" + band[1];
    }

    // ------------------------------------------------------------------ timing

    /**
     * One method at a time (so that one method does not slow down the others, e.g. with garbage collection):
     * a warm-up pass over all the queries, then a timed pass. The brute force is loaded last, only if requested.
     * The results of Lucene and brute force are compared with those of MergeList.
     */
    static List<Measure> measure(String indexName, Path indexDir, List<Query> queries, int k,
                                 boolean withBruteForce) throws IOException {
        List<Measure> measures = new ArrayList<>();
        Map<String, List<Result>> mergeListResults = new TreeMap<>();

        try (MergeListSearcher mergeList = new MergeListSearcher(indexDir)) {
            for (Query q : queries) { // warm-up: JIT compilation and disk cache
                mergeList.search(q.id(), k);
            }
            for (Query q : queries) {
                long start = System.nanoTime();
                SearchResult merge = mergeList.search(q.id(), k);
                double ms = (System.nanoTime() - start) / 1e6;
                mergeListResults.put(q.id(), merge.results());
                measures.add(new Measure(indexName, q, "mergelist", ms, merge.postingsRead(), merge.candidates(), true));
            }
        }

        try (LuceneBooleanSearcher lucene = new LuceneBooleanSearcher(indexDir)) {
            for (Query q : queries) {
                lucene.search(q.id(), k);
            }
            for (Query q : queries) {
                long start = System.nanoTime();
                List<Result> results = lucene.search(q.id(), k);
                double ms = (System.nanoTime() - start) / 1e6;
                measures.add(new Measure(indexName, q, "lucene", ms, -1, -1,
                        results.equals(mergeListResults.get(q.id()))));
            }
        }

        if (withBruteForce) {
            BruteForceSearcher bruteForce = new BruteForceSearcher(indexDir);
            for (Query q : queries) {
                bruteForce.search(q.id(), k);
            }
            for (Query q : queries) {
                long start = System.nanoTime();
                List<Result> results = bruteForce.search(q.id(), k);
                double ms = (System.nanoTime() - start) / 1e6;
                measures.add(new Measure(indexName, q, "bruteforce", ms, -1, -1,
                        results.equals(mergeListResults.get(q.id()))));
            }
        }
        return measures;
    }

    /** Nearest-rank percentile of sorted values. */
    static double percentile(List<Double> sorted, int p) {
        int rank = (int) Math.ceil(p / 100.0 * sorted.size());
        return sorted.get(Math.max(0, rank - 1));
    }

    // ------------------------------------------------------------------ CSV

    /** Writes one row per measure (measures.csv of E3 and E4). */
    static void writeMeasures(List<Measure> measures, Path file) throws IOException {
        List<String> rows = new ArrayList<>(List.of(
                "index,band,query_id,query_values,method,ms,postings_read,candidates,same_as_mergelist"));
        for (Measure m : measures) {
            rows.add(String.join(",", m.index(), m.query().band(), csv(m.query().id()),
                    String.valueOf(m.query().values()), m.method(), format(m.ms()),
                    m.postingsRead() < 0 ? "" : String.valueOf(m.postingsRead()),
                    m.candidates() < 0 ? "" : String.valueOf(m.candidates()), String.valueOf(m.sameAsMergeList())));
        }
        Files.createDirectories(file.getParent());
        Files.write(file, rows);
    }

    /** A CSV field: quoted, because column ids may contain commas. */
    static String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    static String format(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
