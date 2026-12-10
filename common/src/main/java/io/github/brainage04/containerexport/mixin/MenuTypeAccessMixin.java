package io.github.brainage04.containerexport.mixin;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerMenu.class)
public interface MenuTypeAccessMixin {
    @Accessor("menuType")
    MenuType<?> containerexport$type();
}
