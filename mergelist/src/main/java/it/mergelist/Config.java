package it.mergelist;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Paths of the machine, read from config.properties in the folder the program is launched from
 * (the repository root). The file is not versioned: copy config.example.properties and edit it.
 */
public class Config {

    public static final String FILE = "config.properties";

    /** The tables.json file of the dataset. */
    public final Path datasetPath;
    /** Folder of the Lucene indexes (default: index). */
    public final Path indexDir;

    private Config(Path datasetPath, Path indexDir) {
        this.datasetPath = datasetPath;
        this.indexDir = indexDir;
    }

    public static Config load() {
        return load(Path.of(FILE));
    }

    public static Config load(Path file) {
        if (!Files.exists(file)) {
            throw new IllegalStateException(file + " non trovato: copia config.example.properties in "
                    + FILE + " e imposta dataset.path (lancia il programma dalla radice del repository).");
        }
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String dataset = properties.getProperty("dataset.path", "").trim();
        if (dataset.isEmpty()) {
            throw new IllegalStateException("dataset.path non impostato in " + file);
        }
        String index = properties.getProperty("index.dir", "index").trim();
        return new Config(Path.of(dataset), Path.of(index));
    }
}
