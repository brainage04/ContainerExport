package io.github.brainage04.containerexport;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.brainage04.containerexport.mixin.ContainerScreenAccessMixin;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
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
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "exports"));
    public static final KeyMapping EXPORT = key("container", InputConstants.KEY_F8);
    public static final KeyMapping HOVERED = key("hovered", InputConstants.KEY_F9);
    public static final KeyMapping AUTO = key("auto", InputConstants.KEY_F10);

    /** In the order they win when a player binds two of them to the same key. */
    public static final List<KeyMapping> KEYS = List.of(AUTO, EXPORT, HOVERED);

    private static final int STABLE_TICKS_BEFORE_EXPORT = 10;
    private static final ExportFiles FILES = new ExportFiles();
    private static boolean autoEnabled;
    private static AbstractContainerScreen<?> trackedScreen;
    private static ItemStack[] previousSlots;
    private static Component previousTitle;
    private static int stableTicks;
    private static boolean exported;

    private ContainerExport() {}

    private static KeyMapping key(final String name, final int code) {
        return new KeyMapping(
                "key.containerexport." + name, InputConstants.Type.KEYBOARD, code, CATEGORY);
    }

    public static boolean handleInput(final InputConstants.Key pressed, final int action) {
        if (action == InputConstants.RELEASE || !acceptsInput()) {
            return false;
        }
        for (KeyMapping key : KEYS) {
            if (key.matches(pressed)) {
                if (action == InputConstants.PRESS) {
                    perform(key);
                }
                return true; // Consume repeats too, without duplicate files or GUI actions.
            }
        }
        return false;
    }

    private static boolean acceptsInput() {
        final Minecraft client = Minecraft.getInstance();
        // Leave Controls, text fields, and other non-container screens to vanilla input handling.
        return client.player != null
                && (client.gui.screen() == null
                        || client.gui.screen() instanceof AbstractContainerScreen<?>);
    }

    private static void perform(final KeyMapping key) {
        final Minecraft client = Minecraft.getInstance();
        if (key == AUTO) {
            autoEnabled = !autoEnabled;
            resetScreen();
            feedback(
                    Component.literal("Auto-Export is now ")
                            .withStyle(ChatFormatting.GREEN)
                            .append(
                                    autoEnabled
                                            ? Component.literal("On")
                                                    .withStyle(ChatFormatting.GREEN)
                                            : Component.literal("Off")
                                                    .withStyle(ChatFormatting.RED))
                            .append("."));
        } else if (client.gui.screen() instanceof AbstractContainerScreen<?> screen) {
            if (key == EXPORT) {
                exportContainer(client, screen);
            } else {
                exportHovered(client, screen);
            }
        } else {
            error("Open a container or inventory screen first");
        }
    }

    private static void exportContainer(
            final Minecraft client, final AbstractContainerScreen<?> screen) {
        try {
            final JsonObject data = new ExportSerializer(client, screen).container();
            final Path file =
                    FILES.container(directory(client), screen.getTitle().getString(), data);
            success(screen.getMenu().slots.size(), file);
        } catch (Exception failure) {
            failed(failure);
        }
    }

    private static void exportHovered(
            final Minecraft client, final AbstractContainerScreen<?> screen) {
        final Slot slot = ((ContainerScreenAccessMixin) screen).containerexport$hoveredSlot();
        if (slot == null || !slot.hasItem()) {
            error("No item is hovered");
            return;
        }
        try {
            final JsonObject data = new ExportSerializer(client, screen).hovered(slot);
            success(1, FILES.hovered(directory(client), data));
        } catch (Exception failure) {
            failed(failure);
        }
    }

    public static void tick(final Minecraft client) {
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
        boolean changed =
                screen != trackedScreen
                        || previousSlots == null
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
            final Slot slot = screen.getMenu().slots.get(i);
            final ItemStack current = slot.getItem();
            if (previousSlots[i] == null || !ItemStack.matches(previousSlots[i], current)) {
                previousSlots[i] = current.copy();
                changed = true;
                // Some servers replace a menu page without opening a new screen.
                if (slot.container != client.player.getInventory()) {
                    exported = false;
                }
            }
        }
        if (changed) {
            stableTicks = 0;
        } else if (!exported && ++stableTicks >= STABLE_TICKS_BEFORE_EXPORT) {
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

    private static Path directory(final Minecraft client) {
        return client.gameDirectory.toPath().resolve("container-exports");
    }

    private static void success(final int slots, final Path file) {
        feedback(
                Component.literal("Exported " + slots + (slots == 1 ? " slot to " : " slots to "))
                        .withStyle(ChatFormatting.GREEN)
                        .append(
                                Component.literal(file.getFileName().toString())
                                        .withStyle(
                                                style ->
                                                        style.withColor(ChatFormatting.AQUA)
                                                                .withClickEvent(
                                                                        new ClickEvent.OpenFile(
                                                                                file.getParent()
                                                                                        .toAbsolutePath()))
                                                                .withHoverEvent(
                                                                        new HoverEvent.ShowText(
                                                                                Component.literal(
                                                                                        "Open export folder"))))));
    }

    private static void failed(final Exception failure) {
        LOGGER.error("Could not export container contents", failure);
        error("Export failed: " + failure.getMessage());
    }

    private static void error(final String message) {
        feedback(Component.literal(message).withStyle(ChatFormatting.RED));
    }

    private static void feedback(final Component message) {
        Minecraft.getInstance()
                .gui
                .hud
                .getChat()
                .addClientSystemMessage(
                        Component.empty()
                                .append(
                                        Component.literal("[" + MOD_NAME + "] ")
                                                .withStyle(ChatFormatting.GRAY))
                                .append(message));
    }
}
