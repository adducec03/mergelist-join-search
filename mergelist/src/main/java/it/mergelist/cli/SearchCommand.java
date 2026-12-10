package it.mergelist.cli;

import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;

/** F4: top-k joinable columns for a column of the dataset (SPEC.md RF5). */
@Command(name = "search", mixinStandardHelpOptions = true,
        description = "Top-k colonne con overlap maggiore rispetto a una colonna del dataset (tabella esclusa).")
public class SearchCommand implements Callable<Integer> {

    @Mixin
    public PathOptions paths;

    @Option(names = "--name", paramLabel = "<name>", defaultValue = "full",
            description = "Nome dell'indice (default: ${DEFAULT-VALUE}).")
    public String name;

    @Option(names = "--table", required = true, paramLabel = "<id>",
            description = "Id della tabella query (campo id del dataset).")
    public String table;

    @Option(names = "--column", required = true, paramLabel = "<n>",
            description = "Indice della colonna query (da 0).")
    public int column;

    @Option(names = "--k", paramLabel = "<k>", defaultValue = "10",
            description = "Numero di risultati (default: ${DEFAULT-VALUE}).")
    public int k;

    @Option(names = "--algorithm", paramLabel = "<alg>", defaultValue = "MERGELIST",
            description = "Implementazione: ${COMPLETION-CANDIDATES} (default: ${DEFAULT-VALUE}).")
    public Algorithm algorithm;

    @Override
    public Integer call() {
        return NotImplemented.report("search", "F4");
    }
}
