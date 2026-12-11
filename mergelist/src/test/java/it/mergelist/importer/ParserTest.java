package it.mergelist.importer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import it.mergelist.models.TableColumn;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ParserTest {

    /** Cell in the format of the dataset. */
    private static String cell(int row, int column, boolean header, String text) {
        return String.format("{\"isHeader\":%s,\"Coordinates\":{\"row\":%d,\"column\":%d},\"cleanedText\":\"%s\"}",
                header, row, column, text);
    }

    private static String table(String id, String page, String... cells) {
        return String.format("{\"_id\":{\"$oid\":\"x\"},\"id\":\"%s\",\"referenceContext\":\"%s\",\"cells\":[%s]}",
                id, page, String.join(",", cells));
    }

    /**
     * city | country | notes
     * Roma | Italia  |
     * Milano | Italia |
     * Roma |         |
     */
    private static final String TABLE = table("http://dbpedia.org/resource/T1?ref=1", "Cities",
            cell(0, 0, true, "city"), cell(0, 1, true, "country"), cell(0, 2, true, "notes"),
            cell(1, 0, false, "Roma"), cell(1, 1, false, "Italia"), cell(1, 2, false, ""),
            cell(2, 0, false, "Milano"), cell(2, 1, false, "Italia"), cell(2, 2, false, " "),
            cell(3, 0, false, "Roma"), cell(3, 1, false, ""), cell(3, 2, false, ""));

    private final Parser parser = new Parser();

    @Test
    void readsColumnsWithHeadersAndDistinctValues() throws IOException {
        List<TableColumn> columns = parser.parse(TABLE);
        assertEquals(3, columns.size());

        TableColumn city = columns.get(0);
        assertEquals("http://dbpedia.org/resource/T1?ref=1:0", city.getId());
        assertEquals("http://dbpedia.org/resource/T1?ref=1", city.getTableId());
        assertEquals("Cities", city.getTableName());
        assertEquals("city", city.getColumnName());
        assertEquals(Set.of("Roma", "Milano"), city.getValues());
    }

    @Test
    void countsCellsAndEmptyCells() throws IOException {
        List<TableColumn> columns = parser.parse(TABLE);
        assertEquals(3, columns.get(0).getCellCount());
        assertEquals(0, columns.get(0).getNullCount());
        assertEquals(3, columns.get(1).getCellCount());
        assertEquals(1, columns.get(1).getNullCount());
    }

    @Test
    void keepsColumnsWithOnlyEmptyCells() throws IOException {
        TableColumn notes = parser.parse(TABLE).get(2);
        assertEquals("notes", notes.getColumnName());
        assertEquals(Set.of(), notes.getValues());
        assertEquals(3, notes.getCellCount());
        assertEquals(3, notes.getNullCount());
    }

    @Test
    void columnWithoutHeaderGetsADefaultName() throws IOException {
        String noHeader = table("T2", "Page", cell(0, 0, false, "a"), cell(1, 0, false, "b"));
        TableColumn column = parser.parse(noHeader).get(0);
        assertEquals("column_0", column.getColumnName());
        assertEquals(2, column.getCellCount());
    }

    @Test
    void countsAnomalies() throws IOException {
        // maxDimensions says 1 x 1, but there is a cell in column 2; row 1 starts with a row header
        String odd = "{\"id\":\"T3\",\"maxDimensions\":{\"row\":1,\"column\":1},\"cells\":["
                + String.join(",", cell(1, 0, true, "Roma"), cell(1, 2, false, "x"),
                        "{\"isHeader\":false,\"cleanedText\":\"no coordinates\"}") + "]}";
        parser.parse(odd);
        try {
            parser.parse("not JSON");
        } catch (IOException expected) {
            // counted as invalid line
        }

        Map<String, Long> anomalies = parser.anomalies();
        assertEquals(1, parser.tablesParsed());
        assertEquals(1, anomalies.get("invalid_json_lines"));
        assertEquals(1, anomalies.get("cells_without_coordinates"));
        assertEquals(1, anomalies.get("cells_outside_max_dimensions"));
        assertEquals(1, anomalies.get("tables_with_wrong_max_dimensions"));
        assertEquals(1, anomalies.get("tables_without_header"));
        assertEquals(1, anomalies.get("header_cells_below_row_0"));
        assertEquals(1, anomalies.get("tables_with_header_cells_below_row_0"));
    }
}
