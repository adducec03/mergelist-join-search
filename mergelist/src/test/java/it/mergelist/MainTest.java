package it.mergelist;

import static org.junit.jupiter.api.Assertions.assertEquals;

import it.mergelist.stats.DatasetStats;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MainTest {

    private static String cell(int row, int column, boolean header, String text) {
        return String.format("{\"isHeader\":%s,\"Coordinates\":{\"row\":%d,\"column\":%d},\"cleanedText\":\"%s\"}",
                header, row, column, text);
    }

    @Test
    void readsTheDatasetOneTablePerLine(@TempDir Path dir) throws IOException {
        Path dataset = dir.resolve("tables.json");
        Files.write(dataset, List.of(
                "{\"id\":\"T1\",\"cells\":[" + String.join(",", cell(0, 0, true, "a"), cell(1, 0, false, "x"),
                        cell(2, 0, false, "")) + "]}",
                "questa riga non è JSON",
                "{\"id\":\"T2\",\"cells\":[" + String.join(",", cell(1, 0, false, "y"), cell(1, 1, false, "z")) + "]}"));

        DatasetStats stats = Main.readStats(dataset, Long.MAX_VALUE);
        assertEquals(2, stats.tables());
        assertEquals(3, stats.columns());
        assertEquals(1.5, stats.meanRows());          // T1: 2 rows, T2: 1 row
        assertEquals(0.5, stats.meanNullsPerTable()); // T1: 1 empty cell

        assertEquals(1, Main.readStats(dataset, 1).tables());
    }
}
