package it.mergelist.cli;

import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;

/** F2: statistics read from the dataset (SPEC.md §7.1), written to <results.dir>/stats. */
@Command(name = "stats", mixinStandardHelpOptions = true,
        description = "Statistiche lette dal dataset (tabelle, righe, colonne, nulli, valori distinti, tipi di colonna).")
public class StatsCommand implements Callable<Integer> {

    @Mixin
    public PathOptions paths;

    @Option(names = "--limit", paramLabel = "<n>",
            description = "Analizza solo le prime n tabelle (prove rapide).")
    public Integer limit;

    @Option(names = "--charts", negatable = true, defaultValue = "true", fallbackValue = "true",
            description = "Genera anche i grafici PNG in <results.dir>/figures; --no-charts per saltarli (default: ${DEFAULT-VALUE}).")
    public boolean charts;

    @Override
    public Integer call() {
        return NotImplemented.report("stats", "F2");
    }
}
