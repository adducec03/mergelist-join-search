
package it.mergelist.importer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import it.mergelist.models.TableColumn;

import java.io.IOException;
import java.util.*;

public class Parser {

    private final ObjectMapper mapper = new ObjectMapper();

    public List<TableColumn> parse(String json) throws IOException {

        JsonNode table = mapper.readTree(json);

        String tableId = table.path("id").asText(table.path("_id").asText("unknown"));
        String tableName = table.path("referenceContext").asText("unknown");
        JsonNode cells = table.path("cells");

        Map<Integer, String> headers = new HashMap<>();
        Map<Integer, Set<String>> values = new HashMap<>();
        Map<Integer, Integer> cellCounts = new TreeMap<>(); // every non-header cell, also empty ones
        Map<Integer, Integer> nullCounts = new HashMap<>();

        for (JsonNode cell : cells) {
            JsonNode coordinates = cell.path("Coordinates");

            if (coordinates.isMissingNode()) {
                continue;
            }

            int row = coordinates.path("row").asInt(-1);
            int column = coordinates.path("column").asInt(-1);

            if (row < 0 || column < 0) {
                continue;
            }

            String text = cell.path("cleanedText").asText("").trim();
            boolean isHeader = cell.path("isHeader").asBoolean(false);

            if (row == 0 && isHeader && !text.isBlank()) {
                headers.put(column, text);
            }

            if (isHeader) {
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
}
