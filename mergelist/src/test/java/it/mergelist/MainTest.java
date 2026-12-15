package it.mergelist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.mergelist.importer.Parser;
import it.mergelist.index.ColumnIndexer;
import it.mergelist.stats.DatasetStats;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.store.FSDirectory;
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

    @Test
    void writesTheAnomalies(@TempDir Path dir) throws IOException {
        Path dataset = dir.resolve("tables.json");
        Files.write(dataset, List.of(
                "{\"id\":\"T1\",\"cells\":[" + String.join(",", cell(0, 0, true, "a"), cell(1, 0, false, "")) + "]}",
                "non JSON",
                "{\"id\":\"T2\",\"cells\":[" + cell(0, 0, true, "only header") + "]}"));

        Parser parser = new Parser();
        DatasetStats stats = Main.readStats(dataset, Long.MAX_VALUE, parser);
        Main.writeAnomalies(parser, stats, dir);

        List<String> lines = Files.readAllLines(dir.resolve("anomalies.csv"));
        assertEquals("anomaly,count", lines.get(0));
        assertTrue(lines.contains("invalid_json_lines,1"));
        assertTrue(lines.contains("tables_without_data_cells,1")); // T2
        assertTrue(lines.contains("columns_without_values,1"));    // T1:0
    }

    @Test
    void buildsTheIndexFromTheDataset(@TempDir Path dir) throws IOException {
        Path dataset = dir.resolve("tables.json");
        Files.write(dataset, List.of(
                "{\"id\":\"T1\",\"cells\":[" + String.join(",", cell(0, 0, true, "city"),
                        cell(1, 0, false, "Roma"), cell(1, 1, false, "-")) + "]}",
                "non JSON",
                "{\"id\":\"T2\",\"cells\":[" + cell(1, 0, false, "roma") + "]}"));

        Main.Summary summary = Main.buildIndex(dataset, dir.resolve("idx"), Long.MAX_VALUE);
        Main.IndexSummary indexSummary = summary.indexSummary();
        assertEquals(2, indexSummary.tables());
        assertEquals(3, indexSummary.columnsRead());    // T1:0, T1:1, T2:0
        assertEquals(2, indexSummary.columnsIndexed()); // T1:1 has only the null value "-"

        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(dir.resolve("idx")))) {
            assertEquals(2, new IndexSearcher(reader).count(
                    new TermQuery(new Term(ColumnIndexer.VALUES, "roma"))));
        }
    }

    @Test
    void searchPrintsTheTopColumns(@TempDir Path dir) throws IOException {
        Path dataset = dir.resolve("tables.json");
        Files.write(dataset, List.of(
                "{\"id\":\"Q\",\"referenceContext\":\"Query page\",\"cells\":[" + String.join(",",
                        cell(0, 0, true, "city"), cell(1, 0, false, "Roma"), cell(2, 0, false, "Milano")) + "]}",
                "{\"id\":\"X\",\"referenceContext\":\"Other page\",\"cells\":[" + String.join(",",
                        cell(0, 0, true, "town"), cell(1, 0, false, "roma"), cell(2, 0, false, "milano")) + "]}"));
        Main.buildIndex(dataset, dir.resolve("idx"), Long.MAX_VALUE);

        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        java.io.PrintStream original = System.out;
        System.setOut(new java.io.PrintStream(out, true, java.nio.charset.StandardCharsets.UTF_8));
        try {
            Main.search(dir.resolve("idx"), "Q:0", 10);
        } finally {
            System.setOut(original);
        }
        String printed = out.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(printed.contains("Query: Q:0 (2 valori)"), printed);
        assertTrue(printed.contains(" 1. overlap    2   Other page   [town]"), printed);
        assertTrue(printed.contains("X:0"), printed);
    }
}
