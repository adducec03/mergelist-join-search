package it.mergelist;

import java.nio.file.Files;

/**
 * Entry point: java -jar mergelist/target/mergelist.jar <comando>.
 * A command is added to the switch when it is implemented.
 */
public class Main {

    public static void main(String[] args) {
        if (args.length == 0) {
            printUsage();
            return;
        }
        try {
            Config config = Config.load();
            switch (args[0]) {
                case "check" -> check(config);
                default -> {
                    System.err.println("Comando sconosciuto: " + args[0]);
                    printUsage();
                    System.exit(1);
                }
            }
        } catch (IllegalStateException e) {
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

    private static void printUsage() {
        System.out.println("Uso: java -jar mergelist/target/mergelist.jar <comando>");
        System.out.println("Comandi:");
        System.out.println("  check   mostra i percorsi di config.properties e controlla che il dataset esista");
    }
}
