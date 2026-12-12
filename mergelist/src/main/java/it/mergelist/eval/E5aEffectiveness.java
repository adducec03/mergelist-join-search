package it.mergelist.eval;

import static it.mergelist.eval.Measurements.csv;

import it.mergelist.index.ColumnIndexer;
import it.mergelist.search.MergeListSearcher;
import it.mergelist.search.MergeListSearcher.Result;
import it.mergelist.stats.DatasetStats;
import it.mergelist.stats.DatasetStats.ColumnType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.apache.lucene.document.Document;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.store.FSDirectory;

/**
 * E5a — effectiveness judged by hand (docs/report/EXPERIMENTS.md), in two steps.
 *
 * <ol>
 *   <li>{@link #prepare}: chooses the query columns at random (fixed seed) and writes judgments.csv, one row per
 *   result of MergeList, with empty columns for the three judges.</li>
 *   <li>{@link #evaluate}: reads the filled file, decides each result by majority and computes P@5, P@10, MAP.</li>
 * </ol>
 */
public final class E5aEffectiveness {

    static final String HEADER = "query_no,query_type,query_id,query_page,query_header,query_values,query_sample,"
            + "rank,result_id,result_page,result_header,overlap,shared_sample,giudice1,giudice2,giudice3,categoria_fp";
    private static final int SAMPLE = 5;

    /** Totals of the evaluation, for one group of queries (all, text, numeric/date). */
    public record Summary(String group, int queries, double p5, double p10, double map) {
    }

    private E5aEffectiveness() {
    }

    // ------------------------------------------------------------------ step 1: judgments.csv

    /**
     * Chooses textQueries text columns and otherQueries numeric or date columns (type as in DatasetStats) with at
     * least minValues values and at least one result, at most one per table, visiting the columns in random order
     * (seed); writes one row per top-k result into file. Refuses to overwrite file: it may hold the judgments.
     *
     * @return the number of rows written
     */
    public static int prepare(Path indexDir, Path file, int textQueries, int otherQueries, int minValues, long seed,
                              int k) throws IOException {
        if (Files.exists(file)) {
            throw new IllegalStateException(file + " esiste già (potrebbe contenere i giudizi): spostalo o "
                    + "cancellalo a mano per rigenerarlo");
        }
        List<String> rows = new ArrayList<>(List.of(HEADER));
        int text = 0;
        int other = 0;
        Set<String> usedTables = new HashSet<>();
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir));
             MergeListSearcher searcher = new MergeListSearcher(indexDir)) {
            StoredFields stored = reader.storedFields();
            for (int doc : Measurements.shuffledDocs(reader, seed)) {
                if (text == textQueries && other == otherQueries) {
                    break;
                }
                Document d = stored.document(doc);
                Set<String> values = Set.of(d.getValues(ColumnIndexer.VALUES));
                ColumnType type = DatasetStats.typeOf(values);
                boolean isText = type == ColumnType.TEXT;
                if (values.size() < minValues || usedTables.contains(d.get(ColumnIndexer.TABLE_ID))
                        || (isText ? text == textQueries : other == otherQueries)) {
                    continue;
                }
                String id = d.get(ColumnIndexer.ID);
                List<Result> results = searcher.search(id, k).results();
                if (results.isEmpty()) {
                    continue;
                }
                usedTables.add(d.get(ColumnIndexer.TABLE_ID));
                int queryNo = text + other + 1;
                if (isText) {
                    text++;
                } else {
                    other++;
                }
                String queryPart = String.join(",", String.valueOf(queryNo),
                        type.name().toLowerCase(Locale.ROOT), csv(id), csv(oneLine(d.get(ColumnIndexer.PAGE))),
                        csv(oneLine(d.get(ColumnIndexer.HEADER))), String.valueOf(values.size()), csv(sample(values)));
                int rank = 1;
                for (Result r : results) {
                    Set<String> shared = new TreeSet<>(searcher.values(r.id()));
                    shared.retainAll(values);
                    rows.add(String.join(",", queryPart, String.valueOf(rank++), csv(r.id()), csv(oneLine(r.page())),
                            csv(oneLine(r.header())), String.valueOf(r.overlap()), csv(sample(shared)), "", "", "", ""));
                }
            }
        }
        Files.createDirectories(file.getParent());
        Files.write(file, rows);
        return rows.size() - 1;
    }

    /** Text on one line (page titles and headers may contain line breaks, which would split a CSV row). */
    static String oneLine(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim();
    }

    /** The first SAMPLE values in alphabetical order, separated by " | ". */
    static String sample(Set<String> values) {
        List<String> sorted = new ArrayList<>(new TreeSet<>(values));
        String joined = String.join(" | ", sorted.subList(0, Math.min(SAMPLE, sorted.size())));
        return sorted.size() > SAMPLE ? joined + " | …" : joined;
    }

    // ------------------------------------------------------------------ step 2: metrics

    /** One judged result: the query, the result and the decision of the majority. */
    record Judged(int queryNo, String queryType, String queryId, String queryHeader, int rank, String resultHeader,
                  boolean relevant, boolean unanimous, String category) {
    }

    /**
     * Reads the filled judgments file (comma or semicolon separated, as saved by a spreadsheet) and decides every
     * result by majority: relevant if at least 2 judges wrote 1. Fails on a missing judgment or one other than 0/1.
     */
    static List<Judged> readJudgments(Path judgments) throws IOException {
        List<String> lines = Files.readAllLines(judgments);
        String headerLine = lines.get(0).replace("\uFEFF", "");
        char sep = headerLine.contains(";") ? ';' : ',';
        List<String> header = parseLine(headerLine, sep);
        int no = header.indexOf("query_no");
        int type = header.indexOf("query_type");
        int id = header.indexOf("query_id");
        int queryHeader = header.indexOf("query_header");
        int rank = header.indexOf("rank");
        int resultHeader = header.indexOf("result_header");
        int category = header.indexOf("categoria_fp");
        int[] judges = {header.indexOf("giudice1"), header.indexOf("giudice2"), header.indexOf("giudice3")};
        if (no < 0 || rank < 0 || judges[0] < 0 || judges[1] < 0 || judges[2] < 0) {
            throw new IllegalStateException("intestazione di " + judgments + " non valida: " + headerLine);
        }

        List<Judged> judged = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).isBlank()) {
                continue;
            }
            List<String> f = parseLine(lines.get(i), sep);
            int ones = 0;
            int zeros = 0;
            for (int j : judges) {
                String v = j < f.size() ? f.get(j).trim() : "";
                if (v.equals("1")) {
                    ones++;
                } else if (v.equals("0")) {
                    zeros++;
                } else {
                    throw new IllegalStateException("riga " + (i + 1) + ": giudizio mancante o diverso da 0/1: '"
                            + v + "'");
                }
            }
            String c = category < f.size() && !f.get(category).isBlank() ? f.get(category).trim() : "?";
            judged.add(new Judged(Integer.parseInt(f.get(no).trim()), f.get(type), f.get(id),
                    queryHeader < 0 ? "" : f.get(queryHeader), Integer.parseInt(f.get(rank).trim()),
                    resultHeader < 0 ? "" : f.get(resultHeader), ones >= 2, ones == 3 || zeros == 3, c));
        }
        return judged;
    }

    /**
     * Computes P@5, P@10 and MAP from the judgments (majority) and writes per_query.csv, summary.csv and
     * fp_categories.csv into outDir. Missing positions of a top-k shorter than k count as not relevant.
     */
    public static List<Summary> evaluate(Path judgments, Path outDir, int k) throws IOException {
        // query_no -> relevance by rank; type and id of every query
        Map<Integer, boolean[]> relevance = new TreeMap<>();
        Map<Integer, String> types = new TreeMap<>();
        Map<Integer, String> ids = new TreeMap<>();
        Map<String, Integer> categories = new TreeMap<>();
        List<Judged> judged = readJudgments(judgments);
        int unanimous = 0;
        for (Judged j : judged) {
            relevance.computeIfAbsent(j.queryNo(), x -> new boolean[k])[j.rank() - 1] = j.relevant();
            types.put(j.queryNo(), j.queryType());
            ids.put(j.queryNo(), j.queryId());
            if (j.unanimous()) {
                unanimous++;
            }
            if (!j.relevant()) {
                categories.merge(j.category(), 1, Integer::sum);
            }
        }
        int results = judged.size();

        List<String> perQuery = new ArrayList<>(List.of("query_no,query_type,query_id,p5,p10,ap"));
        Map<String, List<double[]>> groups = new LinkedHashMap<>();
        for (Map.Entry<Integer, boolean[]> e : relevance.entrySet()) {
            double[] m = {precision(e.getValue(), 5), precision(e.getValue(), 10), averagePrecision(e.getValue())};
            String t = types.get(e.getKey());
            perQuery.add(String.join(",", String.valueOf(e.getKey()), t, csv(ids.get(e.getKey())),
                    f4(m[0]), f4(m[1]), f4(m[2])));
            groups.computeIfAbsent("all", x -> new ArrayList<>()).add(m);
            groups.computeIfAbsent(t.equals("text") ? "text" : "numeric_or_date", x -> new ArrayList<>()).add(m);
        }

        List<Summary> summaries = new ArrayList<>();
        List<String> summary = new ArrayList<>(List.of("group,queries,p5,p10,map"));
        for (Map.Entry<String, List<double[]>> g : groups.entrySet()) {
            List<double[]> ms = g.getValue();
            Summary s = new Summary(g.getKey(), ms.size(), mean(ms, 0), mean(ms, 1), mean(ms, 2));
            summaries.add(s);
            summary.add(String.join(",", s.group(), String.valueOf(s.queries()), f4(s.p5()), f4(s.p10()),
                    f4(s.map())));
        }
        summary.add("");
        summary.add("results_judged," + results);
        summary.add("unanimous_share," + f4(results == 0 ? 0 : (double) unanimous / results));

        List<String> fp = new ArrayList<>(List.of("categoria_fp,results"));
        categories.forEach((c, n) -> fp.add(csv(c) + "," + n));

        Files.createDirectories(outDir);
        Files.write(outDir.resolve("per_query.csv"), perQuery);
        Files.write(outDir.resolve("summary.csv"), summary);
        Files.write(outDir.resolve("fp_categories.csv"), fp);
        return summaries;
    }

    /** P@n: relevant results among the first n, divided by n. */
    static double precision(boolean[] relevant, int n) {
        int hits = 0;
        for (int i = 0; i < Math.min(n, relevant.length); i++) {
            if (relevant[i]) {
                hits++;
            }
        }
        return (double) hits / n;
    }

    /** AP: mean of P@i over the positions i of the relevant results (0 if none is relevant). */
    static double averagePrecision(boolean[] relevant) {
        double sum = 0;
        int hits = 0;
        for (int i = 0; i < relevant.length; i++) {
            if (relevant[i]) {
                hits++;
                sum += (double) hits / (i + 1);
            }
        }
        return hits == 0 ? 0 : sum / hits;
    }

    private static double mean(List<double[]> rows, int column) {
        return rows.stream().mapToDouble(r -> r[column]).average().orElse(0);
    }

    private static String f4(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }

    /** Splits a CSV line; fields may be quoted ("" inside quotes is a quote). */
    static List<String> parseLine(String line, char sep) {
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    field.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == sep) {
                fields.add(field.toString());
                field.setLength(0);
            } else {
                field.append(c);
            }
        }
        fields.add(field.toString());
        return fields;
    }
}
