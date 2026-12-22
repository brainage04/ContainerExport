package io.github.brainage04.containerexport.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.brainage04.containerexport.ContainerExport;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void keyPress$key(
            final long window, final int action, final KeyEvent event, final CallbackInfo ci) {
        if (window == Minecraft.getInstance().getWindow().handle()
                && ContainerExport.handleInput(InputConstants.getKey(event), action)) {
            ci.cancel();
        }
    }
}
