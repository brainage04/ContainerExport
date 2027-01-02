package io.github.brainage04.containerexport.forge;

import io.github.brainage04.containerexport.ContainerExport;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(ContainerExport.MOD_ID)
public final class ContainerExportForge {
    public ContainerExportForge() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            RegisterKeyMappingsEvent.BUS.addListener(ContainerExportForge::registerKeys);
        }
    }

    private static void registerKeys(final RegisterKeyMappingsEvent event) {
        ContainerExport.KEYS.forEach(event::register);
    }
}
