package it.mergelist.stats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.mergelist.stats.DatasetStats.ColumnType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatasetStatsTest {

    /**
     * Two tables:
     * T1: 2 columns, 3 rows; "city" has 3 distinct values and no nulls, "pop" has 2 distinct values and 1 null.
     * T2: 1 column, 5 rows; "year" has 4 distinct values and 1 null.
     */
    private static DatasetStats twoTables() {
        DatasetStats stats = new DatasetStats();
        stats.addColumn("T1", Set.of("roma", "milano", "torino"), 3, 0);
        stats.addColumn("T1", Set.of("2,873,000", "1,352,000"), 3, 1);
        stats.addColumn("T2", Set.of("1990", "1994", "1998", "2002"), 5, 1);
        return stats;
    }

    @Test
    void totalsAndMeans() {
        DatasetStats stats = twoTables();
        assertEquals(2, stats.tables());
        assertEquals(3, stats.columns());
        assertEquals(4.0, stats.meanRows());          // (3 + 5) / 2
        assertEquals(1.5, stats.meanColumns());       // (2 + 1) / 2
        assertEquals(1.0, stats.meanNullsPerTable()); // (1 + 1) / 2
    }

    @Test
    void distributions() {
        DatasetStats stats = twoTables();
        assertEquals(Map.of(3, 1L, 5, 1L), stats.rowsDistribution());
        assertEquals(Map.of(2, 1L, 1, 1L), stats.columnsDistribution());
        assertEquals(Map.of(3, 1L, 2, 1L, 4, 1L), stats.distinctValuesDistribution());
    }

    @Test
    void columnTypes() {
        DatasetStats stats = twoTables();
        assertEquals(Map.of(ColumnType.TEXT, 1L, ColumnType.NUMERIC, 2L), stats.columnTypes());
    }

    @Test
    void typeIsTheMostFrequentKindOfValue() {
        assertEquals(ColumnType.NUMERIC, DatasetStats.typeOf(Set.of("12", "-3.5", "45%", "1,234", "n/d")));
        assertEquals(ColumnType.DATE, DatasetStats.typeOf(Set.of("12 march 2004", "2004-03-12", "may 1999")));
        assertEquals(ColumnType.TEXT, DatasetStats.typeOf(Set.of("roma", "milano", "3")));
        assertEquals(ColumnType.EMPTY, DatasetStats.typeOf(Set.of()));
    }

    @Test
    void emptyColumnsAreCounted() {
        DatasetStats stats = new DatasetStats();
        stats.addColumn("T1", Set.of(), 4, 4);
        assertEquals(1, stats.tables());
        assertEquals(4.0, stats.meanNullsPerTable());
        assertEquals(Map.of(0, 1L), stats.distinctValuesDistribution());
        assertEquals(Map.of(ColumnType.EMPTY, 1L), stats.columnTypes());
    }

    @Test
    void noTables() {
        DatasetStats stats = new DatasetStats();
        assertEquals(0, stats.tables());
        assertEquals(0.0, stats.meanRows());
    }

    @Test
    void writesCsvFiles(@TempDir Path dir) throws IOException {
        twoTables().writeCsv(dir);
        assertEquals(List.of("metric,value", "tables,2", "columns,3", "mean_rows,4.0000",
                "mean_columns,1.5000", "mean_nulls_per_table,1.0000"), Files.readAllLines(dir.resolve("summary.csv")));
        assertEquals(List.of("rows,tables", "3,1", "5,1"), Files.readAllLines(dir.resolve("rows_distribution.csv")));
        assertTrue(Files.exists(dir.resolve("columns_distribution.csv")));
        assertTrue(Files.exists(dir.resolve("distinct_values_distribution.csv")));
        assertTrue(Files.readAllLines(dir.resolve("column_types.csv")).contains("numeric,2,66.6667"));
    }
}
