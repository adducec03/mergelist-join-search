package it.mergelist;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;


import it.mergelist.importer.Parser;
import it.mergelist.models.TableColumn;

public class TestParcer {

    public static void main(String[] args) {

        String filePath = "/home/shiko/Documents/ing dati/HW5/mergelist-join-search/data/toy/tables.json";
        int maxLines = 3;
        Path file = Path.of(filePath);
        Parser parser = new Parser();

        try (BufferedReader reader = Files.newBufferedReader(file)) {

            String line = reader.readLine();

            if (line == null) {
                System.out.println("Dataset vuoto!");
                return;
            }

            System.out.println(line);

            List<TableColumn> columns = parser.parse(line);

            System.out.println("COLONNE ESTRATTE:");
            System.out.println("-------------------------");

            for (TableColumn column : columns) {

                System.out.println("\n" + column);
                System.out.println("ID: " + column.getId());
                System.out.println("TABLEID: " + column.getTableId());
                System.out.println("Valori distinti: "
                        + column.getValues().size());

                System.out.println(column.getValues());
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}