package it.mergelist;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.mergelist.index.ColumnIndexer;
import it.mergelist.models.TableColumn;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DemoTest {

    @Test
    void showsPreparedAndTypedQueries(@TempDir Path dir) throws IOException {
        Path index = dir.resolve("index");
        try (ColumnIndexer indexer = new ColumnIndexer(index)) {
            indexer.add(new TableColumn("T1:0", "T1", "Cities", "city", Set.of("Roma", "Milano", "Torino"), 3, 0));
            indexer.add(new TableColumn("T2:0", "T2", "Italy", "name", Set.of("roma", "milano", "Bari"), 3, 0));
            indexer.add(new TableColumn("T3:0", "T3", "Lazio", "town", Set.of("roma", "Latina"), 2, 0));
        }
        List<Demo.DemoQuery> queries = List.of(new Demo.DemoQuery("città", "T1:0"),
                new Demo.DemoQuery("assente", "X:9"));
        String input = "1\nT3:0\n7\n2\nq\n";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        Demo.run(index, queries, new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)),
                new PrintStream(bytes, true, StandardCharsets.UTF_8), false);

        String out = bytes.toString(StandardCharsets.UTF_8);
        assertTrue(out.contains("1. città"));
        assertTrue(out.contains(" QUERY  Cities  [city]"));
        assertTrue(out.contains("3 valori: milano · roma · torino"));
        assertTrue(out.contains("  1     2 ████████░░░░ Italy"));       // 2 of 3 values: 8 of 12 blocks
        assertTrue(out.contains("in comune: milano · roma"));
        assertFalse(out.contains("\033["));                             // no colors outside a terminal
        assertTrue(out.contains(" QUERY  Lazio  [town]"));                  // id typed by hand
        assertTrue(out.contains("Numero non valido."));
        assertTrue(out.contains("Errore: colonna non trovata nell'indice: X:9"));
        assertTrue(out.contains("stessi risultati: sì ✓"));
    }
}
