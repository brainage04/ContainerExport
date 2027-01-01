package io.github.brainage04.containerexport.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.brainage04.containerexport.ContainerExport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void onButton$button(
            final long window,
            final MouseButtonInfo button,
            final int action,
            final CallbackInfo ci) {
        if (window == Minecraft.getInstance().getWindow().handle()
                && ContainerExport.handleInput(
                        InputConstants.Type.MOUSE.getOrCreate(button.button()), action)) {
            ci.cancel();
        }
    }
}
