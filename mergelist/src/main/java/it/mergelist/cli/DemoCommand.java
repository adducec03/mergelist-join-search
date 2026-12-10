package it.mergelist.cli;

import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;

/** F8: interactive demo loop, table + column -> top-k with overlap, header, page and time (SPEC.md RF10). */
@Command(name = "demo", mixinStandardHelpOptions = true,
        description = "Demo interattiva: tabella + colonna -> top-k con overlap, header, pagina Wikipedia e tempo.")
public class DemoCommand implements Callable<Integer> {

    @Mixin
    public PathOptions paths;

    @Option(names = "--name", paramLabel = "<name>", defaultValue = "full",
            description = "Nome dell'indice (default: ${DEFAULT-VALUE}).")
    public String name;

    @Option(names = "--k", paramLabel = "<k>", defaultValue = "10",
            description = "Numero di risultati (default: ${DEFAULT-VALUE}).")
    public int k;

    @Override
    public Integer call() {
        return NotImplemented.report("demo", "F8");
    }
}
