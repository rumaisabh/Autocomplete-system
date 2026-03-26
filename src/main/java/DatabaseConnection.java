package com.example.autocomplete;

import java.sql.Connection;
import java.sql.DriverManager;

public class DatabaseConnection {

private static final String URL =
    System.getenv().getOrDefault("DB_URL", "jdbc:mysql://localhost:3306/sentence_builder");
private static final String USER =
    System.getenv().getOrDefault("DB_USER", "root");
private static final String PASSWORD =
    System.getenv().getOrDefault("DB_PASSWORD", "");

    public static Connection connect() {
        try {
            return DriverManager.getConnection(URL, USER, PASSWORD);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
}
