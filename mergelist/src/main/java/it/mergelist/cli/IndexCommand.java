package it.mergelist.cli;

import java.nio.file.Path;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;

/** F3: builds the Lucene index <index.dir>/<name>, one document per column (PLAN.md §5). */
@Command(name = "index", mixinStandardHelpOptions = true,
        description = "Costruisce l'indice Lucene <index.dir>/<name> (un documento per colonna).")
public class IndexCommand implements Callable<Integer> {

    @Mixin
    public PathOptions paths;

    @Option(names = "--name", paramLabel = "<name>", defaultValue = "full",
            description = "Nome dell'indice: full, p10, p25, p50, toy (default: ${DEFAULT-VALUE}).")
    public String name;

    @Option(names = "--input", paramLabel = "<file>",
            description = "File JSON Lines da indicizzare (default: dataset.path); es. un sottoinsieme o data/toy.")
    public Path input;

    @Option(names = "--limit", paramLabel = "<n>",
            description = "Indicizza solo le prime n tabelle (prove rapide).")
    public Integer limit;

    @Override
    public Integer call() {
        return NotImplemented.report("index", "F3");
    }
}
