package it.mergelist.cli;

import java.nio.file.Path;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;

/** F5–F6: correctness and efficiency experiments E2, E3, E4 (PLAN.md §8). */
@Command(name = "bench", mixinStandardHelpOptions = true,
        description = "Esperimenti di correttezza ed efficienza: E2, E3, E4. Output in <results.dir>/<esperimento>.")
public class BenchCommand implements Callable<Integer> {

    public enum Experiment { E2, E3, E4 }

    @Mixin
    public PathOptions paths;

    @Option(names = "--experiment", required = true, paramLabel = "<exp>",
            description = "Esperimento: ${COMPLETION-CANDIDATES}.")
    public Experiment experiment;

    @Option(names = "--name", paramLabel = "<name>", defaultValue = "full",
            description = "Nome dell'indice (default: ${DEFAULT-VALUE}).")
    public String name;

    @Option(names = "--queries", paramLabel = "<file>",
            description = "CSV delle query (default: generate con il seme indicato).")
    public Path queries;

    @Option(names = "--k", paramLabel = "<k>", defaultValue = "10",
            description = "Numero di risultati (default: ${DEFAULT-VALUE}).")
    public int k;

    @Option(names = "--seed", paramLabel = "<seed>", defaultValue = "42",
            description = "Seme casuale (default: ${DEFAULT-VALUE}).")
    public long seed;

    @Option(names = "--warmup", paramLabel = "<n>", defaultValue = "5",
            description = "Esecuzioni di riscaldamento prima delle misure (default: ${DEFAULT-VALUE}).")
    public int warmup;

    @Override
    public Integer call() {
        return NotImplemented.report("bench " + experiment, experiment == Experiment.E2 ? "F5" : "F6");
    }
}
