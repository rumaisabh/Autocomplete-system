package com.example.autocomplete;

import java.io.IOException;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.regex.Pattern;

public class TextImporter {

    // Simple sentence splitter for MVP
    private static final Pattern SENTENCE_SPLIT = Pattern.compile("[.!?]+");
    // Remove punctuation at the start/end of tokens (keeps apostrophes inside words)
    private static final Pattern EDGE_PUNCT = Pattern.compile("^[^a-zA-Z0-9']+|[^a-zA-Z0-9']+$");

    public static void importTxtFile(Path file) throws IOException {
        String content = Files.readString(file);

        try (Connection conn = DatabaseConnection.connect()) {
            if (conn == null) throw new SQLException("DB connection is null. Check DatabaseConnection.java credentials.");

            conn.setAutoCommit(false);

            PreparedStatement upsertWord = conn.prepareStatement(
                    "INSERT INTO word (word_text, total_count, start_count, end_count) " +
                    "VALUES (?, ?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE " +
                    "total_count = total_count + VALUES(total_count), " +
                    "start_count = start_count + VALUES(start_count), " +
                    "end_count = end_count + VALUES(end_count)"
            );

            PreparedStatement selectWordId = conn.prepareStatement(
                    "SELECT id FROM word WHERE word_text = ?"
            );

            PreparedStatement upsertFollow = conn.prepareStatement(
                    "INSERT INTO word_follows (word_id, next_word_id, follow_count) " +
                    "VALUES (?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE follow_count = follow_count + VALUES(follow_count)"
            );

            int wordCount = 0;

            String[] sentences = SENTENCE_SPLIT.split(content);
            for (String rawSentence : sentences) {
                List<String> tokens = tokenize(rawSentence);
                if (tokens.isEmpty()) continue;

                String first = tokens.get(0);
                String last = tokens.get(tokens.size() - 1);

                // Upsert words + counts
                for (String w : tokens) {
                    int startInc = w.equals(first) ? 1 : 0;
                    int endInc = w.equals(last) ? 1 : 0;

                    upsertWord.setString(1, w);
                    upsertWord.setInt(2, 1);        // total_count +1
                    upsertWord.setInt(3, startInc); // start_count +1 if first
                    upsertWord.setInt(4, endInc);   // end_count +1 if last
                    upsertWord.addBatch();
                    wordCount++;
                }
                upsertWord.executeBatch();

                // Upsert bigrams (word -> next_word)
                for (int i = 0; i < tokens.size() - 1; i++) {
                    int w1 = getWordId(selectWordId, tokens.get(i));
                    int w2 = getWordId(selectWordId, tokens.get(i + 1));

                    upsertFollow.setInt(1, w1);
                    upsertFollow.setInt(2, w2);
                    upsertFollow.setInt(3, 1);
                    upsertFollow.addBatch();
                }
                upsertFollow.executeBatch();
            }

            // Record imported file metadata
            try (PreparedStatement insertImported = conn.prepareStatement(
                    "INSERT INTO imported_file (file_path, file_name, word_count) VALUES (?, ?, ?)"
            )) {
                insertImported.setString(1, file.toString());
                insertImported.setString(2, file.getFileName().toString());
                insertImported.setInt(3, wordCount);
                insertImported.executeUpdate();
            }

            conn.commit();
            conn.setAutoCommit(true);

            System.out.println("Imported: " + file.getFileName() + " | words=" + wordCount);

        } catch (SQLException e) {
            e.printStackTrace();
            throw new RuntimeException("Import failed for: " + file, e);
        }
    }

    public static void importTxtFolder(String folderPath) throws IOException {
        Path dir = Paths.get(folderPath);
        if (!Files.isDirectory(dir)) throw new IllegalArgumentException("Not a folder: " + folderPath);

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.txt")) {
            for (Path file : stream) {
                importTxtFile(file);
            }
        }
    }

    private static List<String> tokenize(String sentence) {
        String[] raw = sentence.split("\\s+");
        List<String> out = new ArrayList<>();

        for (String t : raw) {
            String cleaned = EDGE_PUNCT.matcher(t.trim().toLowerCase()).replaceAll("");
            if (!cleaned.isBlank()) out.add(cleaned);
        }
        return out;
    }

    private static int getWordId(PreparedStatement selectWordId, String word) throws SQLException {
        selectWordId.setString(1, word);
        try (ResultSet rs = selectWordId.executeQuery()) {
            if (rs.next()) return rs.getInt("id");
        }
        throw new SQLException("Word not found after upsert: " + word);
    }
}