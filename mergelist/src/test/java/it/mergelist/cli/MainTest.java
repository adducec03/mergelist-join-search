package it.mergelist.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.mergelist.Main;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;
import picocli.CommandLine.ParseResult;

class MainTest {

    private static final Set<String> SUBCOMMANDS = Set.of(
            "sample", "index", "stats", "index-stats", "search", "bench", "eval", "demo");

    /** Parses args and returns the CommandLine of the selected subcommand. */
    private static CommandLine parse(String... args) {
        ParseResult result = Main.commandLine().parseArgs(args);
        return result.subcommand().commandSpec().commandLine();
    }

    private static <T> T command(String... args) {
        return parse(args).getCommand();
    }

    /** Runs args with captured output; returns the exit code. */
    private static int execute(StringWriter out, StringWriter err, String... args) {
        CommandLine cmd = Main.commandLine();
        cmd.setOut(new PrintWriter(out));
        cmd.setErr(new PrintWriter(err));
        return cmd.execute(args);
    }

    @Test
    void registersAllSubcommandsOfThePlan() {
        assertEquals(SUBCOMMANDS, Main.commandLine().getSubcommands().keySet());
    }

    @Test
    void everySubcommandHasHelp() {
        for (String name : SUBCOMMANDS) {
            StringWriter out = new StringWriter();
            assertEquals(0, execute(out, new StringWriter(), name, "--help"), name);
            assertTrue(out.toString().contains("Usage: mergelist " + name), name);
        }
    }

    @Test
    void skeletonsReturnNotImplementedExitCode() {
        assertEquals(NotImplemented.EXIT_CODE, execute(new StringWriter(), new StringWriter(), "stats"));
    }

    @Test
    void searchDefaultsAndRequiredOptions() {
        SearchCommand search = command("search", "--table", "T1", "--column", "2");
        assertEquals("full", search.name);
        assertEquals("T1", search.table);
        assertEquals(2, search.column);
        assertEquals(10, search.k);
        assertEquals(Algorithm.MERGELIST, search.algorithm);

        int code = execute(new StringWriter(), new StringWriter(), "search", "--table", "T1");
        assertEquals(2, code, "missing --column must be a usage error");
    }

    @Test
    void enumOptionsAreCaseInsensitive() {
        SearchCommand search = command("search", "--table", "T1", "--column", "0", "--algorithm", "boolean");
        assertEquals(Algorithm.BOOLEAN, search.algorithm);
        BenchCommand bench = command("bench", "--experiment", "e3");
        assertEquals(BenchCommand.Experiment.E3, bench.experiment);
        EvalCommand eval = command("eval", "--experiment", "e5b");
        assertEquals(EvalCommand.Experiment.E5B, eval.experiment);
    }

    @Test
    void experimentDefaultsMatchThePlan() {
        BenchCommand bench = command("bench", "--experiment", "E2");
        assertEquals(42L, bench.seed);
        assertEquals(5, bench.warmup);
        assertEquals(10, bench.k);

        EvalCommand eval = command("eval", "--experiment", "E5B");
        assertEquals(500, eval.queries);
        assertEquals(0.5, eval.threshold);
        assertEquals(42L, eval.seed);
    }

    @Test
    void sampleDefaultPercentages() {
        SampleCommand sample = command("sample");
        assertEquals(List.of(10, 25, 50), sample.percents);
        SampleCommand custom = command("sample", "--percent", "5,100");
        assertEquals(List.of(5, 100), custom.percents);
    }

    @Test
    void chartsCanBeDisabled() {
        StatsCommand withCharts = command("stats");
        assertTrue(withCharts.charts);
        StatsCommand noCharts = command("stats", "--no-charts");
        assertFalse(noCharts.charts);
    }

    @Test
    void pathOverridesAreOptional() {
        IndexCommand index = command("index");
        assertNull(index.paths.dataset);
        assertNull(index.paths.indexDir);
        assertNull(index.input);

        IndexCommand custom = command("index", "--name", "toy", "--input", "data/toy/tables.json",
                "--index-dir", "/tmp/idx", "--limit", "100");
        assertEquals("toy", custom.name);
        assertEquals(Path.of("data/toy/tables.json"), custom.input);
        assertEquals(Path.of("/tmp/idx"), custom.paths.indexDir);
        assertEquals(100, custom.limit);
    }
}
