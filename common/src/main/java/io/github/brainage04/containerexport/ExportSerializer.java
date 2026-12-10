package io.github.brainage04.containerexport;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import io.github.brainage04.containerexport.mixin.ContainerScreenAccessMixin;
import io.github.brainage04.containerexport.mixin.MenuTypeAccessMixin;
import java.time.OffsetDateTime;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class ExportSerializer {
    private final Minecraft client;
    private final AbstractContainerScreen<?> screen;
    private final RegistryOps<JsonElement> ops;

    public ExportSerializer(final Minecraft client, final AbstractContainerScreen<?> screen) {
        this.client = client;
        this.screen = screen;
        if (client.getConnection() == null || client.player == null) {
            throw new IllegalStateException("No connected client player");
        }
        this.ops =
                client.getConnection()
                        .registryAccess()
                        .createSerializationContext(JsonOps.INSTANCE);
    }

    public JsonObject container() {
        final JsonObject result = this.metadata("container");
        final JsonArray slots = new JsonArray();
        for (int i = 0; i < this.screen.getMenu().slots.size(); i++) {
            slots.add(this.slot(i, this.screen.getMenu().slots.get(i)));
        }
        result.add("slots", slots);
        return result;
    }

    public JsonObject hovered(final Slot slot) {
        final JsonObject result = this.metadata("hovered_item");
        result.add("slot", this.slot(this.screen.getMenu().slots.indexOf(slot), slot));
        return result;
    }

    private JsonObject metadata(final String kind) {
        final AbstractContainerMenu menu = this.screen.getMenu();
        final JsonObject result = new JsonObject();
        result.addProperty("schemaVersion", 1);
        result.addProperty("kind", kind);
        result.addProperty("timestamp", OffsetDateTime.now().toString());
        result.addProperty(
                "serverAddress",
                this.client.getCurrentServer() == null
                        ? "singleplayer"
                        : this.client.getCurrentServer().ip);
        result.add("title", this.text(this.screen.getTitle()));
        // Locally constructed menus can legitimately have no registered MenuType.
        final var type = ((MenuTypeAccessMixin) menu).containerexport$type();
        final var typeId = type == null ? null : BuiltInRegistries.MENU.getKey(type);
        result.addProperty("menuType", typeId == null ? null : typeId.toString());
        result.addProperty("menuClass", menu.getClass().getName());
        result.addProperty("size", menu.slots.size());
        int playerSlots = 0;
        for (Slot slot : menu.slots) {
            if (slot.container == this.client.player.getInventory()) {
                playerSlots++;
            }
        }
        result.addProperty("containerSize", menu.slots.size() - playerSlots);
        result.addProperty("playerInventorySize", playerSlots);
        result.add(
                "rows",
                menu instanceof ChestMenu chest
                        ? new com.google.gson.JsonPrimitive(chest.getRowCount())
                        : JsonNull.INSTANCE);
        return result;
    }

    private JsonObject slot(final int index, final Slot slot) {
        final JsonObject result = new JsonObject();
        result.addProperty("index", index);
        result.addProperty("inventoryIndex", slot.getContainerSlot());
        result.addProperty(
                "inventory",
                slot.container == this.client.player.getInventory() ? "player" : "container");
        result.addProperty("x", slot.x);
        result.addProperty("y", slot.y);
        result.addProperty("active", slot.isActive());
        final ItemStack stack = slot.getItem();
        result.addProperty("empty", stack.isEmpty());
        result.add(
                "itemId",
                stack.isEmpty()
                        ? JsonNull.INSTANCE
                        : new com.google.gson.JsonPrimitive(
                                BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
        result.addProperty("count", stack.isEmpty() ? 0 : stack.getCount());
        result.add("stack", this.encode(ItemStack.OPTIONAL_CODEC, stack));
        result.add(
                "componentPatch",
                this.encode(DataComponentPatch.CODEC, stack.getComponentsPatch()));
        result.add("components", this.encode(DataComponentMap.CODEC, stack.getComponents()));
        result.add(
                "displayName",
                stack.isEmpty() ? JsonNull.INSTANCE : this.text(stack.getStyledHoverName()));
        final JsonObject tooltips = new JsonObject();
        tooltips.add("normal", stack.isEmpty() ? new JsonArray() : this.tooltip(stack, false));
        tooltips.add("advanced", stack.isEmpty() ? new JsonArray() : this.tooltip(stack, true));
        result.add("tooltips", tooltips);
        return result;
    }

    private JsonArray tooltip(final ItemStack stack, final boolean advanced) {
        final boolean previous = this.client.options.advancedItemTooltips;
        try {
            this.client.options.advancedItemTooltips = advanced;
            final List<Component> lines =
                    ((ContainerScreenAccessMixin) this.screen).containerexport$tooltip(stack);
            final JsonArray result = new JsonArray();
            for (Component line : lines) {
                result.add(this.text(line));
            }
            return result;
        } finally {
            this.client.options.advancedItemTooltips = previous;
        }
    }

    private JsonObject text(final Component component) {
        final JsonObject result = new JsonObject();
        result.addProperty("plain", component.getString());
        result.add("json", this.encode(ComponentSerialization.CODEC, component));
        return result;
    }

    private <T> JsonElement encode(final Codec<T> codec, final T value) {
        return codec.encodeStart(this.ops, value).getOrThrow();
    }
}
