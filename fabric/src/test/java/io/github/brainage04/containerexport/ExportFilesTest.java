package io.github.brainage04.containerexport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExportFilesTest {
    @TempDir Path directory;

    @Test
    void sanitizesTitlesWithoutPathTraversal() {
        assertEquals("Shop-Kits", ExportFiles.sanitizeTitle("§a../Shop / Kits.."));
        assertEquals("untitled", ExportFiles.sanitizeTitle("../"));
        assertEquals("untitled", ExportFiles.sanitizeTitle("§l§k"));
        assertEquals("a-b", ExportFiles.sanitizeTitle("a  b"));
        assertEquals("A_b.C-9", ExportFiles.sanitizeTitle("A_b.C-9"));
        assertEquals(80, ExportFiles.sanitizeTitle("x".repeat(100)).length());
    }

    @Test
    void createsDistinctJsonExportsAndAppendsSessionLines() throws Exception {
        final ExportFiles files = new ExportFiles();
        final JsonObject data = new JsonObject();
        data.addProperty("name", "A < B");
        data.add("menuType", com.google.gson.JsonNull.INSTANCE);
        final Path first = files.container(this.directory, "Shop", data);
        final Path second = files.container(this.directory, "Shop", data);
        assertNotEquals(first, second);
        assertTrue(Files.readString(first).contains("A < B"));
        assertTrue(
                com.google.gson.JsonParser.parseString(Files.readString(first))
                        .getAsJsonObject()
                        .get("menuType")
                        .isJsonNull());
        final Path session = files.hovered(this.directory, data);
        assertEquals(session, files.hovered(this.directory, data));
        assertEquals(2, Files.readAllLines(session).size());
        assertTrue(
                com.google.gson.JsonParser.parseString(Files.readAllLines(session).getFirst())
                        .getAsJsonObject()
                        .get("menuType")
                        .isJsonNull());
        files.endSession();
        assertNotEquals(session, files.hovered(this.directory, data));
    }

    @Test
    void recreatesDeletedHoveredSessionAtTheSamePath() throws Exception {
        final ExportFiles files = new ExportFiles();
        final JsonObject data = new JsonObject();
        data.addProperty("name", "A");
        final Path session = files.hovered(this.directory, data);
        Files.delete(session);
        final Path recreated = files.hovered(this.directory, data);
        assertEquals(session, recreated);
        assertTrue(Files.exists(recreated));
        assertEquals(1, Files.readAllLines(recreated).size());
    }

    @Test
    void keepsHoveredSessionsInsideTheRequestedDirectory() throws Exception {
        final ExportFiles files = new ExportFiles();
        final Path firstDirectory = this.directory.resolve("first");
        final Path secondDirectory = this.directory.resolve("second");
        final JsonObject data = new JsonObject();
        data.addProperty("name", "A");
        final Path first = files.hovered(firstDirectory, data);
        final Path second = files.hovered(secondDirectory, data);
        assertTrue(first.startsWith(firstDirectory));
        assertTrue(second.startsWith(secondDirectory));
        assertNotEquals(first, second);
        assertEquals(1, Files.readAllLines(first).size());
        assertEquals(1, Files.readAllLines(second).size());
        assertEquals(second, files.hovered(secondDirectory, data));
        assertEquals(2, Files.readAllLines(second).size());
        assertEquals(1, Files.readAllLines(first).size());
    }

    @Test
    void reportsFilesystemFailureInsteadOfPretendingToExport() throws Exception {
        final Path blocked = this.directory.resolve("blocked");
        Files.writeString(blocked, "not a directory");
        assertThrows(
                java.io.IOException.class,
                () -> new ExportFiles().container(blocked, "Shop", new JsonObject()));
    }
}
