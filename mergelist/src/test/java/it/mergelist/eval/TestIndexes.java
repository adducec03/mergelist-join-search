package it.mergelist.eval;

import it.mergelist.index.ColumnIndexer;
import it.mergelist.models.TableColumn;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Small indexes for the experiment tests. */
final class TestIndexes {

    private TestIndexes() {
    }

    /** 50 tables x 2 columns of 1-10 random values out of 30; ids contain a comma, as some DBpedia ids do. */
    static Path random(Path index) throws IOException {
        Random random = new Random(7);
        try (ColumnIndexer indexer = new ColumnIndexer(index)) {
            for (int table = 0; table < 50; table++) {
                for (int col = 0; col < 2; col++) {
                    Set<String> values = new HashSet<>();
                    for (int i = 0; i < 1 + random.nextInt(10); i++) {
                        values.add("v" + random.nextInt(30));
                    }
                    String id = "T" + table + ",x:" + col;
                    indexer.add(new TableColumn(id, "T" + table + ",x", "Page", "h", values, values.size(), 0));
                }
            }
        }
        return index;
    }

    /** 40 one-column tables with 5, 30, 120, 300 values in turn: 10 columns for every band of query size. */
    static List<TableColumn> columnsInAllBands(long seed) {
        Random random = new Random(seed);
        int[] sizes = {5, 30, 120, 300};
        List<TableColumn> columns = new ArrayList<>();
        for (int table = 0; table < 40; table++) {
            Set<String> values = new HashSet<>();
            while (values.size() < sizes[table % 4]) {
                values.add("v" + random.nextInt(1000));
            }
            columns.add(new TableColumn("T" + table + ":0", "T" + table, "Page", "h", values, values.size(), 0));
        }
        return columns;
    }

    static Path build(Path index, List<TableColumn> columns) throws IOException {
        try (ColumnIndexer indexer = new ColumnIndexer(index)) {
            for (TableColumn c : columns) {
                indexer.add(c);
            }
        }
        return index;
    }
}
