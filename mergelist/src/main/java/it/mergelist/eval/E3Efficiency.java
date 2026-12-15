package it.mergelist.eval;

import static it.mergelist.eval.Measurements.format;
import static it.mergelist.eval.Measurements.percentile;

import it.mergelist.eval.Measurements.Measure;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.knowm.xchart.BitmapEncoder;
import org.knowm.xchart.BitmapEncoder.BitmapFormat;
import org.knowm.xchart.XYChart;
import org.knowm.xchart.XYChartBuilder;
import org.knowm.xchart.XYSeries.XYSeriesRenderStyle;

/**
 * E3 — efficiency (docs/report/EXPERIMENTS.md). On the full index: MergeList vs Lucene BooleanQuery; on the p10
 * index: MergeList vs Lucene vs brute force. Queries: perBand random columns (fixed seed) for each band of query size.
 */
public final class E3Efficiency {

    private E3Efficiency() {
    }

    /** Writes measures.csv, summary.csv and two charts into outDir; returns the summary rows. */
    public static List<String> run(Path fullIndex, Path p10Index, Path outDir, int perBand, long seed, int k)
            throws IOException {
        List<Measure> measures = new ArrayList<>();
        measures.addAll(Measurements.measure("full", fullIndex,
                Measurements.queriesByBand(fullIndex, perBand, seed), k, false));
        measures.addAll(Measurements.measure("p10", p10Index,
                Measurements.queriesByBand(p10Index, perBand, seed), k, true));

        Measurements.writeMeasures(measures, outDir.resolve("measures.csv"));
        List<String> summary = summary(measures);
        Files.write(outDir.resolve("summary.csv"), summary);
        charts(measures, outDir);
        return summary;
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
}
