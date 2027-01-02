package io.github.brainage04.containerexport;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.brainage04.containerexport.mixin.ContainerScreenAccessMixin;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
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

    private static final int DELTA_QUIET_TICKS = 10;
    private static final ExportFiles FILES = new ExportFiles();
    private static boolean autoEnabled;
    private static ClientPacketListener connection;
    private static AbstractContainerMenu synchronizedMenu;
    private static Page exported;
    private static Page pending;
    private static int stableTicks;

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
        final Screen screen = client.gui.screen();
        // Leave Controls, chat, and other non-container screens to vanilla input handling.
        return client.player != null
                && (screen == null || screen instanceof AbstractContainerScreen<?>);
    }

    private static void perform(final KeyMapping key) {
        final Minecraft client = Minecraft.getInstance();
        updateConnection(client);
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
            if (autoEnabled) {
                tick(client);
            }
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
        final SlotWidget widget =
                ((ContainerScreenAccessMixin) screen).containerexport$hoveredSlot();
        final Slot slot = widget == null ? null : widget.slot();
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

    // Called after vanilla applies a full content packet, including when auto is off. A screen
    // opening or a single slot arriving does not mean that the remaining slots are empty.
    public static void contentsReceived(final Minecraft client, final int id, final int size) {
        updateConnection(client);
        final AbstractContainerMenu menu = client.player.containerMenu;
        if (id != menu.containerId) {
            return;
        }
        synchronizedMenu = size == menu.slots.size() ? menu : null;
        if (autoEnabled
                && synchronizedMenu != null
                && client.gui.screen() instanceof AbstractContainerScreen<?> screen
                && screen.getMenu() == menu) {
            observe(client, screen, true);
        }
    }

    // Input and full contents can arrive before the first tick on a new connection.
    private static void updateConnection(final Minecraft client) {
        final ClientPacketListener current = client.getConnection();
        if (connection != current) {
            connection = current;
            autoEnabled = false;
            synchronizedMenu = null;
            FILES.endSession();
            resetScreen();
        }
    }

    public static void tick(final Minecraft client) {
        updateConnection(client);
        if (client.player == null || connection == null) {
            return;
        }
        if (client.player.containerMenu != synchronizedMenu) {
            synchronizedMenu = null;
        }
        if (!autoEnabled) {
            resetScreen();
            return;
        }
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            pending = null;
            if (client.gui.screen() == null
                    || (exported != null
                            && exported.screen.getMenu() != client.player.containerMenu)) {
                resetScreen();
            }
            return;
        }
        // Inventory screens are local and do not get a fresh content packet on open.
        if (screen.getMenu().containerId == 0 || screen.getMenu() == synchronizedMenu) {
            observe(client, screen, false);
        }
    }

    private static void observe(
            final Minecraft client, final AbstractContainerScreen<?> screen, final boolean full) {
        final Inventory inventory = client.player.getInventory();
        if (exported != null && exported.matches(screen, inventory)) {
            pending = null;
            return;
        }
        if (!full && exported != null && exported.screen == screen) {
            // In-place updates made up of individual slot changes have no end-of-page marker.
            if (pending == null || pending.slots.length != screen.getMenu().slots.size()) {
                pending = new Page(screen);
            }
            if (pending.capture(inventory)) {
                stableTicks = 0;
                return;
            }
            if (++stableTicks < DELTA_QUIET_TICKS) {
                return;
            }
            exported = pending;
        } else {
            exported = new Page(screen);
            exported.capture(inventory);
        }
        pending = null;
        exportContainer(client, screen);
    }

    private static final class Page {
        private final AbstractContainerScreen<?> screen;
        private final ItemStack[] slots;
        private final boolean ignorePlayerSlots;
        private Component title;

        Page(final AbstractContainerScreen<?> screen) {
            this.screen = screen;
            this.slots = new ItemStack[screen.getMenu().slots.size()];
            // A shop's own items identify its page; player inventory changes are not page turns.
            // Local inventory screens are different: their player slots are the page.
            this.ignorePlayerSlots = screen.getMenu().containerId != 0;
        }

        // Keep one mutable candidate during an animation. Only changed stacks need a new copy.
        boolean capture(final Inventory inventory) {
            boolean changed = !this.screen.getTitle().equals(this.title);
            if (changed) {
                this.title = this.screen.getTitle().copy();
            }
            for (int i = 0; i < this.slots.length; i++) {
                final Slot slot = this.screen.getMenu().getSlot(i);
                if (!this.matchesSlot(i, slot, inventory)) {
                    this.slots[i] =
                            this.ignorePlayerSlots && slot.container == inventory
                                    ? null
                                    : slot.getItem().copy();
                    changed = true;
                }
            }
            return changed;
        }

        private boolean matchesSlot(final int i, final Slot slot, final Inventory inventory) {
            if (this.ignorePlayerSlots && slot.container == inventory) {
                return this.slots[i] == null;
            }
            return this.slots[i] != null && ItemStack.matches(this.slots[i], slot.getItem());
        }

        boolean matches(final AbstractContainerScreen<?> current, final Inventory inventory) {
            if (current != this.screen
                    || !this.title.equals(current.getTitle())
                    || this.slots.length != current.getMenu().slots.size()) {
                return false;
            }
            for (int i = 0; i < this.slots.length; i++) {
                if (!this.matchesSlot(i, current.getMenu().getSlot(i), inventory)) {
                    return false;
                }
            }
            return true;
        }
    }

    private static void resetScreen() {
        exported = null;
        pending = null;
        stableTicks = 0;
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
                                                                                file
                                                                                        .toAbsolutePath()))
                                                                .withHoverEvent(
                                                                        new HoverEvent.ShowText(
                                                                                Component.literal(
                                                                                        "Open exported file"))))));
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
