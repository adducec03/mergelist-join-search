package it.mergelist.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.mergelist.models.TableColumn;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class E4ScalabilityTest {

    @TempDir
    Path dir;

    @Test
    void measuresTheSameQueriesOnGrowingIndexes() throws IOException {
        Path indexes = dir.resolve("indexes");
        Path csvDir = Files.createDirectories(dir.resolve("csv"));
        List<TableColumn> columns = TestIndexes.columnsInAllBands(5);
        // "small" = first 20 tables, "big" = all 40: every column of small is also in big
        for (String name : List.of("small", "big")) {
            int n = name.equals("small") ? 20 : 40;
            TestIndexes.build(indexes.resolve(name), columns.subList(0, n));
            Files.write(csvDir.resolve(name + ".csv"), List.of(
                    "index,tables,columns_read,columns_indexed,seconds,size_mb",
                    name + "," + n + "," + n + "," + n + ",1,0.1"));
        }
        Path out = dir.resolve("e4");
        List<String> summary = E4Scalability.run(indexes, List.of("small", "big"), csvDir, out, 2, 42, 10);

        assertEquals(1 + 4, summary.size()); // 2 indexes x 2 methods
        assertTrue(summary.get(1).startsWith("small,20,20,1,0.1,"), summary.get(1));
        assertTrue(summary.stream().skip(1).allMatch(r -> r.endsWith(",8")), "all 8 queries agree with MergeList");
        assertTrue(Files.exists(out.resolve("e4_indexing.png")));
        assertTrue(Files.exists(out.resolve("e4_latency.png")));
        assertTrue(E4Scalability.distinctValues(indexes.resolve("big"))
                > E4Scalability.distinctValues(indexes.resolve("small")));
    }
}
