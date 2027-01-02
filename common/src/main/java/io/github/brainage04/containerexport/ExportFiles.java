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
    private static final int MAX_FILE_NAME_LENGTH = 80;
    private static final Gson PRETTY =
            new GsonBuilder().setPrettyPrinting().serializeNulls().disableHtmlEscaping().create();
    private static final Gson COMPACT =
            new GsonBuilder().serializeNulls().disableHtmlEscaping().create();
    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private Path sessionFile;

    public Path container(final Path directory, final String title, final JsonObject data)
            throws IOException {
        Files.createDirectories(directory);
        return this.create(
                directory,
                FILE_TIME.format(LocalDateTime.now()) + "-" + sanitizeTitle(title),
                ".json",
                PRETTY.toJson(data) + "\n");
    }

    public Path hovered(final Path directory, final JsonObject data) throws IOException {
        Files.createDirectories(directory);
        final String line = COMPACT.toJson(data) + "\n";
        if (this.sessionFile == null || !directory.equals(this.sessionFile.getParent())) {
            this.sessionFile =
                    this.create(
                            directory,
                            FILE_TIME.format(LocalDateTime.now()) + "-hovered-session",
                            ".jsonl",
                            line);
        } else {
            Files.writeString(
                    this.sessionFile,
                    line,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        }
        return this.sessionFile;
    }

    public void endSession() {
        this.sessionFile = null;
    }

    public static String sanitizeTitle(final String title) {
        final String safe =
                title.replaceAll("§[0-9A-FK-ORa-fk-or]", "")
                        .replaceAll("[^A-Za-z0-9._-]+", "-")
                        .replaceAll("^[.-]+|[.-]+$", "");
        if (safe.isEmpty()) {
            return "untitled";
        }
        return safe.substring(0, Math.min(MAX_FILE_NAME_LENGTH, safe.length()));
    }

    private Path create(
            final Path directory, final String base, final String extension, final String content)
            throws IOException {
        for (int suffix = 0; ; suffix++) {
            final Path file =
                    directory.resolve(base + (suffix == 0 ? "" : "-" + suffix) + extension);
            try {
                Files.writeString(
                        file, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                return file;
            } catch (FileAlreadyExistsException collision) {
                // Several pages can be exported within the same second; never overwrite one.
            }
        }
    }
}
