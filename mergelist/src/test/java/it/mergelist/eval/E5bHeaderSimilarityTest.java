package it.mergelist.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.mergelist.models.TableColumn;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class E5bHeaderSimilarityTest {

    @Test
    void jaccardOnHeaderTokens() {
        assertEquals(Set.of("train", "name"), E5bHeaderSimilarity.tokens("Train  Name"));
        assertEquals(Set.of("height", "m", "ft"), E5bHeaderSimilarity.tokens("Height (m / ft)"));
        assertEquals(0.5, E5bHeaderSimilarity.jaccard("Train Name", "name"), 1e-9);
        assertEquals(1.0, E5bHeaderSimilarity.jaccard("Party", "party"), 1e-9);
        assertEquals(0.0, E5bHeaderSimilarity.jaccard("Replaced by", "Manager"), 1e-9);
        assertTrue(E5bHeaderSimilarity.relevant("Train Name", "Name"));
        assertFalse(E5bHeaderSimilarity.relevant("Head of State", "Host"));
        // a missing header is never similar, not even to another missing header
        assertEquals(Set.of(), E5bHeaderSimilarity.tokens("column_0"));
        assertFalse(E5bHeaderSimilarity.relevant("column_0", "column_0"));
    }

    @Test
    void runsOnColumnsWithAHeader(@TempDir Path dir) throws IOException {
        Path index = TestIndexes.build(dir.resolve("index"), List.of(
                new TableColumn("T1:0", "T1", "P1", "city", Set.of("roma", "milano", "torino"), 3, 0),
                new TableColumn("T2:0", "T2", "P2", "City name", Set.of("roma", "milano"), 2, 0),
                new TableColumn("T3:0", "T3", "P3", "town", Set.of("roma"), 1, 0),
                new TableColumn("T4:0", "T4", "P4", "column_0", Set.of("roma", "napoli"), 2, 0),
                new TableColumn("T5:0", "T5", "P5", "word", Set.of("solo"), 1, 0)));

        List<E5bHeaderSimilarity.Summary> s = E5bHeaderSimilarity.run(index, dir.resolve("out"), 10, 42, 10);

        assertEquals("all", s.get(0).group());
        assertEquals(3, s.get(0).queries()); // T4 has no header, T5 no result
        List<String> summary = Files.readAllLines(dir.resolve("out/summary.csv"));
        assertTrue(summary.contains("skipped_queries_without_header,1"));
        assertTrue(summary.contains("skipped_queries_without_results,1"));
        // T1 "city": results T2 "City name" (overlap 2, Jaccard 0.5 -> relevant), T3, T4 -> P@5 = 1/5
        List<String> perQuery = Files.readAllLines(dir.resolve("out/per_query.csv"));
        assertTrue(perQuery.stream().anyMatch(l -> l.startsWith("\"T1:0\",text,\"city\",3,0.2000,0.1000,1.0000")),
                perQuery.toString());
    }

    @Test
    void agreementWithTheJudges(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("judgments.csv");
        // judges / rule: 1/1, 1/0, 0/1, 0/0
        Files.write(file, List.of(E5aEffectiveness.HEADER,
                "1,text,Q,p,Name,5,s,1,A,p,Name,3,s,1,1,1,",
                "1,text,Q,p,Name,5,s,2,B,p,Title,2,s,1,1,0,",
                "1,text,Q,p,Name,5,s,3,C,p,Name,1,s,0,0,0,G",
                "1,text,Q,p,Name,5,s,4,D,p,column_1,1,s,0,0,1,N"));

        E5bHeaderSimilarity.Agreement a = E5bHeaderSimilarity.agreement(file, dir.resolve("out/agreement.csv"));

        assertEquals(4, a.results());
        assertEquals(1, a.bothRelevant());
        assertEquals(1, a.onlyJudges());
        assertEquals(1, a.onlyRule());
        assertEquals(1, a.neither());
        assertEquals(0.5, a.agreement(), 1e-9);
        assertEquals(0.0, a.kappa(), 1e-9); // 50% is exactly what chance gives here
        assertTrue(Files.readAllLines(dir.resolve("out/agreement.csv")).contains("cohen_kappa,0.0000"));
    }
}
