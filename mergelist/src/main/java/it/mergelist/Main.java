package it.mergelist;

import it.mergelist.cli.BenchCommand;
import it.mergelist.cli.DemoCommand;
import it.mergelist.cli.EvalCommand;
import it.mergelist.cli.IndexCommand;
import it.mergelist.cli.IndexStatsCommand;
import it.mergelist.cli.SampleCommand;
import it.mergelist.cli.SearchCommand;
import it.mergelist.cli.StatsCommand;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Spec;

/**
 * Entry point: dispatches to the subcommands listed in PLAN.md §9.
 * Without a subcommand it prints the usage.
 */
@Command(
        name = "mergelist",
        mixinStandardHelpOptions = true,
        version = "mergelist 1.0-SNAPSHOT",
        description = "Joinable Table Search con MergeList (Apache Lucene) sul dataset \"tables\".",
        subcommands = {
                SampleCommand.class,
                IndexCommand.class,
                StatsCommand.class,
                IndexStatsCommand.class,
                SearchCommand.class,
                BenchCommand.class,
                EvalCommand.class,
                DemoCommand.class
        })
public class Main implements Runnable {

    @Spec
    CommandSpec spec;

    @Override
    public void run() {
        spec.commandLine().usage(System.out);
    }

    public static CommandLine commandLine() {
        // Enum options accept any case: --experiment e2, --algorithm boolean, ...
        return new CommandLine(new Main()).setCaseInsensitiveEnumValuesAllowed(true);
    }

    public static void main(String[] args) {
        System.exit(commandLine().execute(args));
    }
}
