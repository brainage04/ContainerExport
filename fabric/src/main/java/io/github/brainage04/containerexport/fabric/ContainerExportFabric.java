package io.github.brainage04.containerexport.fabric;

import io.github.brainage04.containerexport.ContainerExport;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

public final class ContainerExportFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ContainerExport.KEYS.forEach(KeyMappingHelper::registerKeyMapping);
    }
}
