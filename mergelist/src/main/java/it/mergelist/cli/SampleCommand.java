package it.mergelist.cli;

import java.util.List;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;

/** F0: writes the first N% of the tables of the dataset to sample.dir (PLAN.md §9). */
@Command(name = "sample", mixinStandardHelpOptions = true,
        description = "Estrae i sottoinsiemi del dataset (prime N%% tabelle) in sample.dir.")
public class SampleCommand implements Callable<Integer> {

    @Mixin
    public PathOptions paths;

    @Option(names = "--percent", split = ",", paramLabel = "<p>",
            description = "Percentuali da estrarre (default: ${DEFAULT-VALUE}).", defaultValue = "10,25,50")
    public List<Integer> percents;

    @Override
    public Integer call() {
        return NotImplemented.report("sample", "F0");
    }
}
