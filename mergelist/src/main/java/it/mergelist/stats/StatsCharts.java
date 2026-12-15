package it.mergelist.stats;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.knowm.xchart.BitmapEncoder;
import org.knowm.xchart.BitmapEncoder.BitmapFormat;
import org.knowm.xchart.CategoryChart;
import org.knowm.xchart.CategoryChartBuilder;
import org.knowm.xchart.XYChart;
import org.knowm.xchart.XYChartBuilder;
import org.knowm.xchart.XYSeries.XYSeriesRenderStyle;

/**
 * PNG charts of the dataset statistics (XChart), for the report and the slides.
 *
 * <p>The distributions are long-tailed (a few tables have thousands of rows), so they are drawn as points
 * with a logarithmic y axis (and x axis, when the values span more than two orders of magnitude). A log axis
 * cannot show 0: the value 0 (e.g. columns with no values) is left out of the chart, but it is in the CSV files.
 */
public final class StatsCharts {

    private static final int WIDTH = 900;
    private static final int HEIGHT = 600;

    private StatsCharts() {
    }

    /** Writes rows_hist.png, cols_hist.png, distinct_hist.png and column_types.png into dir. */
    public static void write(DatasetStats stats, Path dir) throws IOException {
        Files.createDirectories(dir);
        save(distributionChart("Righe per tabella", "numero di righe", "numero di tabelle",
                stats.rowsDistribution()), dir.resolve("rows_hist"));
        save(distributionChart("Colonne per tabella", "numero di colonne", "numero di tabelle",
                stats.columnsDistribution()), dir.resolve("cols_hist"));
        save(distributionChart("Valori distinti per colonna", "numero di valori distinti", "numero di colonne",
                stats.distinctValuesDistribution()), dir.resolve("distinct_hist"));
        save(columnTypesChart(stats.columnTypes()), dir.resolve("column_types"));
    }

    /** Writes posting_length_hist.png into dir: how many values have a posting list of each length. */
    public static void write(IndexStats stats, Path dir) throws IOException {
        Files.createDirectories(dir);
        save(distributionChart("Frequenza dei valori (lunghezza delle posting list)",
                "numero di colonne che contengono il valore", "numero di valori",
                stats.postingLengths()), dir.resolve("posting_length_hist"));
    }

    /**
     * Points (x = value, y = how many have it), x = 0 skipped. The y axis is always logarithmic; the x axis
     * only when the values span more than two orders of magnitude (max / min &gt; 100).
     */
    static XYChart distributionChart(String title, String xTitle, String yTitle, Map<Integer, Long> distribution) {
        List<Double> x = new ArrayList<>();
        List<Double> y = new ArrayList<>();
        distribution.forEach((value, count) -> {
            if (value > 0) {
                x.add(value.doubleValue());
                y.add(count.doubleValue());
            }
        });
        boolean logX = !x.isEmpty() && Collections.max(x) / Collections.min(x) > 100;
        XYChart chart = new XYChartBuilder().width(WIDTH).height(HEIGHT)
                .title(title).xAxisTitle(logX ? xTitle + " (scala log)" : xTitle)
                .yAxisTitle(yTitle + " (scala log)").build();
        chart.getStyler().setDefaultSeriesRenderStyle(XYSeriesRenderStyle.Scatter);
        chart.getStyler().setLegendVisible(false);
        if (!x.isEmpty()) {
            chart.getStyler().setXAxisLogarithmic(logX);
            chart.getStyler().setYAxisLogarithmic(true);
            chart.addSeries(title, x, y);
        }
        return chart;
    }

    /** One bar per column type with the number of columns. */
    static CategoryChart columnTypesChart(Map<DatasetStats.ColumnType, Long> types) {
        List<String> names = new ArrayList<>();
        List<Long> counts = new ArrayList<>();
        types.forEach((type, count) -> {
            names.add(type.name().toLowerCase(Locale.ROOT));
            counts.add(count);
        });
        CategoryChart chart = new CategoryChartBuilder().width(WIDTH).height(HEIGHT)
                .title("Tipi di colonna").xAxisTitle("tipo").yAxisTitle("numero di colonne").build();
        chart.getStyler().setLegendVisible(false);
        chart.getStyler().setLabelsVisible(true);
        if (!names.isEmpty()) {
            chart.addSeries("colonne", names, counts);
        }
        return chart;
    }

    private static void save(org.knowm.xchart.internal.chartpart.Chart<?, ?> chart, Path fileWithoutExtension)
            throws IOException {
        BitmapEncoder.saveBitmap(chart, fileWithoutExtension.toString(), BitmapFormat.PNG);
    }
}
