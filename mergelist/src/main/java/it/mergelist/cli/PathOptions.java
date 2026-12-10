package it.mergelist.cli;

import java.nio.file.Path;
import picocli.CommandLine.Option;

/**
 * Command-line overrides of the configured paths (PLAN.md §2 "Configurazione").
 * A null field means "not given": the value then comes from the environment,
 * config.local.properties or the default, as resolved by AppConfig.
 */
public class PathOptions {

    @Option(names = "--dataset", paramLabel = "<file>",
            description = "Sovrascrive dataset.path (file tables.json).")
    public Path dataset;

    @Option(names = "--index-dir", paramLabel = "<dir>",
            description = "Sovrascrive index.dir (cartella degli indici Lucene).")
    public Path indexDir;

    @Option(names = "--sample-dir", paramLabel = "<dir>",
            description = "Sovrascrive sample.dir (sottoinsiemi del dataset).")
    public Path sampleDir;

    @Option(names = "--results-dir", paramLabel = "<dir>",
            description = "Sovrascrive results.dir (CSV e grafici).")
    public Path resultsDir;
}
