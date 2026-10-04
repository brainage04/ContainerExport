package io.github.brainage04.containerexport;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public final class ExportFiles {
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().serializeNulls().disableHtmlEscaping().create();
    private static final Gson COMPACT = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private Path sessionFile;

    public Path container(Path directory, String title, JsonObject data) throws IOException {
        Files.createDirectories(directory);
        return create(directory, FILE_TIME.format(LocalDateTime.now()) + "-" + sanitizeTitle(title),
                ".json", PRETTY.toJson(data) + "\n");
    }

    public Path hovered(Path directory, JsonObject data) throws IOException {
        Files.createDirectories(directory);
        String line = COMPACT.toJson(data) + "\n";
        if (sessionFile == null) {
            sessionFile = create(directory, FILE_TIME.format(LocalDateTime.now()) + "-hovered-session",
                    ".jsonl", line);
        } else {
            Files.writeString(sessionFile, line, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        }
        return sessionFile;
    }

    public void endSession() {
        sessionFile = null;
    }

    public static String sanitizeTitle(String title) {
        String safe = title.replaceAll("§[0-9A-FK-ORa-fk-or]", "")
                .replaceAll("[^A-Za-z0-9._-]+", "-")
                .replaceAll("^[.-]+|[.-]+$", "");
        if (safe.isEmpty()) return "untitled";
        return safe.substring(0, Math.min(80, safe.length()));
    }

    private Path create(Path directory, String base, String extension, String content) throws IOException {
        for (int suffix = 0; ; suffix++) {
            Path file = directory.resolve(base + (suffix == 0 ? "" : "-" + suffix) + extension);
            try {
                Files.writeString(file, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                return file;
            } catch (FileAlreadyExistsException collision) {
                // Several pages can be exported within the same second; never overwrite one.
            }
        }
    }
}
