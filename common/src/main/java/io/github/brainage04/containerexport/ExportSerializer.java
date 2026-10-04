package io.github.brainage04.containerexport;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import io.github.brainage04.containerexport.mixin.ContainerScreenAccess;
import io.github.brainage04.containerexport.mixin.MenuTypeAccess;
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

/** Captures on the client thread, using the same tooltip path as the open screen. */
public final class ExportSerializer {
    private final Minecraft client;
    private final AbstractContainerScreen<?> screen;
    private final RegistryOps<JsonElement> ops;

    public ExportSerializer(Minecraft client, AbstractContainerScreen<?> screen) {
        this.client = client;
        this.screen = screen;
        if (client.getConnection() == null || client.player == null) {
            throw new IllegalStateException("No connected client player");
        }
        ops = client.getConnection().registryAccess().createSerializationContext(JsonOps.INSTANCE);
    }

    public JsonObject container() {
        JsonObject result = metadata("container");
        JsonArray slots = new JsonArray();
        for (int i = 0; i < screen.getMenu().slots.size(); i++) {
            slots.add(slot(i, screen.getMenu().slots.get(i)));
        }
        result.add("slots", slots);
        return result;
    }

    public JsonObject hovered(Slot slot) {
        JsonObject result = metadata("hovered_item");
        result.add("slot", slot(screen.getMenu().slots.indexOf(slot), slot));
        return result;
    }

    private JsonObject metadata(String kind) {
        AbstractContainerMenu menu = screen.getMenu();
        JsonObject result = new JsonObject();
        result.addProperty("schemaVersion", 1);
        result.addProperty("kind", kind);
        result.addProperty("timestamp", OffsetDateTime.now().toString());
        result.addProperty("serverAddress", client.getCurrentServer() == null
                ? "singleplayer" : client.getCurrentServer().ip);
        result.add("title", text(screen.getTitle()));
        // Locally constructed menus can legitimately have no registered MenuType.
        var type = ((MenuTypeAccess) menu).containerexport$type();
        var typeId = type == null ? null : BuiltInRegistries.MENU.getKey(type);
        result.addProperty("menuType", typeId == null ? null : typeId.toString());
        result.addProperty("menuClass", menu.getClass().getName());
        result.addProperty("size", menu.slots.size());
        int playerSlots = 0;
        for (Slot slot : menu.slots) {
            if (slot.container == client.player.getInventory()) playerSlots++;
        }
        result.addProperty("containerSize", menu.slots.size() - playerSlots);
        result.addProperty("playerInventorySize", playerSlots);
        result.add("rows", menu instanceof ChestMenu chest
                ? new com.google.gson.JsonPrimitive(chest.getRowCount()) : JsonNull.INSTANCE);
        return result;
    }

    private JsonObject slot(int index, Slot slot) {
        JsonObject result = new JsonObject();
        result.addProperty("index", index);
        result.addProperty("inventoryIndex", slot.getContainerSlot());
        result.addProperty("inventory", slot.container == client.player.getInventory()
                ? "player" : "container");
        result.addProperty("x", slot.x);
        result.addProperty("y", slot.y);
        result.addProperty("active", slot.isActive());
        ItemStack stack = slot.getItem();
        result.addProperty("empty", stack.isEmpty());
        result.add("itemId", stack.isEmpty() ? JsonNull.INSTANCE
                : new com.google.gson.JsonPrimitive(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
        result.addProperty("count", stack.isEmpty() ? 0 : stack.getCount());
        result.add("stack", encode(ItemStack.OPTIONAL_CODEC, stack));
        result.add("componentPatch", encode(DataComponentPatch.CODEC, stack.getComponentsPatch()));
        result.add("components", encode(DataComponentMap.CODEC, stack.getComponents()));
        result.add("displayName", stack.isEmpty() ? JsonNull.INSTANCE : text(stack.getStyledHoverName()));
        JsonObject tooltips = new JsonObject();
        tooltips.add("normal", stack.isEmpty() ? new JsonArray() : tooltip(stack, false));
        tooltips.add("advanced", stack.isEmpty() ? new JsonArray() : tooltip(stack, true));
        result.add("tooltips", tooltips);
        return result;
    }

    private JsonArray tooltip(ItemStack stack, boolean advanced) {
        boolean previous = client.options.advancedItemTooltips;
        try {
            client.options.advancedItemTooltips = advanced;
            List<Component> lines = ((ContainerScreenAccess) screen).containerexport$tooltip(stack);
            JsonArray result = new JsonArray();
            for (Component line : lines) result.add(text(line));
            return result;
        } finally {
            client.options.advancedItemTooltips = previous;
        }
    }

    private JsonObject text(Component component) {
        JsonObject result = new JsonObject();
        result.addProperty("plain", component.getString());
        result.add("json", encode(ComponentSerialization.CODEC, component));
        return result;
    }

    private <T> JsonElement encode(Codec<T> codec, T value) {
        return codec.encodeStart(ops, value).getOrThrow();
    }
}
