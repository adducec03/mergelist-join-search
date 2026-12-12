package it.mergelist;

import it.mergelist.importer.Parser;
import it.mergelist.index.ColumnIndexer;
import it.mergelist.models.TableColumn;
import it.mergelist.search.MergeListSearcher;
import it.mergelist.search.MergeListSearcher.Result;
import it.mergelist.search.MergeListSearcher.SearchResult;
import it.mergelist.stats.DatasetStats;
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
        DatasetStats stats = readStats(config.datasetPath, maxTables);
        stats.writeCsv(Path.of("results/stats"));
        StatsCharts.write(stats, Path.of("results/figures"));
        System.out.printf("Tabelle: %d, colonne: %d, tempo: %d s%n",
                stats.tables(), stats.columns(), (System.currentTimeMillis() - start) / 1000);
        System.out.println("Scritti results/stats/*.csv e results/figures/*.png");
    }

    /** Reads the dataset and adds every column to the statistics. */
    static DatasetStats readStats(Path dataset, long maxTables) throws IOException {
        DatasetStats stats = new DatasetStats();
        readColumns(dataset, maxTables, column -> stats.addColumn(column.getTableId(), column.getValues(),
                column.getCellCount(), column.getNullCount()));
        return stats;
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
            tables = readColumns(dataset, maxTables, column -> {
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
    static long readColumns(Path dataset, long maxTables, ColumnAction action) throws IOException {
        Parser parser = new Parser();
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
        System.out.println("  search <nome> <tableId> <colonna> [k]");
        System.out.println("                     top-k colonne (default 10) con piu' valori in comune con la colonna indicata;");
        System.out.println("                     tableId tra virgolette, es. \"http://dbpedia.org/resource/...&ref=4_2\"");
    }
}
