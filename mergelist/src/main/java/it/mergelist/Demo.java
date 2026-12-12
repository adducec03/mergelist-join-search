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
import org.apache.lucene.document.Document;

/**
 * Live demo: a menu of prepared query columns (one per message of the presentation) or any column id;
 * for each query the top-k of MergeList with the shared values, and the time of MergeList and Lucene.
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

    private Demo() {
    }

    /** Runs the menu loop on the index in indexDir until "q" or the end of the input. */
    public static void run(Path indexDir, List<DemoQuery> queries, InputStream input, PrintStream out)
            throws IOException {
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
                    out.printf("  %d. %s%n", i + 1, queries.get(i).label());
                }
                out.print("Numero della query, id di una colonna (\"tableId:colonna\") oppure q per uscire: ");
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
                        out.println("Numero non valido.");
                        continue;
                    }
                    columnId = queries.get(n - 1).columnId();
                }
                try {
                    show(mergeList, lucene, columnId, out);
                } catch (IllegalArgumentException e) {
                    out.println("Errore: " + e.getMessage());
                }
            }
        }
    }

    /** Prints the query, its top-k with the shared values and the costs. */
    static void show(MergeListSearcher mergeList, LuceneBooleanSearcher lucene, String columnId, PrintStream out)
            throws IOException {
        Document query = mergeList.column(columnId);
        Set<String> queryValues = Set.of(query.getValues(ColumnIndexer.VALUES));

        long start = System.nanoTime();
        SearchResult result = mergeList.search(columnId, K);
        double mergeListMs = (System.nanoTime() - start) / 1e6;
        start = System.nanoTime();
        List<Result> luceneResults = lucene.search(columnId, K);
        double luceneMs = (System.nanoTime() - start) / 1e6;

        out.println();
        out.printf("QUERY  %s  [%s]  %d valori: %s%n", page(query.get(ColumnIndexer.PAGE)),
                query.get(ColumnIndexer.HEADER), queryValues.size(), sample(queryValues));
        out.println();
        int rank = 1;
        for (Result r : result.results()) {
            Set<String> shared = new TreeSet<>(mergeList.values(r.id()));
            shared.retainAll(queryValues);
            out.printf("%2d. overlap %3d  %-45s [%s]%n       in comune: %s%n", rank++, r.overlap(),
                    page(r.page()), r.header(), sample(shared));
        }
        if (result.results().isEmpty()) {
            out.println("Nessuna colonna con valori in comune.");
        }
        out.println();
        out.printf("MergeList: %.1f ms, posting letti %,d, candidati %,d   |   Lucene (BooleanQuery): %.1f ms, "
                        + "stessi risultati: %s%n", mergeListMs, result.postingsRead(), result.candidates(), luceneMs,
                luceneResults.equals(result.results()) ? "sì" : "NO");
    }

    /** Page title, cut to fit one line. */
    private static String page(String page) {
        String p = page == null ? "" : page.replaceAll("\\s+", " ");
        return p.length() > 45 ? p.substring(0, 44) + "…" : p;
    }

    /** The first SAMPLE values in alphabetical order. */
    private static String sample(Set<String> values) {
        List<String> sorted = new ArrayList<>(new TreeSet<>(values));
        String joined = String.join(" | ", sorted.subList(0, Math.min(SAMPLE, sorted.size())));
        return sorted.size() > SAMPLE ? joined + " | … (" + sorted.size() + ")" : joined;
    }
}
