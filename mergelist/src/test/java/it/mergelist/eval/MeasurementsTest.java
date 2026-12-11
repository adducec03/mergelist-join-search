package it.mergelist.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MeasurementsTest {

    @TempDir
    Path dir;

    @Test
    void randomQueriesAreReproducible() throws IOException {
        Path index = TestIndexes.random(dir.resolve("idx"));
        assertEquals(Measurements.randomColumnIds(index, 10, 42), Measurements.randomColumnIds(index, 10, 42));
    }

    @Test
    void queriesByBandTakesTheSameNumberFromEveryBand() throws IOException {
        Path index = TestIndexes.build(dir.resolve("bands"), TestIndexes.columnsInAllBands(3));
        List<Measurements.Query> queries = Measurements.queriesByBand(index, 3, 42);
        assertEquals(12, queries.size());
        assertEquals(List.of("1-10", "1-10", "1-10", "11-50", "11-50", "11-50", "51-200", "51-200", "51-200",
                ">200", ">200", ">200"), queries.stream().map(Measurements.Query::band).toList());
    }

    @Test
    void bandsAndPercentiles() {
        assertEquals("1-10", Measurements.bandOf(1));
        assertEquals("11-50", Measurements.bandOf(11));
        assertEquals("51-200", Measurements.bandOf(200));
        assertEquals(">200", Measurements.bandOf(201));
        List<Double> sorted = List.of(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0);
        assertEquals(5.0, Measurements.percentile(sorted, 50));
        assertEquals(10.0, Measurements.percentile(sorted, 95));
    }

    @Test
    void csvFieldsAreQuoted() {
        assertEquals("\"a,b\"", Measurements.csv("a,b"));
        assertEquals("\"say \"\"hi\"\"\"", Measurements.csv("say \"hi\""));
    }
}
