package io.github.brainage04.containerexport.mixin;

import io.github.brainage04.containerexport.ContainerExport;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void containerexport$tick(CallbackInfo ci) {
        ContainerExport.tick((Minecraft) (Object) this);
    }
}
