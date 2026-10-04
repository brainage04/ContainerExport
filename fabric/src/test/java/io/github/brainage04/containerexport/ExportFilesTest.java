package io.github.brainage04.containerexport;

import static org.junit.jupiter.api.Assertions.*;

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
        assertEquals(80, ExportFiles.sanitizeTitle("x".repeat(100)).length());
    }

    @Test
    void createsDistinctJsonExportsAndAppendsSessionLines() throws Exception {
        ExportFiles files = new ExportFiles();
        JsonObject data = new JsonObject();
        data.addProperty("name", "A < B");
        data.add("menuType", com.google.gson.JsonNull.INSTANCE);
        Path first = files.container(directory, "Shop", data);
        Path second = files.container(directory, "Shop", data);
        assertNotEquals(first, second);
        assertTrue(Files.readString(first).contains("A < B"));
        assertTrue(com.google.gson.JsonParser.parseString(Files.readString(first))
                .getAsJsonObject().get("menuType").isJsonNull());
        Path session = files.hovered(directory, data);
        assertEquals(session, files.hovered(directory, data));
        assertEquals(2, Files.readAllLines(session).size());
        assertTrue(com.google.gson.JsonParser.parseString(Files.readAllLines(session).getFirst())
                .getAsJsonObject().get("menuType").isJsonNull());
        files.endSession();
        assertNotEquals(session, files.hovered(directory, data));
    }

    @Test
    void reportsFilesystemFailureInsteadOfPretendingToExport() throws Exception {
        Path blocked = directory.resolve("blocked");
        Files.writeString(blocked, "not a directory");
        assertThrows(java.io.IOException.class,
                () -> new ExportFiles().container(blocked, "Shop", new JsonObject()));
    }
}
