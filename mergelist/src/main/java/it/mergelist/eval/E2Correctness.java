package it.mergelist.eval;

import static it.mergelist.eval.Measurements.csv;
import static it.mergelist.eval.Measurements.format;

import it.mergelist.search.BruteForceSearcher;
import it.mergelist.search.MergeListSearcher;
import it.mergelist.search.MergeListSearcher.Result;
import it.mergelist.search.MergeListSearcher.SearchResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * E2 — correctness on real data (docs/report/EXPERIMENTS.md): for random columns of the index, the top-k of
 * MergeList must be the same as the top-k of the brute force (the oracle).
 */
public final class E2Correctness {

    /** Outcome of E2. */
    public record Summary(int queries, int identical, int sameOverlaps) {
    }

    private E2Correctness() {
    }

    /** Writes queries.csv (one row per query) and summary.csv into outDir. */
    public static Summary run(Path indexDir, Path outDir, int queries, long seed, int k) throws IOException {
        List<String> queryIds = Measurements.randomColumnIds(indexDir, queries, seed);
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
        return new Summary(n, identical, sameOverlaps);
    }

    private static List<Integer> overlaps(List<Result> results) {
        return results.stream().map(Result::overlap).toList();
    }
}
