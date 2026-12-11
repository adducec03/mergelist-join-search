package it.mergelist.stats;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Dataset statistics required by the homework (SPEC.md §7.1), computed one column at a time.
 *
 * <p>Columns of the same table must be added one after the other (the reader produces them table by table).
 * When a new table id arrives, the previous table is closed and counted.
 */
public class DatasetStats {

    /** Column type, decided by the most frequent kind among its distinct values. */
    public enum ColumnType { NUMERIC, DATE, TEXT, EMPTY }

    private static final Pattern NUMBER = Pattern.compile(
            "[+\\-−]?(\\d{1,3}(,\\d{3})+|\\d+)([.,]\\d+)?%?");
    private static final String MONTH =
            "(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\.?";
    private static final Pattern DATE = Pattern.compile(
            "\\d{4}-\\d{1,2}-\\d{1,2}"                              // 2004-03-12
            + "|\\d{1,2}[/.]\\d{1,2}[/.]\\d{2,4}"                   // 12/03/2004
            + "|\\d{1,2} " + MONTH + "( \\d{4})?"                   // 12 march 2004, 12 march
            + "|" + MONTH + " \\d{1,2},? \\d{4}"                    // march 12, 2004
            + "|" + MONTH + " \\d{4}",                              // march 2004
            Pattern.CASE_INSENSITIVE);

    // totals
    private long tables;
    private long columns;
    private long totalRows;
    private long totalNulls;

    // distributions: value -> how many tables (or columns) have it
    private final Map<Integer, Long> rowsPerTable = new TreeMap<>();
    private final Map<Integer, Long> columnsPerTable = new TreeMap<>();
    private final Map<Integer, Long> distinctValuesPerColumn = new TreeMap<>();
    private final Map<ColumnType, Long> columnTypes = new TreeMap<>();

    // table being read
    private String currentTable;
    private int currentColumns;
    private int currentRows;
    private int currentNulls;

    /**
     * Adds one column.
     *
     * @param tableId   id of the table the column belongs to
     * @param values    distinct non-null values of the column
     * @param cellCount number of non-header cells of the column (= rows of the table)
     * @param nullCount how many of those cells are empty or null
     */
    public void addColumn(String tableId, Set<String> values, int cellCount, int nullCount) {
        if (!tableId.equals(currentTable)) {
            closeCurrentTable();
            currentTable = tableId;
        }
        currentColumns++;
        currentRows = Math.max(currentRows, cellCount);
        currentNulls += nullCount;

        columns++;
        increment(distinctValuesPerColumn, values.size());
        columnTypes.merge(typeOf(values), 1L, Long::sum);
    }

    private void closeCurrentTable() {
        if (currentTable == null) {
            return;
        }
        tables++;
        totalRows += currentRows;
        totalNulls += currentNulls;
        increment(rowsPerTable, currentRows);
        increment(columnsPerTable, currentColumns);
        currentTable = null;
        currentColumns = 0;
        currentRows = 0;
        currentNulls = 0;
    }

    private static void increment(Map<Integer, Long> distribution, int key) {
        distribution.merge(key, 1L, Long::sum);
    }

    /** NUMERIC, DATE or TEXT: the most frequent kind among the values (ties: TEXT, then NUMERIC). */
    public static ColumnType typeOf(Set<String> values) {
        if (values.isEmpty()) {
            return ColumnType.EMPTY;
        }
        int numbers = 0;
        int dates = 0;
        for (String value : values) {
            String v = value.trim();
            if (NUMBER.matcher(v).matches()) {
                numbers++;
            } else if (DATE.matcher(v).matches()) {
                dates++;
            }
        }
        int texts = values.size() - numbers - dates;
        if (texts >= numbers && texts >= dates) {
            return ColumnType.TEXT;
        }
        return numbers >= dates ? ColumnType.NUMERIC : ColumnType.DATE;
    }

    // ------------------------------------------------------------------ results

    public long tables() {
        closeCurrentTable();
        return tables;
    }

    public long columns() {
        return columns;
    }

    public double meanRows() {
        return tables() == 0 ? 0 : (double) totalRows / tables;
    }

    public double meanColumns() {
        return tables() == 0 ? 0 : (double) columns / tables;
    }

    public double meanNullsPerTable() {
        return tables() == 0 ? 0 : (double) totalNulls / tables;
    }

    /** Number of rows -> number of tables with that many rows. */
    public Map<Integer, Long> rowsDistribution() {
        closeCurrentTable();
        return rowsPerTable;
    }

    /** Number of columns -> number of tables with that many columns. */
    public Map<Integer, Long> columnsDistribution() {
        closeCurrentTable();
        return columnsPerTable;
    }

    /** Number of distinct values -> number of columns with that many distinct values. */
    public Map<Integer, Long> distinctValuesDistribution() {
        return distinctValuesPerColumn;
    }

    /** Column type -> number of columns. */
    public Map<ColumnType, Long> columnTypes() {
        return columnTypes;
    }

    // ------------------------------------------------------------------ CSV

    /** Writes summary.csv and one CSV per distribution into dir (e.g. results/stats). */
    public void writeCsv(Path dir) throws IOException {
        Files.createDirectories(dir);
        Files.write(dir.resolve("summary.csv"), List.of(
                "metric,value",
                "tables," + tables(),
                "columns," + columns(),
                "mean_rows," + format(meanRows()),
                "mean_columns," + format(meanColumns()),
                "mean_nulls_per_table," + format(meanNullsPerTable())));
        writeDistribution(dir.resolve("rows_distribution.csv"), "rows,tables", rowsDistribution());
        writeDistribution(dir.resolve("columns_distribution.csv"), "columns,tables", columnsDistribution());
        writeDistribution(dir.resolve("distinct_values_distribution.csv"), "distinct_values,columns",
                distinctValuesDistribution());

        List<String> types = new ArrayList<>(List.of("type,columns,percent"));
        for (Map.Entry<ColumnType, Long> e : columnTypes.entrySet()) {
            double percent = columns == 0 ? 0 : 100.0 * e.getValue() / columns;
            types.add(e.getKey().name().toLowerCase(Locale.ROOT) + "," + e.getValue() + "," + format(percent));
        }
        Files.write(dir.resolve("column_types.csv"), types);
    }

    private static void writeDistribution(Path file, String header, Map<?, Long> distribution) throws IOException {
        List<String> lines = new ArrayList<>(List.of(header));
        distribution.forEach((key, count) -> lines.add(key + "," + count));
        Files.write(file, lines);
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }
}
