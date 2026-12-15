package it.mergelist.stats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.mergelist.index.ColumnIndexer;
import it.mergelist.models.TableColumn;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IndexStatsTest {

    /** roma in 3 columns, milano in 2, torino / napoli / 1990 in 1: 5 values, 8 postings. */
    private static Path smallIndex(Path dir) throws IOException {
        try (ColumnIndexer indexer = new ColumnIndexer(dir)) {
            indexer.add(column("T1:0", Set.of("Roma", "Milano", "Torino")));
            indexer.add(column("T2:0", Set.of("roma", "milano")));
            indexer.add(column("T3:0", Set.of("ROMA", "Napoli")));
            indexer.add(column("T3:1", Set.of("1990")));
        }
        return dir;
    }

    private static TableColumn column(String id, Set<String> values) {
        return new TableColumn(id, id.substring(0, 2), "Page", "h", values, values.size(), 0);
    }

    @Test
    void countsPostingListLengths(@TempDir Path dir) throws IOException {
        IndexStats stats = IndexStats.compute(smallIndex(dir.resolve("index")));

        assertEquals(5, stats.distinctValues());
        assertEquals(8, stats.postings());
        assertEquals(Map.of(1, 3L, 2, 1L, 3, 1L), stats.postingLengths());
        assertEquals(1.6, stats.meanPostingLength(), 1e-9);
        assertEquals(1, stats.medianPostingLength());
        assertEquals(3, stats.singletonValues());
        assertEquals(new IndexStats.ValueCount("roma", 3), stats.top().get(0));
        assertEquals(new IndexStats.ValueCount("milano", 2), stats.top().get(1));
        assertEquals(5.0 / 8, stats.topShareOfPostings(2), 1e-9);
    }

    @Test
    void writesCsvAndChart(@TempDir Path dir) throws IOException {
        IndexStats stats = IndexStats.compute(smallIndex(dir.resolve("index")));
        System.setProperty("java.awt.headless", "true");

        stats.writeCsv("small", dir.resolve("stats"));
        StatsCharts.write(stats, dir.resolve("figures"));

        List<String> summary = Files.readAllLines(dir.resolve("stats/values_summary.csv"));
        assertEquals("small,5,8,1.60,1,3,3,0.6000,1.0000,1.0000", summary.get(1));
        List<String> top = Files.readAllLines(dir.resolve("stats/top_values.csv"));
        assertEquals("1,\"roma\",3,text", top.get(1));
        assertEquals(6, top.size());
        assertTrue(Files.size(dir.resolve("figures/posting_length_hist.png")) > 0);
    }
}
