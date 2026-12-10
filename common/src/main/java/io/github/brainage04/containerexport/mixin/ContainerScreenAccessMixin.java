package io.github.brainage04.containerexport.mixin;

import java.util.List;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessMixin {
    @Accessor("hoveredSlot")
    Slot containerexport$hoveredSlot();

    @Invoker("getTooltipFromContainerItem")
    List<Component> containerexport$tooltip(ItemStack stack);
}
