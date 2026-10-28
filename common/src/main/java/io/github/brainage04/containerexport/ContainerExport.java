package io.github.brainage04.containerexport;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.brainage04.containerexport.mixin.ContainerScreenAccess;
import java.nio.file.Path;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ContainerExport {
    public static final String MOD_ID = "containerexport";
    public static final String MOD_NAME = "ContainerExport";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(MOD_ID, "exports"));
    public static final KeyMapping EXPORT = key("container", InputConstants.KEY_F8);
    public static final KeyMapping HOVERED = key("hovered", InputConstants.KEY_F9);
    public static final KeyMapping AUTO = key("auto", InputConstants.KEY_F10);
    private static final ExportFiles FILES = new ExportFiles();
    private static boolean autoEnabled;
    private static AbstractContainerScreen<?> trackedScreen;
    private static ItemStack[] previousSlots;
    private static Component previousTitle;
    private static int stableTicks;
    private static boolean exported;

    private ContainerExport() {}

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.containerexport." + name, InputConstants.Type.KEYBOARD, code, CATEGORY);
    }

    public static boolean handleKey(KeyEvent event, int action) {
        if (action == InputConstants.RELEASE) return false;
        boolean export = EXPORT.matches(event);
        boolean hovered = HOVERED.matches(event);
        boolean auto = AUTO.matches(event);
        if (!export && !hovered && !auto) return false;
        if (!acceptsInput()) return false;
        if (action == InputConstants.PRESS) perform(export, hovered, auto);
        return true; // Consume repeats as well, without generating duplicate files or GUI actions.
    }

    public static boolean handleMouse(MouseButtonEvent event, int action) {
        if (action != InputConstants.PRESS || !acceptsInput()) return false;
        boolean export = EXPORT.matchesMouse(event);
        boolean hovered = HOVERED.matchesMouse(event);
        boolean auto = AUTO.matchesMouse(event);
        if (!export && !hovered && !auto) return false;
        perform(export, hovered, auto);
        return true;
    }

    private static boolean acceptsInput() {
        Minecraft client = Minecraft.getInstance();
        // Leave Controls, text fields, and other non-container screens to vanilla input handling.
        return client.player != null && (client.gui.screen() == null
                || client.gui.screen() instanceof AbstractContainerScreen<?>);
    }

    private static void perform(boolean export, boolean hovered, boolean auto) {
        Minecraft client = Minecraft.getInstance();
        if (auto) {
            autoEnabled = !autoEnabled;
            resetScreen();
            feedback(Component.literal("ContainerExport auto-export " + (autoEnabled ? "enabled" : "disabled")));
        } else if (client.gui.screen() instanceof AbstractContainerScreen<?> screen) {
            if (export) exportContainer(client, screen);
            else if (hovered) exportHovered(client, screen);
        } else {
            error("Open a container or inventory screen first");
        }
    }

    private static void exportContainer(Minecraft client, AbstractContainerScreen<?> screen) {
        try {
            JsonObject data = new ExportSerializer(client, screen).container();
            Path file = FILES.container(directory(client), screen.getTitle().getString(), data);
            success(screen.getMenu().slots.size(), file);
        } catch (Exception failure) {
            failed(failure);
        }
    }

    private static void exportHovered(Minecraft client, AbstractContainerScreen<?> screen) {
        Slot slot = ((ContainerScreenAccess) screen).containerexport$hoveredSlot();
        if (slot == null || !slot.hasItem()) {
            error("No item is hovered");
            return;
        }
        try {
            JsonObject data = new ExportSerializer(client, screen).hovered(slot);
            success(1, FILES.hovered(directory(client), data));
        } catch (Exception failure) {
            failed(failure);
        }
    }

    /** A quiet interval is a heuristic, not a claim that the server has sent its final update. */
    public static void tick(Minecraft client) {
        if (client.player == null || client.getConnection() == null) {
            autoEnabled = false;
            FILES.endSession();
            resetScreen();
            return;
        }
        if (!autoEnabled || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            resetScreen();
            return;
        }
        boolean changed = screen != trackedScreen || previousSlots == null
                || previousSlots.length != screen.getMenu().slots.size();
        if (changed) {
            trackedScreen = screen;
            previousSlots = new ItemStack[screen.getMenu().slots.size()];
            previousTitle = screen.getTitle().copy();
            exported = false;
        } else if (!previousTitle.equals(screen.getTitle())) {
            changed = true;
            exported = false;
            previousTitle = screen.getTitle().copy();
        }
        for (int i = 0; i < previousSlots.length; i++) {
            Slot slot = screen.getMenu().slots.get(i);
            ItemStack current = slot.getItem();
            if (previousSlots[i] == null || !ItemStack.matches(previousSlots[i], current)) {
                previousSlots[i] = current.copy();
                changed = true;
                // Some servers replace a menu page without opening a new screen.
                if (slot.container != client.player.getInventory()) exported = false;
            }
        }
        if (changed) stableTicks = 0;
        else if (!exported && ++stableTicks >= 10) {
            exported = true;
            exportContainer(client, screen);
        }
    }

    private static void resetScreen() {
        trackedScreen = null;
        previousSlots = null;
        previousTitle = null;
        stableTicks = 0;
        exported = false;
    }

    private static Path directory(Minecraft client) {
        return client.gameDirectory.toPath().resolve("container-exports");
    }

    private static void success(int slots, Path file) {
        feedback(Component.literal("Exported " + slots + " slots to " + file.getFileName())
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent.OpenFile(file.getParent().toAbsolutePath()))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("Open export folder")))));
    }

    private static void failed(Exception failure) {
        LOGGER.error("Could not export container contents", failure);
        error("Export failed: " + failure.getMessage());
    }

    private static void error(String message) {
        feedback(Component.literal("ContainerExport: " + message).withStyle(ChatFormatting.RED));
    }

    private static void feedback(Component message) {
        Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(message);
    }
}
