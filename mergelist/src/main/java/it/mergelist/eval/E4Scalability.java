package it.mergelist.eval;

import static it.mergelist.eval.Measurements.format;
import static it.mergelist.eval.Measurements.percentile;

import it.mergelist.eval.Measurements.Measure;
import it.mergelist.eval.Measurements.Query;
import it.mergelist.index.ColumnIndexer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.MultiTerms;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.store.FSDirectory;
import org.knowm.xchart.BitmapEncoder;
import org.knowm.xchart.BitmapEncoder.BitmapFormat;
import org.knowm.xchart.XYChart;
import org.knowm.xchart.XYChartBuilder;

/**
 * E4 — scalability (docs/report/EXPERIMENTS.md). The same queries (perBand per band, drawn from the smallest index;
 * the indexes are built on the first N tables, so every query column is in all of them) are run on growing indexes.
 * For every index: indexing time and size (from results/index/<name>.csv), number of distinct values, latency of
 * MergeList and Lucene.
 */
public final class E4Scalability {

    private E4Scalability() {
    }

    /**
     * Writes measures.csv, summary.csv and two charts into outDir; returns the summary rows.
     *
     * @param indexes names of the indexes, from the smallest to the largest (e.g. p10, p25, p50, full)
     */
    public static List<String> run(Path indexDir, List<String> indexes, Path indexCsvDir, Path outDir, int perBand,
                                   long seed, int k) throws IOException {
        List<Query> queries = Measurements.queriesByBand(indexDir.resolve(indexes.get(0)), perBand, seed);
        List<Measure> measures = new ArrayList<>();
        List<String> summary = new ArrayList<>(List.of("index,tables,columns_indexed,index_seconds,size_mb,"
                + "distinct_values,method,queries,mean_ms,p50_ms,p95_ms,mean_postings_read,mean_candidates,"
                + "same_as_mergelist"));
        for (String name : indexes) {
            Path dir = indexDir.resolve(name);
            List<Measure> forIndex = Measurements.measure(name, dir, queries, k, false);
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

        Measurements.writeMeasures(measures, outDir.resolve("measures.csv"));
        Files.write(outDir.resolve("summary.csv"), summary);
        charts(summary, outDir);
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
    private static void charts(List<String> summary, Path outDir) throws IOException {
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
}
