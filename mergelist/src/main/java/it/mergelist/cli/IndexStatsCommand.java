package it.mergelist.cli;

import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;

/** F2 (after F3): value-frequency statistics read from the index (decision D11). */
@Command(name = "index-stats", mixinStandardHelpOptions = true,
        description = "Statistiche lette dall'indice: frequenza dei valori (lunghezza delle posting list), dizionario.")
public class IndexStatsCommand implements Callable<Integer> {

    @Mixin
    public PathOptions paths;

    @Option(names = "--name", paramLabel = "<name>", defaultValue = "full",
            description = "Nome dell'indice (default: ${DEFAULT-VALUE}).")
    public String name;

    @Option(names = "--top", paramLabel = "<n>", defaultValue = "20",
            description = "Numero di valori più frequenti da esportare (default: ${DEFAULT-VALUE}).")
    public int top;

    @Override
    public Integer call() {
        return NotImplemented.report("index-stats", "F2");
    }
}
