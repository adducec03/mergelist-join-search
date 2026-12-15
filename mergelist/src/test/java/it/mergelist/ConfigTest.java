package it.mergelist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigTest {

    @TempDir
    Path tmp;

    private Path write(String content) throws IOException {
        Path file = tmp.resolve("config.properties");
        Files.writeString(file, content);
        return file;
    }

    @Test
    void readsBothPaths() throws IOException {
        Config config = Config.load(write("dataset.path=/dati/tables.json\nindex.dir=/dati/indici\n"));
        assertEquals(Path.of("/dati/tables.json"), config.datasetPath);
        assertEquals(Path.of("/dati/indici"), config.indexDir);
    }

    @Test
    void indexDirDefaultsToIndex() throws IOException {
        Config config = Config.load(write("dataset.path=/dati/tables.json\n"));
        assertEquals(Path.of("index"), config.indexDir);
    }

    @Test
    void missingFileIsAnError() {
        assertThrows(IllegalStateException.class, () -> Config.load(tmp.resolve("assente.properties")));
    }

    @Test
    void missingDatasetPathIsAnError() throws IOException {
        assertThrows(IllegalStateException.class, () -> Config.load(write("index.dir=index\n")));
    }
}
