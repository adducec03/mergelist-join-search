package it.mergelist.eval;

import static it.mergelist.eval.Measurements.csv;

import it.mergelist.eval.E5aEffectiveness.Judged;
import it.mergelist.index.ColumnIndexer;
import it.mergelist.search.MergeListSearcher;
import it.mergelist.search.MergeListSearcher.Result;
import it.mergelist.stats.DatasetStats;
import it.mergelist.stats.DatasetStats.ColumnType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.lucene.document.Document;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.store.FSDirectory;

/**
 * E5b — effectiveness measured automatically (docs/report/EXPERIMENTS.md): a result is relevant if its header is
 * similar to the header of the query (Jaccard on the header tokens &gt;= 0.5). Also the agreement of this rule with
 * the judgments of E5a.
 */
public final class E5bHeaderSimilarity {

    static final double THRESHOLD = 0.5;

    /** Totals of the evaluation, for one group of queries (all, text, numeric/date). */
    public record Summary(String group, int queries, double p5, double p10, double map) {
    }

    /** Agreement between the rule and the majority of the judges on the results of E5a. */
    public record Agreement(int results, int bothRelevant, int onlyJudges, int onlyRule, int neither,
                            double agreement, double kappa) {
    }

    private E5bHeaderSimilarity() {
    }

    // ------------------------------------------------------------------ the rule

    /**
     * Tokens of a header: lower case, split on everything that is not a letter or a digit. A missing header
     * ("column_&lt;n&gt;", the name given by the Parser, or empty) has no tokens.
     */
    static Set<String> tokens(String header) {
        if (header == null || header.isBlank() || header.matches("column_\\d+")) {
            return Set.of();
        }
        Set<String> tokens = new HashSet<>(Arrays.asList(header.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")));
        tokens.remove("");
        return tokens;
    }

    /** Jaccard of the token sets: |A ∩ B| / |A ∪ B| (0 if one header is missing). */
    static double jaccard(String a, String b) {
        Set<String> ta = tokens(a);
        Set<String> tb = tokens(b);
        if (ta.isEmpty() || tb.isEmpty()) {
            return 0;
        }
        Set<String> common = new HashSet<>(ta);
        common.retainAll(tb);
        return (double) common.size() / (ta.size() + tb.size() - common.size());
    }

    static boolean relevant(String queryHeader, String resultHeader) {
        return jaccard(queryHeader, resultHeader) >= THRESHOLD;
    }

    // ------------------------------------------------------------------ the experiment

    /**
     * Visits the columns in random order (seed) and takes the first n with a header and at least one result;
     * judges their top-k with the rule and writes results.csv, per_query.csv and summary.csv into outDir.
     */
    public static List<Summary> run(Path indexDir, Path outDir, int n, long seed, int k) throws IOException {
        List<String> results = new ArrayList<>(List.of(
                "query_id,query_type,query_header,query_values,rank,result_id,result_header,overlap,jaccard,relevant"));
        List<String> perQuery = new ArrayList<>(List.of("query_id,query_type,query_header,query_values,p5,p10,ap"));
        Map<String, List<double[]>> groups = new LinkedHashMap<>();
        int skippedNoHeader = 0;
        int skippedNoResults = 0;
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir));
             MergeListSearcher searcher = new MergeListSearcher(indexDir)) {
            StoredFields stored = reader.storedFields();
            int taken = 0;
            for (int doc : Measurements.shuffledDocs(reader, seed)) {
                if (taken == n) {
                    break;
                }
                Document d = stored.document(doc);
                String header = d.get(ColumnIndexer.HEADER);
                if (tokens(header).isEmpty()) {
                    skippedNoHeader++;
                    continue;
                }
                String id = d.get(ColumnIndexer.ID);
                List<Result> top = searcher.search(id, k).results();
                if (top.isEmpty()) {
                    skippedNoResults++;
                    continue;
                }
                taken++;
                Set<String> values = Set.of(d.getValues(ColumnIndexer.VALUES));
                String type = DatasetStats.typeOf(values) == ColumnType.TEXT ? "text" : "numeric_or_date";
                String queryPart = String.join(",", csv(id), type, csv(oneLine(header)),
                        String.valueOf(values.size()));
                boolean[] relevance = new boolean[k];
                for (int i = 0; i < top.size(); i++) {
                    Result r = top.get(i);
                    double j = jaccard(header, r.header());
                    relevance[i] = j >= THRESHOLD;
                    results.add(String.join(",", queryPart, String.valueOf(i + 1), csv(r.id()),
                            csv(oneLine(r.header())), String.valueOf(r.overlap()), f4(j), relevance[i] ? "1" : "0"));
                }
                double[] m = {E5aEffectiveness.precision(relevance, 5), E5aEffectiveness.precision(relevance, 10),
                        E5aEffectiveness.averagePrecision(relevance)};
                perQuery.add(String.join(",", queryPart, f4(m[0]), f4(m[1]), f4(m[2])));
                groups.computeIfAbsent("all", x -> new ArrayList<>()).add(m);
                groups.computeIfAbsent(type, x -> new ArrayList<>()).add(m);
            }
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
        summary.add("seed," + seed);
        summary.add("threshold," + THRESHOLD);
        summary.add("skipped_queries_without_header," + skippedNoHeader);
        summary.add("skipped_queries_without_results," + skippedNoResults);

        Files.createDirectories(outDir);
        Files.write(outDir.resolve("results.csv"), results);
        Files.write(outDir.resolve("per_query.csv"), perQuery);
        Files.write(outDir.resolve("summary.csv"), summary);
        return summaries;
    }

    // ------------------------------------------------------------------ agreement with E5a

    /**
     * Applies the rule to every result of the E5a judgments file and compares it with the majority of the judges:
     * contingency table, share of results with the same decision and Cohen's kappa. Writes outFile.
     */
    public static Agreement agreement(Path judgments, Path outFile) throws IOException {
        int both = 0;
        int onlyJudges = 0;
        int onlyRule = 0;
        int neither = 0;
        for (Judged j : E5aEffectiveness.readJudgments(judgments)) {
            boolean rule = relevant(j.queryHeader(), j.resultHeader());
            if (j.relevant() && rule) {
                both++;
            } else if (j.relevant()) {
                onlyJudges++;
            } else if (rule) {
                onlyRule++;
            } else {
                neither++;
            }
        }
        int total = both + onlyJudges + onlyRule + neither;
        double observed = total == 0 ? 0 : (double) (both + neither) / total;
        // agreement expected by chance, from how often each of the two says "relevant"
        double judgesYes = total == 0 ? 0 : (double) (both + onlyJudges) / total;
        double ruleYes = total == 0 ? 0 : (double) (both + onlyRule) / total;
        double expected = judgesYes * ruleYes + (1 - judgesYes) * (1 - ruleYes);
        double kappa = expected == 1 ? 1 : (observed - expected) / (1 - expected);
        Agreement a = new Agreement(total, both, onlyJudges, onlyRule, neither, observed, kappa);

        Files.createDirectories(outFile.getParent());
        Files.write(outFile, List.of("metric,value",
                "results," + total,
                "judges_1_rule_1," + both,
                "judges_1_rule_0," + onlyJudges,
                "judges_0_rule_1," + onlyRule,
                "judges_0_rule_0," + neither,
                "agreement," + f4(observed),
                "cohen_kappa," + f4(kappa)));
        return a;
    }

    private static double mean(List<double[]> rows, int column) {
        return rows.stream().mapToDouble(r -> r[column]).average().orElse(0);
    }

    private static String oneLine(String text) {
        return E5aEffectiveness.oneLine(text);
    }

    private static String f4(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }
}
