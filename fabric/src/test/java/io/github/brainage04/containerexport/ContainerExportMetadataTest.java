package io.github.brainage04.containerexport;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContainerExportMetadataTest {
    @Test
    void fabricLoaderBootsInClientModeForTests() {
        assertEquals(EnvType.CLIENT, FabricLoader.getInstance().getEnvironmentType());
    }

    @Test
    void fabricLoaderCanResolveModMetadata() {
        ModContainer mod = FabricLoader.getInstance()
                .getModContainer(ContainerExport.MOD_ID)
                .orElseThrow(() -> new AssertionError("Expected ContainerExport to be loaded for tests."));
        ModMetadata metadata = mod.getMetadata();

        assertAll(
                () -> assertEquals(ContainerExport.MOD_ID, metadata.getId()),
                () -> assertEquals(ContainerExport.MOD_NAME, metadata.getName()),
                () -> assertTrue(metadata.getLicense().contains("MIT")),
                () -> assertTrue(mod.findPath("fabric.mod.json").isPresent())
        );
    }
}
