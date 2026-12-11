
package it.mergelist.importer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import it.mergelist.models.TableColumn;

import java.io.IOException;
import java.util.*;

public class Parser {

    private final ObjectMapper mapper = new ObjectMapper();

    private long tablesParsed;

    // anomalies seen so far by this parser (summed over all the tables it has parsed)
    private long invalidLines;
    private long cellsWithoutCoordinates;
    private long cellsOutsideMaxDimensions;
    private long tablesWithWrongMaxDimensions;
    private long tablesWithoutHeader;
    private long headerCellsBelowRow0;
    private long tablesWithHeaderCellsBelowRow0;

    public List<TableColumn> parse(String json) throws IOException {

        JsonNode table;
        try {
            table = mapper.readTree(json);
        } catch (IOException e) {
            invalidLines++;
            throw e;
        }
        tablesParsed++;

        String tableId = table.path("id").asText(table.path("_id").asText("unknown"));
        String tableName = table.path("referenceContext").asText("unknown");
        JsonNode cells = table.path("cells");

        Map<Integer, String> headers = new HashMap<>();
        Map<Integer, Set<String>> values = new HashMap<>();
        Map<Integer, Integer> cellCounts = new TreeMap<>(); // every non-header cell, also empty ones
        Map<Integer, Integer> nullCounts = new HashMap<>();

        // maxDimensions = largest row and column index (0-based) declared by the table
        int maxRow = table.path("maxDimensions").path("row").asInt(-1);
        int maxColumn = table.path("maxDimensions").path("column").asInt(-1);
        int lastRowSeen = -1;
        int lastColumnSeen = -1;
        long headerCellsBelow = 0;

        for (JsonNode cell : cells) {
            JsonNode coordinates = cell.path("Coordinates");

            int row = coordinates.path("row").asInt(-1);
            int column = coordinates.path("column").asInt(-1);

            if (row < 0 || column < 0) {
                cellsWithoutCoordinates++;
                continue;
            }
            lastRowSeen = Math.max(lastRowSeen, row);
            lastColumnSeen = Math.max(lastColumnSeen, column);
            if (row > maxRow || column > maxColumn) {
                cellsOutsideMaxDimensions++;
            }

            String text = cell.path("cleanedText").asText("").trim();
            boolean isHeader = cell.path("isHeader").asBoolean(false);

            if (row == 0 && isHeader && !text.isBlank()) {
                headers.put(column, text);
            }

            if (isHeader) {
                if (row > 0) {
                    headerCellsBelow++; // e.g. row headers in the first column: not used as header nor values
                }
                continue;
            }

            cellCounts.merge(column, 1, Integer::sum);
            if (text.isBlank()) {
                nullCounts.merge(column, 1, Integer::sum);
                continue;
            }

            values.computeIfAbsent(
                    column,
                    key -> new HashSet<>()
            ).add(text);
        }

        if (lastRowSeen != maxRow || lastColumnSeen != maxColumn) {
            tablesWithWrongMaxDimensions++;
        }
        if (headers.isEmpty()) {
            tablesWithoutHeader++;
        }
        if (headerCellsBelow > 0) {
            headerCellsBelowRow0 += headerCellsBelow;
            tablesWithHeaderCellsBelowRow0++;
        }

        List<TableColumn> result = new ArrayList<>();

        // one TableColumn for every column with at least one non-header cell, also if all cells are empty
        for (Map.Entry<Integer, Integer> entry : cellCounts.entrySet()) {

            int columnIndex = entry.getKey();

            String columnName = headers.getOrDefault(columnIndex, "column_" + columnIndex);
            String columnId = tableId + ":" + columnIndex;

            result.add(new TableColumn(columnId, tableId, tableName, columnName,
                    values.getOrDefault(columnIndex, Set.of()),
                    entry.getValue(), nullCounts.getOrDefault(columnIndex, 0)));
        }
        return result;
    }

    /** Number of valid JSON lines (tables) parsed so far. */
    public long tablesParsed() {
        return tablesParsed;
    }

    /** Anomalies seen so far, by name, in a fixed order (for results/stats/anomalies.csv). */
    public Map<String, Long> anomalies() {
        Map<String, Long> anomalies = new LinkedHashMap<>();
        anomalies.put("invalid_json_lines", invalidLines);
        anomalies.put("cells_without_coordinates", cellsWithoutCoordinates);
        anomalies.put("cells_outside_max_dimensions", cellsOutsideMaxDimensions);
        anomalies.put("tables_with_wrong_max_dimensions", tablesWithWrongMaxDimensions);
        anomalies.put("tables_without_header", tablesWithoutHeader);
        anomalies.put("header_cells_below_row_0", headerCellsBelowRow0);
        anomalies.put("tables_with_header_cells_below_row_0", tablesWithHeaderCellsBelowRow0);
        return anomalies;
    }
}
