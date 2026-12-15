package it.mergelist.stats;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.knowm.xchart.XYChart;

class StatsChartsTest {

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G'};

    @Test
    void writesFourPngFiles(@TempDir Path dir) throws IOException {
        DatasetStats stats = new DatasetStats();
        stats.addColumn("T1", Set.of("roma", "milano", "torino"), 3, 0);
        stats.addColumn("T1", Set.of("2,873,000", "1,352,000"), 3, 1);
        stats.addColumn("T2", Set.of(), 5, 5);

        StatsCharts.write(stats, dir);

        for (String name : new String[] {"rows_hist", "cols_hist", "distinct_hist", "column_types"}) {
            byte[] bytes = Files.readAllBytes(dir.resolve(name + ".png"));
            assertArrayEquals(PNG_SIGNATURE, Arrays.copyOf(bytes, 4), name);
        }
    }

    @Test
    void zeroIsLeftOutOfTheChart() {
        XYChart chart = StatsCharts.distributionChart("t", "x", "y", Map.of(0, 7L, 1, 3L, 10, 2L));
        double[] x = chart.getSeries("t").getXData();
        assertEquals(2, x.length);
    }

    @Test
    void xAxisIsLogarithmicOnlyForWideRanges() {
        XYChart narrow = StatsCharts.distributionChart("t", "x", "y", Map.of(2, 9L, 30, 1L));
        assertFalse(narrow.getStyler().isXAxisLogarithmic());
        XYChart wide = StatsCharts.distributionChart("t", "x", "y", Map.of(2, 9L, 28999, 1L));
        assertTrue(wide.getStyler().isXAxisLogarithmic());
        assertTrue(wide.getStyler().isYAxisLogarithmic());
    }

    @Test
    void emptyStatisticsDoNotFail(@TempDir Path dir) {
        assertDoesNotThrow(() -> StatsCharts.write(new DatasetStats(), dir));
    }
}
