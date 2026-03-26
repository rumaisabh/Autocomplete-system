package com.example.autocomplete;

import java.nio.file.Paths;

public class ImportRunner {
    public static void main(String[] args) throws Exception {
        TextImporter.importTxtFile(Paths.get("sample1.txt"));
        System.out.println("Import complete.");
    }
}