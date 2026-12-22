package io.github.brainage04.containerexport.fabric;

import io.github.brainage04.containerexport.ContainerExport;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

public final class ContainerExportFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyMappingHelper.registerKeyMapping(ContainerExport.EXPORT);
        KeyMappingHelper.registerKeyMapping(ContainerExport.HOVERED);
        KeyMappingHelper.registerKeyMapping(ContainerExport.AUTO);
        ClientTickEvents.END_CLIENT_TICK.register(ContainerExport::tick);
    }
}
