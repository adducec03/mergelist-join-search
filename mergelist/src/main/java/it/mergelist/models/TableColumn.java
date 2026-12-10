
package it.mergelist.models;

import java.util.HashSet;
import java.util.Set;

public class TableColumn {

    private final String id;
    private final String tableName;
    private final String columnName;
    private final Set<String> values;

    public TableColumn(String id, String tableName, String columnName, Set<String> values) {
        this.id = id;
        this.tableName = tableName;
        this.columnName = columnName;
        this.values = new HashSet<>(values);
    }

    public String getId() {
        return id;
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

    @Override
    public String toString() {
        return tableName + "." + columnName;
    }
}
