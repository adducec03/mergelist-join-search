package it.mergelist;

import it.mergelist.index.ColumnIndexer;
import it.mergelist.search.LuceneBooleanSearcher;
import it.mergelist.search.MergeListSearcher;
import it.mergelist.search.MergeListSearcher.Result;
import it.mergelist.search.MergeListSearcher.SearchResult;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.apache.lucene.document.Document;

/**
 * Live demo: a menu of prepared query columns (one per message of the presentation) or any column id;
 * for each query the top-k of MergeList with the shared values, and the time of MergeList and Lucene.
 * With color = true (a real terminal) the screen is cleared before each query and ANSI colors are used.
 */
public final class Demo {

    /** A prepared query: what it shows and the column id. */
    public record DemoQuery(String label, String columnId) {
    }

    /** The queries of the presentation (ids of the full index; #n = query of results/e5a/judgments.csv). */
    public static final List<DemoQuery> QUERIES = List.of(
            new DemoQuery("Treni passeggeri europei (#1): un join buono, poi 'bavaria' = regione",
                    "http://dbpedia.org/resource/List_of_named_passenger_trains_of_Europe?dbpv=2016-10&nif=table&ref=8_2:0"),
            new DemoQuery("Medaglie di scherma 2012 (#18): stesse atlete in altri anni, overlap basso ma join veri",
                    "http://dbpedia.org/resource/2012_Asian_Fencing_Championships?dbpv=2016-10&nif=table&ref=1.2_2:0"),
            new DemoQuery("Partiti malesi (#3): stesso template elettorale, 9 valori ma centinaia di migliaia di posting",
                    "http://dbpedia.org/resource/Lingga_(state_constituency)?dbpv=2016-10&nif=table&ref=2_4:0"),
            new DemoQuery("Anni All-Star Game (#30): in comune solo gli anni",
                    "http://dbpedia.org/resource/List_of_Major_League_Baseball_All-Star_Game_broadcasters?dbpv=2016-10&nif=table&ref=2.5_2:0"),
            new DemoQuery("Table of bases: query grande (256 valori), il costo di MergeList",
                    "http://dbpedia.org/resource/Table_of_bases?dbpv=2016-10&nif=table&ref=0_1:10"));

    private static final int K = 10;
    private static final int SAMPLE = 4;
    private static final int WIDTH = 100;
    private static final int BAR = 12;

    // ANSI escape codes
    private static final String BOLD = "\033[1m";
    private static final String DIM = "\033[2m";
    private static final String YELLOW = "\033[33m";
    private static final String CYAN = "\033[36m";
    private static final String GREEN = "\033[32m";
    private static final String RED = "\033[31m";
    private static final String RESET = "\033[0m";
    private static final String CLEAR_SCREEN = "\033[H\033[2J";

    /** Kept in a field: a logger without references may be garbage collected and lose its level. */
    private static final Logger LUCENE_LOGGER = Logger.getLogger("org.apache.lucene");

    private final PrintStream out;
    private final boolean color;

    private Demo(PrintStream out, boolean color) {
        this.out = out;
        this.color = color;
    }

    /** Runs the menu loop on the index in indexDir until "q" or the end of the input. */
    public static void run(Path indexDir, List<DemoQuery> queries, InputStream input, PrintStream out,
                           boolean color) throws IOException {
        LUCENE_LOGGER.setLevel(Level.SEVERE); // no technical notices of Lucene on the demo screen
        new Demo(out, color).loop(indexDir, queries, input);
    }

    private void loop(Path indexDir, List<DemoQuery> queries, InputStream input) throws IOException {
        try (MergeListSearcher mergeList = new MergeListSearcher(indexDir);
             LuceneBooleanSearcher lucene = new LuceneBooleanSearcher(indexDir)) {
            out.println("Indice: " + indexDir + " — riscaldamento...");
            for (int i = 0; i < 3; i++) { // JIT and disk cache, so that the first query shown is not slow
                for (DemoQuery q : queries) {
                    try {
                        mergeList.search(q.columnId(), K);
                        lucene.search(q.columnId(), K);
                    } catch (IllegalArgumentException e) {
                        // a prepared column missing from this index: reported when chosen
                    }
                }
            }
            BufferedReader in = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            while (true) {
                out.println();
                for (int i = 0; i < queries.size(); i++) {
                    out.printf("  %s %s%n", paint(BOLD, (i + 1) + "."), queries.get(i).label());
                }
                out.print("\nNumero della query, id di una colonna (\"tableId:colonna\") oppure q per uscire: ");
                out.flush();
                String line = in.readLine();
                if (line == null || line.trim().equalsIgnoreCase("q")) {
                    return;
                }
                String choice = line.trim();
                if (choice.isEmpty()) {
                    continue;
                }
                String columnId = choice;
                if (choice.matches("\\d+")) {
                    int n = Integer.parseInt(choice);
                    if (n < 1 || n > queries.size()) {
                        out.println(paint(RED, "Numero non valido."));
                        continue;
                    }
                    columnId = queries.get(n - 1).columnId();
                }
                try {
                    show(mergeList, lucene, columnId);
                } catch (IllegalArgumentException e) {
                    out.println(paint(RED, "Errore: " + e.getMessage()));
                }
            }
        }
    }

    /** Prints the query, its top-k as a table (overlap bar, page, header, shared values) and the costs. */
    private void show(MergeListSearcher mergeList, LuceneBooleanSearcher lucene, String columnId)
            throws IOException {
        Document query = mergeList.column(columnId);
        Set<String> queryValues = Set.of(query.getValues(ColumnIndexer.VALUES));

        long start = System.nanoTime();
        SearchResult result = mergeList.search(columnId, K);
        double mergeListMs = (System.nanoTime() - start) / 1e6;
        start = System.nanoTime();
        List<Result> luceneResults = lucene.search(columnId, K);
        double luceneMs = (System.nanoTime() - start) / 1e6;

        if (color) {
            out.print(CLEAR_SCREEN);
        }
        out.println("═".repeat(WIDTH));
        out.printf(" QUERY  %s  [%s]%n", paint(BOLD, cut(query.get(ColumnIndexer.PAGE), 60)),
                query.get(ColumnIndexer.HEADER));
        out.println("        " + cut(queryValues.size() + " valori: " + sample(queryValues), WIDTH - 8));
        out.println("═".repeat(WIDTH));
        out.println(paint(BOLD, String.format(" %2s  %-17s %-50s %s", "#", "overlap", "pagina", "header")));
        out.println(); // a blank line between the column names and the results
        int rank = 1;
        for (Result r : result.results()) {
            Set<String> shared = new TreeSet<>(mergeList.values(r.id()));
            shared.retainAll(queryValues);
            out.printf(" %2d  %s %s %s %s%n", rank++, paint(YELLOW, String.format("%4d", r.overlap())),
                    bar(r.overlap(), queryValues.size()), paint(CYAN, String.format("%-50s", cut(r.page(), 50))),
                    cut(r.header(), 28));
            out.println(" ".repeat(23) + paint(DIM, cut("in comune: " + sample(shared), WIDTH - 23)));
        }
        if (result.results().isEmpty()) {
            out.println(" Nessuna colonna con valori in comune.");
        }
        out.println("─".repeat(WIDTH));
        out.printf(" MergeList  %8.1f ms    posting letti %,d    candidati %,d%n", mergeListMs,
                result.postingsRead(), result.candidates());
        boolean same = luceneResults.equals(result.results());
        out.printf(" Lucene     %8.1f ms    stessi risultati: %s%n", luceneMs,
                same ? paint(GREEN, "sì ✓") : paint(RED, "NO ✗"));
        out.println("─".repeat(WIDTH));
    }

    /** Bar of BAR characters: the share of the query values that the result contains. */
    static String bar(int overlap, int queryValues) {
        long full = queryValues == 0 ? 1 : Math.round((double) overlap * BAR / queryValues);
        int n = (int) Math.max(1, Math.min(BAR, full)); // at least one block: every result has overlap >= 1
        return "█".repeat(n) + "░".repeat(BAR - n);
    }

    private String paint(String code, String text) {
        return color ? code + text + RESET : text;
    }

    /** Text on one line, cut to max characters. */
    private static String cut(String text, int max) {
        String t = text == null ? "" : text.replaceAll("\\s+", " ");
        return t.length() > max ? t.substring(0, max - 1) + "…" : t;
    }

    /** The first SAMPLE values in alphabetical order, separated by " · ". */
    private static String sample(Set<String> values) {
        List<String> sorted = new ArrayList<>(new TreeSet<>(values));
        String joined = String.join(" · ", sorted.subList(0, Math.min(SAMPLE, sorted.size())));
        return sorted.size() > SAMPLE ? joined + " · … (" + sorted.size() + ")" : joined;
    }
}
