package it.mergelist.cli;

import java.nio.file.Path;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;

/** F7: effectiveness experiments E5a (manual judgments) and E5b (header similarity), PLAN.md §8. */
@Command(name = "eval", mixinStandardHelpOptions = true,
        description = "Esperimenti di efficacia: E5a (giudizi manuali) ed E5b (header simili). Output in <results.dir>/<esperimento>.")
public class EvalCommand implements Callable<Integer> {

    public enum Experiment { E5A, E5B }

    @Mixin
    public PathOptions paths;

    @Option(names = "--experiment", required = true, paramLabel = "<exp>",
            description = "Esperimento: ${COMPLETION-CANDIDATES}.")
    public Experiment experiment;

    @Option(names = "--name", paramLabel = "<name>", defaultValue = "full",
            description = "Nome dell'indice (default: ${DEFAULT-VALUE}).")
    public String name;

    @Option(names = "--judgments", paramLabel = "<file>",
            description = "E5a: CSV dei giudizi dei 3 membri (default: <results.dir>/e5a/judgments.csv).")
    public Path judgments;

    @Option(names = "--queries", paramLabel = "<n>", defaultValue = "500",
            description = "E5b: numero di query casuali (default: ${DEFAULT-VALUE}).")
    public int queries;

    @Option(names = "--threshold", paramLabel = "<t>", defaultValue = "0.5",
            description = "E5b: soglia di Jaccard sui token degli header (default: ${DEFAULT-VALUE}).")
    public double threshold;

    @Option(names = "--k", paramLabel = "<k>", defaultValue = "10",
            description = "Numero di risultati (default: ${DEFAULT-VALUE}).")
    public int k;

    @Option(names = "--seed", paramLabel = "<seed>", defaultValue = "42",
            description = "Seme casuale (default: ${DEFAULT-VALUE}).")
    public long seed;

    @Override
    public Integer call() {
        return NotImplemented.report("eval " + experiment, "F7");
    }
}
