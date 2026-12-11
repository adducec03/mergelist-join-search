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
import org.apache.lucene.index.MultiTerms;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.store.FSDirectory;
import org.knowm.xchart.BitmapEncoder;
import org.knowm.xchart.BitmapEncoder.BitmapFormat;
import org.knowm.xchart.XYChart;
import org.knowm.xchart.XYChartBuilder;
import org.knowm.xchart.XYSeries.XYSeriesRenderStyle;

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

    // ------------------------------------------------------------------ E3

    /** Bands of query size (number of values): [min, max]. */
    static final int[][] BANDS = {{1, 10}, {11, 50}, {51, 200}, {201, Integer.MAX_VALUE}};

    /** A query column and its band. */
    record Query(String id, int values, String band) {
    }

    /** One measured search. postingsRead and candidates are -1 for the methods that do not report them. */
    record Measure(String index, Query query, String method, double ms, long postingsRead, int candidates,
                   boolean sameAsMergeList) {
    }

    /**
     * E3 — efficiency. On the full index: MergeList vs Lucene BooleanQuery; on the p10 index: MergeList vs Lucene vs
     * brute force. Queries: perBand random columns (fixed seed) for each band of BANDS. The methods are measured one
     * at a time: a warm-up pass over all the queries, then all the queries are timed once.
     * Writes measures.csv, summary.csv and two charts into outDir.
     */
    public static List<String> e3(Path fullIndex, Path p10Index, Path outDir, int perBand, long seed, int k)
            throws IOException {
        List<Measure> measures = new ArrayList<>();
        measures.addAll(measure("full", fullIndex, queriesByBand(fullIndex, perBand, seed), k, false));
        measures.addAll(measure("p10", p10Index, queriesByBand(p10Index, perBand, seed), k, true));

        Files.createDirectories(outDir);
        List<String> rows = new ArrayList<>(List.of(
                "index,band,query_id,query_values,method,ms,postings_read,candidates,same_as_mergelist"));
        for (Measure m : measures) {
            rows.add(String.join(",", m.index(), m.query().band(), csv(m.query().id()),
                    String.valueOf(m.query().values()), m.method(), format(m.ms()),
                    m.postingsRead() < 0 ? "" : String.valueOf(m.postingsRead()),
                    m.candidates() < 0 ? "" : String.valueOf(m.candidates()), String.valueOf(m.sameAsMergeList())));
        }
        Files.write(outDir.resolve("measures.csv"), rows);
        List<String> summary = summary(measures);
        Files.write(outDir.resolve("summary.csv"), summary);
        charts(measures, outDir);
        return summary;
    }

    /** perBand random columns (fixed seed) for every band, read from the index in shuffled order. */
    static List<Query> queriesByBand(Path indexDir, int perBand, long seed) throws IOException {
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir))) {
            List<Integer> docs = new ArrayList<>();
            for (int doc = 0; doc < reader.maxDoc(); doc++) {
                docs.add(doc);
            }
            Collections.shuffle(docs, new Random(seed));
            Map<String, List<Query>> byBand = new TreeMap<>();
            StoredFields stored = reader.storedFields();
            int full = 0;
            for (int doc : docs) {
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

    /**
     * One method at a time (so that one method does not slow down the others, e.g. with garbage collection):
     * a warm-up pass over all the queries, then a timed pass. The brute force is loaded last, only if requested.
     * The results of Lucene and brute force are compared with those of MergeList.
     */
    private static List<Measure> measure(String indexName, Path indexDir, List<Query> queries, int k,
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

    /** One row per (index, method, band) plus one per (index, method) over all bands. */
    private static List<String> summary(List<Measure> measures) {
        Map<String, List<Measure>> groups = new TreeMap<>();
        for (Measure m : measures) {
            groups.computeIfAbsent(m.index() + "|" + m.method() + "|" + m.query().band(), g -> new ArrayList<>()).add(m);
            groups.computeIfAbsent(m.index() + "|" + m.method() + "|all", g -> new ArrayList<>()).add(m);
        }
        List<String> rows = new ArrayList<>(List.of(
                "index,method,band,queries,mean_ms,p50_ms,p95_ms,mean_postings_read,mean_candidates,same_as_mergelist"));
        for (Map.Entry<String, List<Measure>> group : groups.entrySet()) {
            String[] key = group.getKey().split("\\|");
            List<Measure> ms = group.getValue();
            List<Double> times = ms.stream().map(Measure::ms).sorted().toList();
            double mean = times.stream().mapToDouble(Double::doubleValue).average().orElse(0);
            boolean hasCosts = ms.get(0).postingsRead() >= 0;
            rows.add(String.join(",", key[0], key[1], key[2], String.valueOf(ms.size()), format(mean),
                    format(percentile(times, 50)), format(percentile(times, 95)),
                    hasCosts ? format(ms.stream().mapToLong(Measure::postingsRead).average().orElse(0)) : "",
                    hasCosts ? format(ms.stream().mapToInt(Measure::candidates).average().orElse(0)) : "",
                    String.valueOf(ms.stream().filter(Measure::sameAsMergeList).count())));
        }
        return rows;
    }

    /** Nearest-rank percentile of sorted values. */
    static double percentile(List<Double> sorted, int p) {
        int rank = (int) Math.ceil(p / 100.0 * sorted.size());
        return sorted.get(Math.max(0, rank - 1));
    }

    /** latency_vs_query_size.png (full index) and mergelist_latency_vs_postings.png (full index). */
    private static void charts(List<Measure> measures, Path outDir) throws IOException {
        System.setProperty("java.awt.headless", "true");
        XYChart bySize = logLog("Latenza per query (indice completo)", "valori nella query", "ms");
        for (String method : List.of("mergelist", "lucene")) {
            List<Measure> ms = measures.stream()
                    .filter(m -> m.index().equals("full") && m.method().equals(method)).toList();
            if (!ms.isEmpty()) {
                bySize.addSeries(method, ms.stream().map(m -> (double) m.query().values()).toList(),
                        ms.stream().map(m -> Math.max(m.ms(), 0.001)).toList());
            }
        }
        BitmapEncoder.saveBitmap(bySize, outDir.resolve("latency_vs_query_size").toString(), BitmapFormat.PNG);

        XYChart byPostings = logLog("MergeList: latenza e posting letti (indice completo)", "posting letti", "ms");
        List<Measure> merge = measures.stream()
                .filter(m -> m.index().equals("full") && m.method().equals("mergelist") && m.postingsRead() > 0)
                .toList();
        if (!merge.isEmpty()) {
            byPostings.addSeries("mergelist", merge.stream().map(m -> (double) m.postingsRead()).toList(),
                    merge.stream().map(m -> Math.max(m.ms(), 0.001)).toList());
        }
        BitmapEncoder.saveBitmap(byPostings, outDir.resolve("mergelist_latency_vs_postings").toString(),
                BitmapFormat.PNG);
    }

    private static XYChart logLog(String title, String xTitle, String yTitle) {
        XYChart chart = new XYChartBuilder().width(900).height(600).title(title)
                .xAxisTitle(xTitle + " (scala log)").yAxisTitle(yTitle + " (scala log)").build();
        chart.getStyler().setDefaultSeriesRenderStyle(XYSeriesRenderStyle.Scatter);
        chart.getStyler().setXAxisLogarithmic(true);
        chart.getStyler().setYAxisLogarithmic(true);
        return chart;
    }

    // ------------------------------------------------------------------ E4

    /**
     * E4 — scalability. The same queries (perBand per band, drawn from the smallest index; the indexes are built on the
     * first N tables, so every query column is in all of them) are run on growing indexes. For every index: indexing
     * time and size (from results/index/<name>.csv), number of distinct values, latency of MergeList and Lucene.
     * Writes measures.csv, summary.csv and two charts into outDir.
     *
     * @param indexes names of the indexes, from the smallest to the largest (e.g. p10, p25, p50, full)
     */
    public static List<String> e4(Path indexDir, List<String> indexes, Path indexCsvDir, Path outDir, int perBand,
                                  long seed, int k) throws IOException {
        List<Query> queries = queriesByBand(indexDir.resolve(indexes.get(0)), perBand, seed);
        List<Measure> measures = new ArrayList<>();
        List<String> summary = new ArrayList<>(List.of("index,tables,columns_indexed,index_seconds,size_mb,"
                + "distinct_values,method,queries,mean_ms,p50_ms,p95_ms,mean_postings_read,mean_candidates,"
                + "same_as_mergelist"));
        for (String name : indexes) {
            Path dir = indexDir.resolve(name);
            List<Measure> forIndex = measure(name, dir, queries, k, false);
            measures.addAll(forIndex);
            // tables,columns_read,columns_indexed,seconds,size_mb from the index command
            String[] built = Files.readAllLines(indexCsvDir.resolve(name + ".csv")).get(1).split(",");
            String prefix = String.join(",", name, built[1], built[3], built[4], built[5],
                    String.valueOf(distinctValues(dir)));
            for (String method : List.of("mergelist", "lucene")) {
                List<Measure> ms = forIndex.stream().filter(m -> m.method().equals(method)).toList();
                List<Double> times = ms.stream().map(Measure::ms).sorted().toList();
                boolean hasCosts = method.equals("mergelist");
                summary.add(String.join(",", prefix, method, String.valueOf(ms.size()),
                        format(times.stream().mapToDouble(Double::doubleValue).average().orElse(0)),
                        format(percentile(times, 50)), format(percentile(times, 95)),
                        hasCosts ? format(ms.stream().mapToLong(Measure::postingsRead).average().orElse(0)) : "",
                        hasCosts ? format(ms.stream().mapToInt(Measure::candidates).average().orElse(0)) : "",
                        String.valueOf(ms.stream().filter(Measure::sameAsMergeList).count())));
            }
        }

        Files.createDirectories(outDir);
        List<String> rows = new ArrayList<>(List.of(
                "index,band,query_id,query_values,method,ms,postings_read,candidates,same_as_mergelist"));
        for (Measure m : measures) {
            rows.add(String.join(",", m.index(), m.query().band(), csv(m.query().id()),
                    String.valueOf(m.query().values()), m.method(), format(m.ms()),
                    m.postingsRead() < 0 ? "" : String.valueOf(m.postingsRead()),
                    m.candidates() < 0 ? "" : String.valueOf(m.candidates()), String.valueOf(m.sameAsMergeList())));
        }
        Files.write(outDir.resolve("measures.csv"), rows);
        Files.write(outDir.resolve("summary.csv"), summary);
        e4Charts(summary, outDir);
        return summary;
    }

    /** Number of distinct values (terms of the field "values") in the whole index. */
    static long distinctValues(Path indexDir) throws IOException {
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir))) {
            Terms terms = MultiTerms.getTerms(reader, ColumnIndexer.VALUES);
            if (terms == null) {
                return 0;
            }
            long count = 0;
            TermsEnum it = terms.iterator();
            while (it.next() != null) {
                count++;
            }
            return count;
        }
    }

    /** e4_indexing.png (time and size vs tables) and e4_latency.png (mean and p50 latency vs tables). */
    private static void e4Charts(List<String> summary, Path outDir) throws IOException {
        System.setProperty("java.awt.headless", "true");
        List<Double> tables = new ArrayList<>();
        List<Double> seconds = new ArrayList<>();
        List<Double> sizeMb = new ArrayList<>();
        Map<String, List<Double>> latency = new TreeMap<>();
        for (String row : summary.subList(1, summary.size())) {
            String[] f = row.split(",");
            String method = f[6];
            if (method.equals("mergelist")) {
                tables.add(Double.parseDouble(f[1]));
                seconds.add(Double.parseDouble(f[3]));
                sizeMb.add(Double.parseDouble(f[4]));
            }
            latency.computeIfAbsent(method + " media", m -> new ArrayList<>()).add(Double.parseDouble(f[8]));
            latency.computeIfAbsent(method + " p50", m -> new ArrayList<>()).add(Double.parseDouble(f[9]));
        }
        XYChart indexing = new XYChartBuilder().width(900).height(600).title("Costo di indicizzazione")
                .xAxisTitle("tabelle indicizzate").yAxisTitle("secondi / MB").build();
        indexing.addSeries("tempo (s)", tables, seconds);
        indexing.addSeries("dimensione (MB)", tables, sizeMb);
        BitmapEncoder.saveBitmap(indexing, outDir.resolve("e4_indexing").toString(), BitmapFormat.PNG);

        XYChart chart = new XYChartBuilder().width(900).height(600).title("Latenza delle stesse 200 query")
                .xAxisTitle("tabelle indicizzate").yAxisTitle("ms").build();
        latency.forEach((name, values) -> chart.addSeries(name, tables, values));
        BitmapEncoder.saveBitmap(chart, outDir.resolve("e4_latency").toString(), BitmapFormat.PNG);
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
