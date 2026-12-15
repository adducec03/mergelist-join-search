package it.mergelist;

import it.mergelist.eval.E2Correctness;
import it.mergelist.eval.E3Efficiency;
import it.mergelist.eval.E4Scalability;
import it.mergelist.eval.E5aEffectiveness;
import it.mergelist.eval.E5bHeaderSimilarity;
import it.mergelist.importer.Parser;
import it.mergelist.index.ColumnIndexer;
import it.mergelist.models.TableColumn;
import it.mergelist.search.MergeListSearcher;
import it.mergelist.search.MergeListSearcher.Result;
import it.mergelist.search.MergeListSearcher.SearchResult;
import it.mergelist.stats.DatasetStats;
import it.mergelist.stats.IndexStats;
import it.mergelist.stats.StatsCharts;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Entry point: java -jar mergelist/target/mergelist.jar <comando>.
 * A command is added to the switch when it is implemented.
 */
public class Main {

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            printUsage();
            return;
        }
        try {
            Config config = Config.load();
            switch (args[0]) {
                case "check" -> check(config);
                case "stats" -> stats(config, args.length > 1 ? Long.parseLong(args[1]) : Long.MAX_VALUE);
                case "index" -> {
                    if (args.length < 2) {
                        throw new IllegalStateException("manca il nome dell'indice: index <nome> [n]");
                    }
                    index(config, args[1], args.length > 2 ? Long.parseLong(args[2]) : Long.MAX_VALUE);
                }
                case "index-stats" -> indexStats(config, args.length > 1 ? args[1] : "full");
                case "demo" -> Demo.run(existingIndex(config, args.length > 1 ? args[1] : "full"), Demo.QUERIES,
                        System.in, System.out, System.console() != null); // colors only in a real terminal
                case "eval" -> eval(config, args.length > 1 ? args[1] : "");
                case "bench" -> bench(config, args.length > 1 ? args[1] : "");
                case "search" -> {
                    if (args.length < 4) {
                        throw new IllegalStateException("uso: search <nome> <tableId> <colonna> [k]");
                    }
                    int k = args.length > 4 ? Integer.parseInt(args[4]) : 10;
                    search(existingIndex(config, args[1]), args[2] + ":" + args[3], k);
                }
                default -> {
                    System.err.println("Comando sconosciuto: " + args[0]);
                    printUsage();
                    System.exit(1);
                }
            }
        } catch (IllegalStateException | IllegalArgumentException | IOException | UncheckedIOException e) {
            System.err.println("Errore: " + e.getMessage());
            System.exit(1);
        }
    }

    /** Prints the configured paths and checks that the dataset is reachable. */
    private static void check(Config config) {
        System.out.println("dataset.path = " + config.datasetPath);
        System.out.println("index.dir    = " + config.indexDir);
        if (Files.isRegularFile(config.datasetPath)) {
            System.out.println("OK: dataset trovato.");
        } else {
            System.out.println("ATTENZIONE: il dataset non esiste (disco non collegato o percorso sbagliato).");
        }
    }

    /** Statistics of the first maxTables tables of the dataset: CSV in results/stats, charts in results/figures. */
    private static void stats(Config config, long maxTables) throws IOException {
        if (!Files.isRegularFile(config.datasetPath)) {
            throw new IllegalStateException("il dataset non esiste: " + config.datasetPath);
        }
        System.setProperty("java.awt.headless", "true"); // draw the charts without opening windows
        long start = System.currentTimeMillis();
        Parser parser = new Parser();
        DatasetStats stats = readStats(config.datasetPath, maxTables, parser);
        stats.writeCsv(Path.of("results/stats"));
        writeAnomalies(parser, stats, Path.of("results/stats"));
        StatsCharts.write(stats, Path.of("results/figures"));
        System.out.printf("Tabelle: %d, colonne: %d, tempo: %d s%n",
                stats.tables(), stats.columns(), (System.currentTimeMillis() - start) / 1000);
        System.out.println("Anomalie: " + Files.readAllLines(Path.of("results/stats/anomalies.csv")));
        System.out.println("Scritti results/stats/*.csv e results/figures/*.png");
    }

    /** Reads the dataset and adds every column to the statistics. */
    static DatasetStats readStats(Path dataset, long maxTables) throws IOException {
        return readStats(dataset, maxTables, new Parser());
    }

    /** As readStats, with the parser that counts the anomalies (read them afterwards with parser.anomalies()). */
    static DatasetStats readStats(Path dataset, long maxTables, Parser parser) throws IOException {
        DatasetStats stats = new DatasetStats();
        readColumns(dataset, maxTables, parser, column -> stats.addColumn(column.getTableId(), column.getValues(),
                column.getCellCount(), column.getNullCount()));
        return stats;
    }

    /**
     * anomalies.csv: the parser's counters, plus tables with no data cell (valid lines that gave no column)
     * and columns with no value.
     */
    static void writeAnomalies(Parser parser, DatasetStats stats, Path dir) throws IOException {
        Map<String, Long> anomalies = new LinkedHashMap<>(parser.anomalies());
        long validLines = parser.tablesParsed();
        anomalies.put("tables_without_data_cells", validLines - stats.tables());
        anomalies.put("columns_without_values", stats.distinctValuesDistribution().getOrDefault(0, 0L));
        List<String> lines = new ArrayList<>(List.of("anomaly,count"));
        anomalies.forEach((name, count) -> lines.add(name + "," + count));
        Files.createDirectories(dir);
        Files.write(dir.resolve("anomalies.csv"), lines);
    }

    /** Builds the index <index.dir>/<name> from the first maxTables tables and saves a summary in results/index. */
    private static void index(Config config, String name, long maxTables) throws IOException {
        if (!Files.isRegularFile(config.datasetPath)) {
            throw new IllegalStateException("il dataset non esiste: " + config.datasetPath);
        }
        Path dir = config.indexDir.resolve(name);
        long start = System.currentTimeMillis();
        Summary summary = buildIndex(config.datasetPath, dir, maxTables);
        long seconds = (System.currentTimeMillis() - start) / 1000;
        double sizeMb = folderSize(dir) / (1024.0 * 1024.0);

        IndexSummary indexSummary = summary.indexSummary();
        System.out.printf("Indice %s: %d tabelle, %d colonne lette, %d colonne indicizzate, %d s, %.1f MB%n",
                dir, indexSummary.tables(), indexSummary.columnsRead(), indexSummary.columnsIndexed(), seconds, sizeMb);
        Path csv = Path.of("results/index/" + name + ".csv");
        Files.createDirectories(csv.getParent());
        Files.write(csv, List.of("index,tables,columns_read,columns_indexed,seconds,size_mb",
                String.format(java.util.Locale.ROOT, "%s,%d,%d,%d,%d,%.1f", name, indexSummary.tables(),
                        indexSummary.columnsRead(), indexSummary.columnsIndexed(), seconds, sizeMb)));
        System.out.println("Scritto " + csv);

        Path tablesCsv = Path.of("results/index/" + name + "_tables.csv");

        List<String> tableLines = new ArrayList<>();
        tableLines.add("tableId,tableName,numberColumns");

        Map<String, TableSummary> tableSummaries = summary.tableSummaries();
        for (TableSummary table : tableSummaries.values()) {
            tableLines.add(String.format("%s,%s,%d", table.tableId(), table.tableName(), table.numberColumns()));
        }

        Files.write(tablesCsv, tableLines, StandardCharsets.UTF_8);

        System.out.println("Scritto " + tablesCsv);
    }

    /** What buildIndex has done. */
    record IndexSummary(long tables, long columnsRead, long columnsIndexed) {
    }

    record TableSummary(String tableId, String tableName, int numberColumns) {}

    record Summary(IndexSummary indexSummary, Map<String, TableSummary> tableSummaries) {}

    /** Reads the first maxTables tables and writes one Lucene document per column into dir. */
    static Summary buildIndex(Path dataset, Path dir, long maxTables) throws IOException {
        long[] columns = new long[2]; // [read, indexed]
        long tables;
        Map<String, TableSummary> tableSummaries = new LinkedHashMap<>();
        try (ColumnIndexer indexer = new ColumnIndexer(dir)) {
            tables = readColumns(dataset, maxTables, new Parser(), column -> {
                columns[0]++;

                tableSummaries.compute(column.getTableId(), (id, existing) -> {
                    if (existing == null) {
                        return new TableSummary(id, column.getTableName(), 1);
                    }
                    return new TableSummary(id, existing.tableName(), existing.numberColumns() + 1);
                });

                if (indexer.add(column)) {
                    columns[1]++;
                }
            });
        }
        return new Summary(new IndexSummary(tables, columns[0], columns[1]), tableSummaries);
    }

    /** What to do with each column read from the dataset. */
    interface ColumnAction {
        void accept(TableColumn column) throws IOException;
    }

    /**
     * Reads the dataset line by line (one table per line, never the whole file in memory), turns each line
     * into columns with the Parser and passes them to action. Lines that are not valid JSON are skipped.
     * Returns the number of tables read.
     */
    static long readColumns(Path dataset, long maxTables, Parser parser, ColumnAction action) throws IOException {
        long lines = 0;
        long badLines = 0;
        try (BufferedReader reader = Files.newBufferedReader(dataset, StandardCharsets.UTF_8)) {
            String line;
            while (lines < maxTables && (line = reader.readLine()) != null) {
                lines++;
                List<TableColumn> columns;
                try {
                    columns = parser.parse(line);
                } catch (IOException e) {
                    badLines++;
                    continue;
                }
                for (TableColumn column : columns) {
                    action.accept(column);
                }
                if (lines % 50_000 == 0) {
                    System.out.println("  lette " + lines + " tabelle...");
                }
            }
        }
        if (badLines > 0) {
            System.out.println("Righe JSON non valide (saltate): " + badLines);
        }
        return lines - badLines;
    }

    /** Value frequency read from the index name: CSV in results/stats, chart in results/figures. */
    private static void indexStats(Config config, String name) throws IOException {
        System.setProperty("java.awt.headless", "true");
        long start = System.currentTimeMillis();
        IndexStats stats = IndexStats.compute(existingIndex(config, name));
        stats.writeCsv(name, Path.of("results/stats"));
        StatsCharts.write(stats, Path.of("results/figures"));
        System.out.printf(java.util.Locale.ROOT, "Indice %s: %d valori distinti, %d posting, lunghezza media %.2f, "
                        + "mediana %d, valori in una sola colonna %d, tempo: %d s%n", name, stats.distinctValues(),
                stats.postings(), stats.meanPostingLength(), stats.medianPostingLength(), stats.singletonValues(),
                (System.currentTimeMillis() - start) / 1000);
        System.out.println("Scritti results/stats/values_summary.csv, posting_length_distribution.csv, "
                + "top_values.csv e results/figures/posting_length_hist.png");
    }

    /** Runs an experiment of docs/report/EXPERIMENTS.md; results in results/<experiment>. */
    private static void bench(Config config, String experiment) throws IOException {
        switch (experiment) {
            case "e2" -> {
                // E2: 200 random columns of the 10% index, top-10, seed 42 (PLAN.md §8)
                E2Correctness.Summary s = E2Correctness.run(existingIndex(config, "p10"), Path.of("results/e2"),
                        200, 42, 10);
                System.out.printf("E2: %d query, top-10 identici: %d, stessi overlap: %d%n",
                        s.queries(), s.identical(), s.sameOverlaps());
                System.out.println("Scritti results/e2/queries.csv e results/e2/summary.csv");
            }
            case "e3" -> {
                // E3: 50 queries per band, seed 42, top-10; full index (MergeList, Lucene) and p10 (+ brute force)
                List<String> summary = E3Efficiency.run(existingIndex(config, "full"), existingIndex(config, "p10"),
                        Path.of("results/e3"), 50, 42, 10);
                summary.forEach(System.out::println);
                System.out.println("Scritti results/e3/measures.csv, summary.csv e i grafici PNG");
            }
            case "e4" -> {
                // E4: the same 200 queries (50 per band from p10, seed 42) on p10, p25, p50, full
                List<String> indexes = List.of("p10", "p25", "p50", "full");
                indexes.forEach(name -> existingIndex(config, name));
                List<String> summary = E4Scalability.run(config.indexDir, indexes, Path.of("results/index"),
                        Path.of("results/e4"), 50, 42, 10);
                summary.forEach(System.out::println);
                System.out.println("Scritti results/e4/measures.csv, summary.csv e i grafici PNG");
            }
            default -> throw new IllegalStateException("esperimento sconosciuto: '" + experiment
                    + "' (disponibili: e2, e3, e4)");
        }
    }

    /** Effectiveness experiments (E5a in two steps: prepare the judgments file, then compute the metrics). */
    private static void eval(Config config, String step) throws IOException {
        Path judgments = Path.of("results/e5a/judgments.csv");
        switch (step) {
            case "e5a-prepare" -> {
                // E5a: 20 text + 10 numeric/date columns of the full index, >= 5 values, seed 42, top-10
                int rows = E5aEffectiveness.prepare(existingIndex(config, "full"), judgments, 20, 10, 5, 42, 10);
                System.out.println("Scritto " + judgments + ": " + rows + " risultati da giudicare (30 query)");
            }
            case "e5a" -> {
                if (!Files.isRegularFile(judgments)) {
                    throw new IllegalStateException("manca " + judgments + " (generalo con: eval e5a-prepare)");
                }
                for (E5aEffectiveness.Summary s : E5aEffectiveness.evaluate(judgments, Path.of("results/e5a"), 10)) {
                    System.out.printf(java.util.Locale.ROOT, "E5a %-16s query: %2d  P@5 %.3f  P@10 %.3f  MAP %.3f%n",
                            s.group(), s.queries(), s.p5(), s.p10(), s.map());
                }
                System.out.println("Scritti results/e5a/per_query.csv, summary.csv, fp_categories.csv");
                // agreement of the automatic rule of E5b with the judges, on the same results
                E5bHeaderSimilarity.Agreement a = E5bHeaderSimilarity.agreement(judgments,
                        Path.of("results/e5b/agreement.csv"));
                System.out.printf(java.util.Locale.ROOT, "E5b vs E5a: %d risultati, accordo %.3f, kappa di Cohen %.3f "
                        + "(giudici 1/regola 1: %d, solo giudici: %d, solo regola: %d, nessuno: %d)%n", a.results(),
                        a.agreement(), a.kappa(), a.bothRelevant(), a.onlyJudges(), a.onlyRule(), a.neither());
                System.out.println("Scritto results/e5b/agreement.csv");
            }
            case "e5b" -> {
                // E5b: 500 columns of the full index with a header and at least one result, seed 42, top-10
                for (E5bHeaderSimilarity.Summary s : E5bHeaderSimilarity.run(existingIndex(config, "full"),
                        Path.of("results/e5b"), 500, 42, 10)) {
                    System.out.printf(java.util.Locale.ROOT, "E5b %-16s query: %3d  P@5 %.3f  P@10 %.3f  MAP %.3f%n",
                            s.group(), s.queries(), s.p5(), s.p10(), s.map());
                }
                System.out.println("Scritti results/e5b/results.csv, per_query.csv, summary.csv");
            }
            default -> throw new IllegalStateException("uso: eval e5a-prepare | eval e5a | eval e5b");
        }
    }

    /** Folder of the index name; fails if it has not been built (Lucene would create an empty folder). */
    private static Path existingIndex(Config config, String name) {
        Path dir = config.indexDir.resolve(name);
        if (!Files.isDirectory(dir)) {
            throw new IllegalStateException("indice non trovato: " + dir + " (costruiscilo con: index " + name + ")");
        }
        return dir;
    }

    /** Prints the top-k columns joinable with the column columnId ("tableId:index"), with the time taken. */
    static void search(Path indexDir, String columnId, int k) throws IOException {
        try (MergeListSearcher searcher = new MergeListSearcher(indexDir)) {
            long start = System.nanoTime();
            SearchResult result = searcher.search(columnId, k);
            double millis = (System.nanoTime() - start) / 1_000_000.0;

            System.out.println("Query: " + columnId + " (" + result.queryValues() + " valori)");
            System.out.println();
            int rank = 1;
            for (Result r : result.results()) {
                System.out.printf("%2d. overlap %4d   %s   [%s]%n       %s%n",
                        rank++, r.overlap(), r.page(), r.header(), r.id());
            }
            if (result.results().isEmpty()) {
                System.out.println("Nessuna colonna con valori in comune.");
            }
            System.out.println();
            System.out.printf("Tempo: %.1f ms   posting list lette: %d   posting letti: %d   candidati: %d%n",
                    millis, result.postingListsRead(), result.postingsRead(), result.candidates());
        }
    }

    /** Total size in bytes of the files in a folder. */
    private static long folderSize(Path dir) throws IOException {
        try (Stream<Path> files = Files.walk(dir)) {
            return files.filter(Files::isRegularFile).mapToLong(f -> f.toFile().length()).sum();
        }
    }

    private static void printUsage() {
        System.out.println("Uso: java -jar mergelist/target/mergelist.jar <comando>");
        System.out.println("Comandi:");
        System.out.println("  check              mostra i percorsi di config.properties e controlla che il dataset esista");
        System.out.println("  stats [n]          statistiche delle prime n tabelle (tutte se omesso) -> results/stats, results/figures");
        System.out.println("  index <nome> [n]   indicizza le prime n tabelle (tutte se omesso) in <index.dir>/<nome>");
        System.out.println("  index-stats [nome] frequenza dei valori nell'indice (default full) -> results/stats, results/figures");
        System.out.println("  bench e2           E2: MergeList vs brute force su 200 colonne casuali dell'indice p10 -> results/e2");
        System.out.println("  bench e3           E3: tempi di MergeList, Lucene (full, p10) e brute force (p10) -> results/e3");
        System.out.println("  bench e4           E4: stesse 200 query su p10, p25, p50, full -> results/e4");
        System.out.println("  eval e5a-prepare   E5a: sceglie 30 query (indice full) e scrive results/e5a/judgments.csv da giudicare");
        System.out.println("  eval e5a           E5a: legge i giudizi compilati, calcola P@5, P@10, MAP e l'accordo con E5b -> results/e5a");
        System.out.println("  eval e5b           E5b: 500 query, rilevanza = header simili (Jaccard >= 0.5) -> results/e5b");
        System.out.println("  demo [nome]        demo live sull'indice (default full): query preparate o id libero, MergeList vs Lucene");
        System.out.println("  search <nome> <tableId> <colonna> [k]");
        System.out.println("                     top-k colonne (default 10) con piu' valori in comune con la colonna indicata;");
        System.out.println("                     tableId tra virgolette, es. \"http://dbpedia.org/resource/...&ref=4_2\"");
    }
}
