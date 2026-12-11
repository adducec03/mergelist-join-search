package it.mergelist.eval;

import it.mergelist.index.ColumnIndexer;
import it.mergelist.search.BruteForceSearcher;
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
import java.util.Random;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.store.FSDirectory;

/** Experiments of docs/report/EXPERIMENTS.md. Every experiment writes its CSV files into its own folder. */
public final class Experiments {

    private Experiments() {
    }

    /** Outcome of E2. */
    public record E2Summary(int queries, int identical, int sameOverlaps) {
    }

    /**
     * E2 — correctness on real data: for random columns of the index, the top-k of MergeList must be the same
     * as the top-k of the brute force (the oracle).
     * Writes queries.csv (one row per query) and summary.csv into outDir.
     */
    public static E2Summary e2(Path indexDir, Path outDir, int queries, long seed, int k) throws IOException {
        List<String> queryIds = randomColumnIds(indexDir, queries, seed);
        BruteForceSearcher bruteForce = new BruteForceSearcher(indexDir);

        List<String> rows = new ArrayList<>(List.of(
                "query_id,query_values,identical,same_overlaps,mergelist_ms,bruteforce_ms"));
        int identical = 0;
        int sameOverlaps = 0;
        double mergeListMs = 0;
        double bruteForceMs = 0;
        try (MergeListSearcher mergeList = new MergeListSearcher(indexDir)) {
            for (String id : queryIds) {
                long start = System.nanoTime();
                SearchResult merge = mergeList.search(id, k);
                double mMs = (System.nanoTime() - start) / 1e6;
                start = System.nanoTime();
                List<Result> brute = bruteForce.search(id, k);
                double bMs = (System.nanoTime() - start) / 1e6;

                boolean same = merge.results().equals(brute);
                boolean sameOv = overlaps(merge.results()).equals(overlaps(brute));
                identical += same ? 1 : 0;
                sameOverlaps += sameOv ? 1 : 0;
                mergeListMs += mMs;
                bruteForceMs += bMs;
                rows.add(String.join(",", csv(id), String.valueOf(merge.queryValues()), String.valueOf(same),
                        String.valueOf(sameOv), format(mMs), format(bMs)));
            }
        }

        Files.createDirectories(outDir);
        Files.write(outDir.resolve("queries.csv"), rows);
        int n = queryIds.size();
        Files.write(outDir.resolve("summary.csv"), List.of(
                "index,columns,queries,seed,k,identical,same_overlaps,percent_same_overlaps,"
                        + "mean_mergelist_ms,mean_bruteforce_ms",
                String.join(",", csv(indexDir.getFileName().toString()), String.valueOf(bruteForce.size()),
                        String.valueOf(n), String.valueOf(seed), String.valueOf(k), String.valueOf(identical),
                        String.valueOf(sameOverlaps), format(100.0 * sameOverlaps / n),
                        format(mergeListMs / n), format(bruteForceMs / n))));
        return new E2Summary(n, identical, sameOverlaps);
    }

    /** n distinct column ids drawn at random (fixed seed) from the index. */
    static List<String> randomColumnIds(Path indexDir, int n, long seed) throws IOException {
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir))) {
            List<Integer> docs = new ArrayList<>();
            for (int doc = 0; doc < reader.maxDoc(); doc++) {
                docs.add(doc);
            }
            Collections.shuffle(docs, new Random(seed));
            StoredFields stored = reader.storedFields();
            List<String> ids = new ArrayList<>();
            for (int doc : docs.subList(0, Math.min(n, docs.size()))) {
                ids.add(stored.document(doc).get(ColumnIndexer.ID));
            }
            return ids;
        }
    }

    private static List<Integer> overlaps(List<Result> results) {
        return results.stream().map(Result::overlap).toList();
    }

    /** A CSV field: quoted, because column ids may contain commas. */
    static String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
