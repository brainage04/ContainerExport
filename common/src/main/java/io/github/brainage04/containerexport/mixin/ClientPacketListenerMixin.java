package io.github.brainage04.containerexport.mixin;

import io.github.brainage04.containerexport.ContainerExport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void handleContainerContent$exportSnapshot(
            final ClientboundContainerSetContentPacket packet, final CallbackInfo ci) {
        ContainerExport.contentsReceived(
                Minecraft.getInstance(), packet.containerId(), packet.items().size());
    }
}
