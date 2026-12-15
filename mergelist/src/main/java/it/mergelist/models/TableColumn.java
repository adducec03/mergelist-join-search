
package it.mergelist.models;

import java.util.HashSet;
import java.util.Set;

public class TableColumn {

    private final String id;          // <tableId>:<columnIndex>
    private final String tableId;     // id of the table (field "id" of the dataset)
    private final String tableName;
    private final String columnName;
    private final Set<String> values;
    private final int cellCount;      // non-header cells of the column (= rows)
    private final int nullCount;      // of those, how many are empty

    public TableColumn(String id, String tableId, String tableName, String columnName, Set<String> values,
                       int cellCount, int nullCount) {
        this.id = id;
        this.tableId = tableId;
        this.tableName = tableName;
        this.columnName = columnName;
        this.values = new HashSet<>(values);
        this.cellCount = cellCount;
        this.nullCount = nullCount;
    }

    public String getId() {
        return id;
    }

    public String getTableId() {
        return tableId;
    }

    public String getTableName() {
        return tableName;
    }

    public String getColumnName() {
        return columnName;
    }

    public Set<String> getValues() {
        return Set.copyOf(values);
    }

    public int getCellCount() {
        return cellCount;
    }

    public int getNullCount() {
        return nullCount;
    }

    @Override
    public String toString() {
        return tableName + "." + columnName;
    }
}
