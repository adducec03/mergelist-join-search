package it.mergelist;

import it.mergelist.importer.Parser;
import it.mergelist.models.TableColumn;
import it.mergelist.stats.DatasetStats;
import it.mergelist.stats.StatsCharts;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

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
                default -> {
                    System.err.println("Comando sconosciuto: " + args[0]);
                    printUsage();
                    System.exit(1);
                }
            }
        } catch (IllegalStateException | IOException | UncheckedIOException e) {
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

    /** Reads the dataset line by line (one table per line) and adds every column to the statistics. */
    static DatasetStats readStats(Path dataset, long maxTables) throws IOException {
        Parser parser = new Parser();
        DatasetStats stats = new DatasetStats();
        long lines = 0;
        long badLines = 0;
        try (BufferedReader reader = Files.newBufferedReader(dataset, StandardCharsets.UTF_8)) {
            String line;
            while (lines < maxTables && (line = reader.readLine()) != null) {
                lines++;
                try {
                    for (TableColumn column : parser.parse(line)) {
                        stats.addColumn(column.getTableId(), column.getValues(),
                                column.getCellCount(), column.getNullCount());
                    }
                } catch (IOException e) {
                    badLines++;
                }
                if (lines % 50_000 == 0) {
                    System.out.println("  lette " + lines + " tabelle...");
                }
            }
        }
        if (badLines > 0) {
            System.out.println("Righe JSON non valide (saltate): " + badLines);
        }
        return stats;
    }

    private static void printUsage() {
        System.out.println("Uso: java -jar mergelist/target/mergelist.jar <comando>");
        System.out.println("Comandi:");
        System.out.println("  check       mostra i percorsi di config.properties e controlla che il dataset esista");
        System.out.println("  stats [n]   statistiche delle prime n tabelle (tutte se omesso) -> results/stats, results/figures");
    }
}
