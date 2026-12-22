package io.github.brainage04.containerexport.neoforge;

import io.github.brainage04.containerexport.ContainerExport;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = ContainerExport.MOD_ID, dist = Dist.CLIENT)
public final class ContainerExportNeoForge {
    public ContainerExportNeoForge(final IEventBus modBus) {
        modBus.addListener(ContainerExportNeoForge::registerKeys);
        NeoForge.EVENT_BUS.addListener(ContainerExportNeoForge::onClientTick);
    }

    private static void onClientTick(final ClientTickEvent.Post event) {
        ContainerExport.tick(Minecraft.getInstance());
    }

    private static void registerKeys(final RegisterKeyMappingsEvent event) {
        event.register(ContainerExport.EXPORT);
        event.register(ContainerExport.HOVERED);
        event.register(ContainerExport.AUTO);
    }
}
