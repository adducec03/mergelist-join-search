package it.mergelist.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.mergelist.models.TableColumn;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class E5aEffectivenessTest {

    /** 6 tables: 3 with a city column, 3 with a numeric column; every column shares values with the others. */
    private static Path index(Path dir) throws IOException {
        List<TableColumn> columns = new ArrayList<>();
        for (int t = 0; t < 3; t++) {
            Set<String> cities = Set.of("Roma", "Milano", "Torino", "Napoli", "Bari" + t);
            columns.add(new TableColumn("C" + t + ":0", "C" + t, "Città\n" + t, "city", cities, 5, 0));
            Set<String> numbers = Set.of("1", "2", "3", "4", String.valueOf(10 + t));
            columns.add(new TableColumn("N" + t + ":0", "N" + t, "Numeri " + t, "n", numbers, 5, 0));
        }
        return TestIndexes.build(dir.resolve("index"), columns);
    }

    @Test
    void preparesOneRowPerResultWithEmptyJudgments(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("e5a/judgments.csv");
        int rows = E5aEffectiveness.prepare(index(dir), file, 2, 1, 5, 42, 10);

        List<String> lines = Files.readAllLines(file);
        assertEquals(E5aEffectiveness.HEADER, lines.get(0));
        assertEquals(6, rows); // 3 queries (2 text, 1 numeric), 2 results each (the other tables of the same kind)
        assertEquals(7, lines.size());
        List<String> first = E5aEffectiveness.parseLine(lines.get(1), ',');
        assertEquals(17, first.size());
        assertEquals("4", first.get(11)); // overlap
        assertTrue(first.get(13).isEmpty() && first.get(14).isEmpty() && first.get(15).isEmpty());
        assertEquals(2, lines.stream().filter(l -> l.contains(",numeric,")).count());

        // the file may already hold the judgments: never overwritten
        assertThrows(IllegalStateException.class, () -> E5aEffectiveness.prepare(index(dir), file, 2, 1, 5, 42, 10));
    }

    @Test
    void computesMetricsByMajority(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("judgments.csv");
        // semicolon separated, as saved by a spreadsheet; query 1: ranks 1 and 3 relevant; query 2: none
        Files.write(file, List.of(
                "﻿" + E5aEffectiveness.HEADER.replace(',', ';'),
                "1;text;\"T1:0\";p;h;5;s;1;\"A:0\";p;h;3;s;1;1;0;",
                "1;text;\"T1:0\";p;h;5;s;2;\"B:0\";p;h;2;s;0;1;0;N",
                "1;text;\"T1:0\";p;h;5;s;3;\"C;x:0\";p;h;1;s;1;1;1;",
                "2;numeric;\"T2:0\";p;h;5;s;1;\"D:0\";p;h;4;s;0;0;0;G"));

        List<E5aEffectiveness.Summary> summaries = E5aEffectiveness.evaluate(file, dir.resolve("out"), 10);

        E5aEffectiveness.Summary all = summaries.get(0);
        assertEquals("all", all.group());
        assertEquals(2, all.queries());
        assertEquals((2.0 / 5 + 0) / 2, all.p5(), 1e-9);
        assertEquals((2.0 / 10 + 0) / 2, all.p10(), 1e-9);
        assertEquals(((1 + 2.0 / 3) / 2 + 0) / 2, all.map(), 1e-9);
        List<String> fp = Files.readAllLines(dir.resolve("out/fp_categories.csv"));
        assertEquals(List.of("categoria_fp,results", "\"G\",1", "\"N\",1"), fp);
        assertTrue(Files.readAllLines(dir.resolve("out/summary.csv")).contains("unanimous_share,0.5000"));
    }

    @Test
    void refusesMissingJudgments(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("judgments.csv");
        Files.write(file, List.of(E5aEffectiveness.HEADER, "1,text,T,p,h,5,s,1,A,p,h,3,s,1,,0,"));
        assertThrows(IllegalStateException.class, () -> E5aEffectiveness.evaluate(file, dir.resolve("out"), 10));
    }
}
