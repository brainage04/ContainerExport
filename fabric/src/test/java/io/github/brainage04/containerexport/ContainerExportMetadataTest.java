package io.github.brainage04.containerexport;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import org.junit.jupiter.api.Test;

class ContainerExportMetadataTest {
    @Test
    void fabricLoaderBootsInClientModeForTests() {
        assertEquals(EnvType.CLIENT, FabricLoader.getInstance().getEnvironmentType());
    }

    @Test
    void fabricLoaderCanResolveModMetadata() {
        final ModContainer mod =
                FabricLoader.getInstance()
                        .getModContainer(ContainerExport.MOD_ID)
                        .orElseThrow(
                                () ->
                                        new AssertionError(
                                                "Expected ContainerExport to be loaded for tests."));
        final ModMetadata metadata = mod.getMetadata();

        assertAll(
                () -> assertEquals(ContainerExport.MOD_ID, metadata.getId()),
                () -> assertEquals(ContainerExport.MOD_NAME, metadata.getName()),
                () -> assertTrue(metadata.getLicense().contains("MIT")),
                () -> assertTrue(mod.findPath("fabric.mod.json").isPresent()));
    }
}
