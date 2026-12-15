package it.mergelist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.mergelist.search.BruteForceSearcher;
import it.mergelist.search.LuceneBooleanSearcher;
import it.mergelist.search.MergeListSearcher;
import it.mergelist.search.MergeListSearcher.Result;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Esperimento E1: correttezza di MergeList sul dataset giocattolo ({@code data/toy/tables.json}).
 *
 * <p>Il toy è descritto in {@code data/toy/README.md}; i risultati attesi sono calcolati a mano.
 * Ogni risultato è confrontato come stringa {@code "Tabella.colonna=overlap"}, in ordine di rango,
 * per esempio {@code "Toy_CitiesNear.city=7"}: così gli attesi si leggono a colpo d'occhio.
 *
 * <p>Prima dei test l'indice del toy viene costruito una volta sola in una cartella temporanea
 * (come il comando {@code index}), poi si interrogano i tre searcher del progetto:
 * MergeList, BruteForce (l'oracolo) e Lucene con BooleanQuery.
 */
class ToyE1Test {

    /** Il toy. Maven esegue i test dalla cartella {@code mergelist/}, da qui il {@code ../}. */
    private static final Path TOY = Path.of("../data/toy/tables.json");

    /** Più grande di qualsiasi lista di risultati possibile sul toy: significa "restituisci tutto". */
    private static final int ALL = 1000;

    /** Cartella temporanea che JUnit cancella alla fine. */
    @TempDir
    static Path tempDir;

    private static Main.Summary summary;
    private static MergeListSearcher mergeList;
    private static BruteForceSearcher bruteForce;
    private static LuceneBooleanSearcher booleanQuery;

    /** Nome della tabella (es. "Toy_Cities") -> id completo; e l'inverso. */
    private static final Map<String, String> idByName = new HashMap<>();
    private static final Map<String, String> nameById = new HashMap<>();

    /** Id delle colonne del toy ("tableId:indice"), per il test di equivalenza. */
    private static final List<String> allColumnIds = new ArrayList<>();

    /** Legge il toy (id e numero di colonne di ogni tabella), costruisce l'indice e apre i searcher. */
    @BeforeAll
    static void setUp() throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        for (String line : Files.readAllLines(TOY, StandardCharsets.UTF_8)) {
            JsonNode table = mapper.readTree(line);
            String name = table.path("referenceContext").asText();
            String id = table.path("id").asText();
            idByName.put(name, id);
            nameById.put(id, name);
            int columns = table.path("maxDimensions").path("column").asInt() + 1;
            for (int c = 0; c < columns; c++) {
                allColumnIds.add(id + ":" + c);
            }
        }

        Path index = tempDir.resolve("toy");
        summary = Main.buildIndex(TOY, index, Long.MAX_VALUE);
        mergeList = new MergeListSearcher(index);
        bruteForce = new BruteForceSearcher(index);
        booleanQuery = new LuceneBooleanSearcher(index);
    }

    @AfterAll
    static void tearDown() throws IOException {
        mergeList.close();
        booleanQuery.close();
    }

    // ---------------------------------------------------------------------------------------------
    // Funzioni di aiuto
    // ---------------------------------------------------------------------------------------------

    /** Id di una colonna: id della tabella + ":" + indice della colonna (da 0). */
    private static String columnId(String tableName, int column) {
        return idByName.get(tableName) + ":" + column;
    }

    /** Un risultato come stringa "Tabella.colonna=overlap". */
    private static String label(Result r) {
        return nameById.get(r.tableId()) + "." + r.header() + "=" + r.overlap();
    }

    /** Top-k di MergeList sulla colonna {@code column} della tabella {@code tableName}, come stringhe. */
    private static List<String> search(String tableName, int column, int k) throws IOException {
        List<String> labels = new ArrayList<>();
        for (Result r : mergeList.search(columnId(tableName, column), k).results()) {
            labels.add(label(r));
        }
        return labels;
    }

    // ---------------------------------------------------------------------------------------------
    // Indicizzazione
    // ---------------------------------------------------------------------------------------------

    /** Il toy ha 15 tabelle e 24 colonne, e tutte devono finire nell'indice. */
    @Test
    void toyIsFullyIndexed() {
        assertEquals(15, summary.indexSummary().tables());
        assertEquals(24, summary.indexSummary().columnsRead());
        assertEquals(24, summary.indexSummary().columnsIndexed());
    }

    // ---------------------------------------------------------------------------------------------
    // Top-k attesi
    // ---------------------------------------------------------------------------------------------

    /**
     * Query {@code Toy_Cities.city} (8 città distinte), k = 5. Il risultato è calcolato a mano:
     * overlap 7, 5, 4, 4, 3. Controlla le colonne restituite, i loro overlap e l'ordine.
     */
    @Test
    void top5OfCities() throws IOException {
        assertEquals(List.of(
                "Toy_CitiesNear.city=7",
                "Toy_Cities5.citta=5",
                "Toy_Municipalities.comune=4",
                "Toy_Regions.capoluogo=4",
                "Toy_Capitals.capoluogo=3"),
                search("Toy_Cities", 0, 5));
    }

    /** Un'altra colonna ({@code Toy_Cities.region}, indice 1): ci sono solo due candidati, con overlap 4 e 2. */
    @Test
    void topKOfRegions() throws IOException {
        assertEquals(List.of(
                "Toy_Regions.regione=4",
                "Toy_RegionsSmall.regione=2"),
                search("Toy_Cities", 1, 5));
    }

    // ---------------------------------------------------------------------------------------------
    // Overlap 0
    // ---------------------------------------------------------------------------------------------

    /**
     * Le colonne senza valori in comune con la query (frutta e anni) non compaiono: MergeList vede solo
     * le colonne che stanno in almeno una posting list dei valori della query.
     */
    @Test
    void columnsWithZeroOverlapAreNotReturned() throws IOException {
        String all = String.join(" ", search("Toy_Cities", 0, ALL));
        assertFalse(all.contains("Toy_Fruit"));
        assertFalse(all.contains("Toy_Years"));
    }

    /** Una query senza nessun match ({@code Toy_Ghost}: Atlantide, Shangri-La) dà una lista vuota. */
    @Test
    void queryWithNoMatchesReturnsEmptyList() throws IOException {
        assertEquals(List.of(), search("Toy_Ghost", 0, 5));
    }

    // ---------------------------------------------------------------------------------------------
    // Pareggi
    // ---------------------------------------------------------------------------------------------

    /**
     * A parità di overlap vince il docId più basso, cioè la colonna che compare prima nel file.
     * Il toy ha un pareggio a 4 (Municipalities prima di Regions) e uno a 3 (Capitals, Fairs, Messy).
     * Con k = 7 si vedono entrambi; con k = 5 (test precedente) il pareggio a 3 taglia la lista e
     * entra solo Capitals.
     */
    @Test
    void tiesAreBrokenByLowerDocId() throws IOException {
        assertEquals(List.of(
                "Toy_CitiesNear.city=7",
                "Toy_Cities5.citta=5",
                "Toy_Municipalities.comune=4",
                "Toy_Regions.capoluogo=4",
                "Toy_Capitals.capoluogo=3",
                "Toy_Fairs.sede=3",
                "Toy_Messy.city=3"),
                search("Toy_Cities", 0, 7));
    }

    // ---------------------------------------------------------------------------------------------
    // Duplicati nella query
    // ---------------------------------------------------------------------------------------------

    /**
     * {@code Toy_Cities.city} ha 9 righe, ma l'ultima è "roma" in minuscolo, cioè "Roma" già presente.
     * L'overlap si calcola su insiemi di valori distinti: la query deve valere 8 valori, non 9.
     */
    @Test
    void duplicatesInTheQueryCountOnce() throws IOException {
        int queryValues = mergeList.search(columnId("Toy_Cities", 0), 5).queryValues();
        assertEquals(8, queryValues);
    }

    // ---------------------------------------------------------------------------------------------
    // Normalizzazione
    // ---------------------------------------------------------------------------------------------

    /**
     * {@code Toy_Messy.city} contiene ROMA, " roma ", Roma, MILANO, milano, "Torino ": dopo la
     * normalizzazione sono 3 valori distinti. Si controlla il numero di valori della query e poi che
     * le colonne con le tre città, scritte in modo diverso, abbiano overlap 3.
     */
    @Test
    void messyValuesAreNormalizedBeforeMatching() throws IOException {
        assertEquals(3, mergeList.search(columnId("Toy_Messy", 0), 5).queryValues());

        assertEquals(List.of(
                "Toy_Cities.city=3",
                "Toy_Cities.sede_legale=3",
                "Toy_CitiesNear.city=3",
                "Toy_Cities5.citta=3",
                "Toy_Capitals.capoluogo=3",
                "Toy_Regions.capoluogo=3",
                "Toy_Fairs.sede=2",
                "Toy_Municipalities.comune=2",
                "Toy_Sparse.city=2",
                "Toy_OneRow.city=1"),
                search("Toy_Messy", 0, ALL));
    }

    // ---------------------------------------------------------------------------------------------
    // Valori nulli
    // ---------------------------------------------------------------------------------------------

    /**
     * {@code Toy_Sparse.city} ha celle vuote e una cella assente: non sono valori, quindi la query vale solo
     * {roma, milano}. {@code Toy_Messy.city} ha una cella vuota: se "" fosse un valore, il suo overlap con
     * questa query sarebbe 3 invece di 2.
     */
    @Test
    void emptyCellsAreNotValues() throws IOException {
        assertEquals(2, mergeList.search(columnId("Toy_Sparse", 0), 5).queryValues());

        List<String> results = search("Toy_Sparse", 0, ALL);
        assertTrue(results.contains("Toy_Messy.city=2"));
        assertFalse(results.contains("Toy_Messy.city=3"));
    }

    // ---------------------------------------------------------------------------------------------
    // k più grande dei candidati
    // ---------------------------------------------------------------------------------------------

    /**
     * La query {@code Toy_Cities.city} ha 9 candidati con overlap &gt; 0. Con k = 1000 se ne
     * ottengono esattamente 9, senza errori.
     */
    @Test
    void kLargerThanCandidatesReturnsAllCandidates() throws IOException {
        assertEquals(List.of(
                "Toy_CitiesNear.city=7",
                "Toy_Cities5.citta=5",
                "Toy_Municipalities.comune=4",
                "Toy_Regions.capoluogo=4",
                "Toy_Capitals.capoluogo=3",
                "Toy_Fairs.sede=3",
                "Toy_Messy.city=3",
                "Toy_Sparse.city=2",
                "Toy_OneRow.city=1"),
                search("Toy_Cities", 0, ALL));
    }

    // ---------------------------------------------------------------------------------------------
    // Esclusione della tabella della query
    // ---------------------------------------------------------------------------------------------

    /**
     * {@code Toy_Cities.sede_legale} è una copia di {@code city} (overlap 8, il massimo) ma sta nella
     * stessa tabella della query: non deve comparire. Nessun risultato può essere di {@code Toy_Cities}.
     */
    @Test
    void queryTableIsExcludedFromResults() throws IOException {
        for (String result : search("Toy_Cities", 0, ALL)) {
            assertFalse(result.startsWith("Toy_Cities."), "tabella della query nei risultati: " + result);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // MergeList == BruteForce == BooleanQuery
    // ---------------------------------------------------------------------------------------------

    /**
     * Ognuna delle 24 colonne del toy viene usata come query (k = ALL). I tre searcher devono dare la
     * stessa lista: stesse colonne, stessi overlap, stesso ordine (anche i pareggi). BruteForce è
     * l'oracolo (intersezione diretta degli insiemi), BooleanQuery è la soluzione di Lucene.
     */
    @Test
    void mergeListEqualsBruteForceEqualsBooleanQuery() throws IOException {
        for (String columnId : allColumnIds) {
            List<Result> expected = bruteForce.search(columnId, ALL);

            assertEquals(expected, mergeList.search(columnId, ALL).results(),
                    "MergeList diverso da BruteForce sulla query " + columnId);
            assertEquals(expected, booleanQuery.search(columnId, ALL),
                    "BooleanQuery diverso da BruteForce sulla query " + columnId);
        }
    }
}