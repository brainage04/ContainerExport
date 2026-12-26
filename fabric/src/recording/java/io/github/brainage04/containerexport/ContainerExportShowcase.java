package io.github.brainage04.containerexport;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestMouse;
import io.github.brainage04.minecraftmodconventions.ClientGameTestPlayerActions;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestStages;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.github.brainage04.minecraftmodconventions.FilmMeasurements;
import io.github.brainage04.minecraftmodconventions.PerformanceOverlayPlacement;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * The film of ContainerExport: a player compares what a shop menu shows. First with what the game
 * offers, a screenshot, and then with each of the mod's keys.
 */
@SuppressWarnings("UnstableApiUsage") // Fabric's GameTest API is marked unstable
public final class ContainerExportShowcase {
    private static final Pattern KEY_NAME = Pattern.compile("F\\d+");
    private static final int GROUND = -60;
    private static final Vec3 STAND = new Vec3(0.5D, GROUND, 0.5D);
    private static final Vec3 SHOPKEEPER = new Vec3(0.5D, GROUND, 3.0D);
    private static final Vec3 SHOPKEEPER_FACE = SHOPKEEPER.add(0.0D, 1.55D, 0.0D);
    private static final int VIEW_CHUNKS = 12;

    private static final int MENU_ROWS = 3;
    private static final int MENU_WIDTH = 176;
    private static final int SLOT_CENTRE = 8;
    private static final int[] WARES = {10, 11, 12, 13, 14, 15, 16};
    private static final int NEXT_PAGE = 26;
    private static final double SHOP_REACH = 8.0D;
    private static final int SIDE_MOUSE_BUTTON = 4;
    private static final int JOINED_TICKS = 100;
    private static final int ROW_HEIGHT = 20;
    private static final int LINK_INSET_X = 60;
    private static final int LINK_INSET_Y = 4;

    private static final int LOAD_TIMEOUT_TICKS = 2400;
    private static final int SETTLED_TICKS = 40;
    private static final int TIMEOUT_TICKS = 200;

    /**
     * The hand waits this long after a menu opens, or its first movement would fall before the
     * menu's first picture.
     */
    private static final int MENU_OPEN_TICKS = 3;

    private static final int EXPORT_TICKS = 32;
    private static final int LOOK_TICKS = 16;
    private static final Vec3 FAR_BESIDE_SHOPKEEPER = SHOPKEEPER_FACE.add(-2.0D, -0.3D, 0.0D);
    private static final Vec3 BESIDE_SHOPKEEPER = SHOPKEEPER_FACE.add(-0.8D, -0.3D, 0.0D);

    private final ClientGameTestContext context;
    private final TestDedicatedServerContext server;

    private ContainerExportShowcase(
            final ClientGameTestContext context, final TestDedicatedServerContext server) {
        this.context = context;
        this.server = server;
    }

    public static void film(final ClientGameTestContext context) {
        final Properties properties = ClientGameTestServers.flatServerProperties();
        properties.setProperty("view-distance", Integer.toString(VIEW_CHUNKS));
        UseEntityCallback.EVENT.register(
                (player, level, hand, entity, hit) -> {
                    if (entity.getType() != EntityTypes.VILLAGER) {
                        return InteractionResult.PASS;
                    }
                    if (player instanceof final ServerPlayer customer) {
                        openShop(customer);
                    }
                    return InteractionResult.SUCCESS;
                });
        ClientGameTestServers.withDedicatedServer(
                context,
                properties,
                "ContainerExport showcase",
                server -> server.runOnServer(ContainerExportShowcase::buildShop),
                server -> new ContainerExportShowcase(context, server).film());
    }

    private void film() {
        // The server sends chunks only as far as the client last asked for.
        ClientGameTestStages.allowSettingForTake(
                this.context, "renderDistance", "Load the whole scene before the film starts");
        this.context.runOnClient(
                client -> {
                    client.options.renderDistance().set(VIEW_CHUNKS);
                    client.options.broadcastOptions();
                });
        ClientGameTestWaits.waitForWholeView(this.context, SETTLED_TICKS, LOAD_TIMEOUT_TICKS);
        // A chunk is first drawn when the camera turns to it, so it turns past the film's view
        // here.
        ClientGameTestPlayerActions.lookAt(this.context, FAR_BESIDE_SHOPKEEPER);
        ClientGameTestWaits.waitForWholeView(this.context, SETTLED_TICKS, LOAD_TIMEOUT_TICKS);
        ClientGameTestPlayerActions.lookAt(this.context, SHOPKEEPER_FACE);
        this.server.runOnServer(
                minecraftServer -> {
                    final Inventory inventory =
                            minecraftServer.getPlayerList().getPlayers().getFirst().getInventory();
                    inventory.setItem(0, new ItemStack(Items.IRON_SWORD));
                    inventory.setItem(1, new ItemStack(Items.IRON_PICKAXE));
                    inventory.setItem(2, new ItemStack(Items.BREAD, 12));
                    inventory.setItem(9, new ItemStack(Items.EMERALD, 24));
                });
        // The server is slow for a moment after the join, which the TPS line would show.
        this.context.waitTicks(JOINED_TICKS);
        // The items above earned an advancement, which the chat still shows.
        this.clear();

        this.stage(
                "menu.vanilla",
                "Save a shop's items and prices",
                "Vanilla behavior (F2 saves a picture, not the item data)",
                () -> {
                    this.visitShop();
                    this.pointAt(WARES[2]);
                    this.rest(10);
                    this.press(InputConstants.KEY_F2);
                    ClientGameTestStages.hold(
                            () ->
                                    ClientGameTestCommands.awaitChat(
                                            this.context, "Saved screenshot as"));
                    this.leave();
                });

        this.clear();

        final Set<Path> none = this.exports();
        this.stage(
                "menu.export",
                "F8 exports the open menu",
                "Items, names, tooltips and counts, as JSON",
                () -> {
                    this.visitShop();
                    this.press(InputConstants.KEY_F8);
                    ClientGameTestCommands.awaitChat(this.context, "Exported 63 slots to");
                    this.leave();
                    this.showMenuFile(this.newest(none));
                    this.lookAround();
                });
        ClientGameTestRecorder.clearTable();
        this.stage(
                "menu.folder",
                "The message is a link to the file",
                "Each export is a new file named after its menu",
                () -> {
                    this.context.getInput().pressKey(options -> options.keyChat);
                    this.context.waitForScreen(ChatScreen.class);
                    ClientGameTestMouse.glideTo(
                            this.context,
                            this.context.computeOnClient(ContainerExportShowcase::folderLink));
                    this.rest(30);
                    this.leave();
                });
        this.clear();

        final Set<Path> menus = this.exports();
        this.stage(
                "hovered.export",
                "F9 exports the item under the cursor",
                "One line for each item, in one file until you disconnect",
                () -> {
                    this.visitShop();
                    for (final int slot : new int[] {WARES[1], WARES[3], WARES[5]}) {
                        this.pointAt(slot);
                        this.press(InputConstants.KEY_F9);
                    }
                    this.leave();
                    this.showHoveredFile(this.newest(menus));
                    this.lookAround();
                });
        this.clear();

        final Set<Path> before = this.exports();
        this.stage(
                "auto.off",
                "Look through a shop's pages",
                "With auto-export off, nothing is saved",
                () -> {
                    this.visitShop();
                    this.rest(6);
                    this.click(NEXT_PAGE);
                    this.rest(16);
                    this.leave();
                    if (!this.exports().equals(before)) {
                        throw new AssertionError("A menu was exported with auto-export off");
                    }
                });
        this.stage(
                "auto.export",
                "F10 exports every menu by itself",
                "Also each page of a server's menu",
                () -> {
                    this.press(InputConstants.KEY_F10);
                    ClientGameTestCommands.awaitChat(this.context, "Auto-Export is now On.");
                    this.visitShop();
                    this.rest(EXPORT_TICKS);
                    this.waitForExports(before, 1);
                    this.click(NEXT_PAGE);
                    this.rest(EXPORT_TICKS);
                    this.waitForExports(before, 2);
                    this.leave();
                });
        this.press(InputConstants.KEY_F10);
        this.clear();

        final Set<Path> pages = this.exports();
        this.stage(
                "inventory.export",
                "Your inventory works too",
                "F8 exports everything you carry",
                () -> {
                    ClientGameTestPlayerActions.click(
                            this.context, options -> options.keyInventory);
                    this.context.waitForScreen(InventoryScreen.class);
                    this.press(InputConstants.KEY_F8);
                    ClientGameTestCommands.awaitChat(this.context, "Exported 46 slots to");
                    this.leave();
                    this.newest(pages);
                });
        this.clear();

        this.openKeyBinds();
        // The list of keys fills the screen, and the panel would cover their names.
        ClientGameTestRecorder.placePerformanceOverlay(
                this.context, PerformanceOverlayPlacement.HIDDEN);
        this.stage(
                "keys.rebind",
                "Change any of the keys",
                "Also to a mouse button",
                () -> {
                    ClientGameTestMouse.click(
                            this.context, this.exportKeyButton(), InputConstants.MOUSE_BUTTON_LEFT);
                    this.rest(6);
                    ClientGameTestPlayerActions.clickMouse(this.context, SIDE_MOUSE_BUTTON);
                });
        this.context.setScreen(() -> null);
        ClientGameTestRecorder.placePerformanceOverlay(
                this.context, PerformanceOverlayPlacement.TOP_LEFT);
        final Set<Path> beforeMouse = this.exports();
        this.stage(
                "keys.mouse",
                "A side mouse button exports the menu",
                "Set in Options, Controls, Key Binds",
                () -> {
                    this.visitShop();
                    this.pointAt(WARES[2]);
                    ClientGameTestPlayerActions.clickMouse(this.context, SIDE_MOUSE_BUTTON);
                    ClientGameTestCommands.awaitChat(this.context, "Exported 63 slots to");
                    this.leave();
                    this.newest(beforeMouse);
                });
    }

    private void stage(
            final String id, final String title, final String subtitle, final Runnable action) {
        ClientGameTestStages.markStage(id);
        final Matcher key = KEY_NAME.matcher(title + " " + subtitle);
        if (key.find()) {
            FilmMeasurements.showNamedStep(
                    this.context, id, title, subtitle, "", key.group(), "The key's name");
        } else {
            ClientGameTestRecorder.showStep(this.context, id, title, subtitle);
        }
        action.run();
        ClientGameTestStages.endStage(this.context, id);
    }

    private void rest(final int ticks) {
        ClientGameTestStages.hold(this.context, ticks);
    }

    private void press(final int key) {
        this.context.getInput().holdKeyFor(key, ClientGameTestPlayerActions.VISIBLE_PRESS_TICKS);
        this.context.waitTicks(ClientGameTestPlayerActions.RELEASED_GAP_TICKS);
    }

    private void visitShop() {
        ClientGameTestPlayerActions.requireLookingAtEntity(
                this.context,
                this.context.computeOnClient(
                        client ->
                                client.level
                                        .getEntitiesOfClass(
                                                Villager.class,
                                                client.player.getBoundingBox().inflate(SHOP_REACH))
                                        .getFirst()
                                        .getId()));
        ClientGameTestPlayerActions.click(this.context, options -> options.keyUse);
        this.context.waitForScreen(ContainerScreen.class);
        this.context.waitFor(
                client -> client.player.containerMenu.getSlot(WARES[0]).hasItem(), TIMEOUT_TICKS);
        this.rest(MENU_OPEN_TICKS);
    }

    /** Keeps the picture moving while the viewer reads the table. */
    private void lookAround() {
        ClientGameTestStages.allowClosingTurn(
                this.context,
                "the table of the exported file",
                "A still picture would end before anybody has read the table");
        ClientGameTestStages.allowTurn(
                this.context, "The picture moves while the viewer reads the table");
        ClientGameTestPlayerActions.turnTowards(this.context, BESIDE_SHOPKEEPER, LOOK_TICKS);
        this.rest(6);
        ClientGameTestPlayerActions.turnTowards(this.context, SHOPKEEPER_FACE, LOOK_TICKS);
    }

    private void leave() {
        this.press(InputConstants.KEY_ESCAPE);
        this.context.waitForScreen(null);
    }

    private static Vec2 folderLink(final Minecraft client) {
        final int width = client.getWindow().getGuiScaledWidth();
        final int height = client.getWindow().getGuiScaledHeight();
        for (int y = height - 1; y > 0; y--) {
            for (int x = 0; x < width; x++) {
                final ActiveTextCollector.ClickableStyleFinder finder =
                        new ActiveTextCollector.ClickableStyleFinder(client.font, x, y);
                client.gui
                        .hud
                        .getChat()
                        .captureClickableText(
                                finder,
                                height,
                                client.gui.hud.getGuiTicks(),
                                ChatComponent.DisplayMode.FOREGROUND);
                final Style style = finder.result();
                if (style != null && style.getClickEvent() instanceof ClickEvent.OpenFile) {
                    return new Vec2(x + LINK_INSET_X, y - LINK_INSET_Y);
                }
            }
        }
        throw new AssertionError("The chat shows no folder link");
    }

    private void clear() {
        ClientGameTestRecorder.clearTable();
        ClientGameTestCommands.clearChat(this.context);
    }

    private void pointAt(final int slot) {
        ClientGameTestMouse.glideTo(this.context, this.slotCentre(slot));
        this.rest(6);
    }

    private void click(final int slot) {
        ClientGameTestMouse.click(
                this.context, this.slotCentre(slot), InputConstants.MOUSE_BUTTON_LEFT);
    }

    private Vec2 slotCentre(final int index) {
        return this.context.computeOnClient(
                client -> {
                    final AbstractContainerScreen<?> screen =
                            (AbstractContainerScreen<?>) client.gui.screen();
                    final Slot slot = screen.getMenu().getSlot(index);
                    final int height = 114 + MENU_ROWS * 18;
                    return new Vec2(
                            (screen.width - MENU_WIDTH) / 2.0F + slot.x + SLOT_CENTRE,
                            (screen.height - height) / 2.0F + slot.y + SLOT_CENTRE);
                });
    }

    /** Opens the key binds with the mod's keys in view, off camera. */
    private void openKeyBinds() {
        this.context.setScreen(
                () -> {
                    final Minecraft client = Minecraft.getInstance();
                    return new KeyBindsScreen(null, client.options);
                });
        this.context.waitTicks(2);
        final Vec2 middle =
                this.context.computeOnClient(
                        client ->
                                new Vec2(
                                        client.gui.screen().width / 2.0F,
                                        client.gui.screen().height / 2.0F));
        ClientGameTestMouse.glideTo(this.context, middle);
        // A row that has not been drawn yet has its button at the top of the screen.
        float before = -1.0F;
        float row = 0.0F;
        for (int turn = 0; turn < TIMEOUT_TICKS && (row < ROW_HEIGHT || row > middle.y); turn++) {
            if (row >= ROW_HEIGHT && row == before) {
                break;
            }
            before = row;
            this.context.getInput().scroll(-1.0D);
            this.context.waitTicks(2);
            row = this.exportKeyButton().y;
        }
        this.context.waitTicks(2);
    }

    private Vec2 exportKeyButton() {
        return this.context.computeOnClient(
                client -> {
                    final String key = ContainerExport.EXPORT.getTranslatedKeyMessage().getString();
                    return client.gui.screen().children().stream()
                            .filter(KeyBindsList.class::isInstance)
                            .flatMap(list -> ((KeyBindsList) list).children().stream())
                            .flatMap(entry -> entry.children().stream())
                            .filter(AbstractWidget.class::isInstance)
                            .map(AbstractWidget.class::cast)
                            .filter(button -> button.getMessage().getString().equals(key))
                            .findFirst()
                            .map(
                                    button ->
                                            new Vec2(
                                                    button.getX() + button.getWidth() / 2.0F,
                                                    button.getY() + button.getHeight() / 2.0F))
                            .orElseThrow(() -> new AssertionError("No button shows " + key));
                });
    }

    /** The parts of the file that show what a screenshot cannot give. */
    private void showMenuFile(final Path file) {
        final JsonObject data = read(file).getFirst();
        final List<List<String>> rows = new ArrayList<>();
        for (final int slot : WARES) {
            final JsonObject item = data.getAsJsonArray("slots").get(slot).getAsJsonObject();
            rows.add(row(item));
        }
        ClientGameTestRecorder.showTable(
                file.getFileName().toString(),
                List.of("itemId", "count", "displayName", "tooltip"),
                rows,
                data.getAsJsonArray("slots").size() + " slots saved",
                true);
    }

    private void showHoveredFile(final Path file) {
        final List<JsonObject> lines = read(file);
        ClientGameTestRecorder.showTable(
                file.getFileName().toString(),
                List.of("itemId", "count", "displayName", "tooltip"),
                lines.stream().map(line -> row(line.getAsJsonObject("slot"))).toList(),
                lines.size() + " lines saved",
                true);
    }

    private static List<String> row(final JsonObject item) {
        final JsonArray tooltip = item.getAsJsonObject("tooltips").getAsJsonArray("normal");
        return List.of(
                item.get("itemId").getAsString(),
                item.get("count").getAsString(),
                plain(item.get("displayName")),
                plain(tooltip.get(1)));
    }

    private static String plain(final JsonElement text) {
        return text.getAsJsonObject().get("plain").getAsString();
    }

    private static List<JsonObject> read(final Path file) {
        try {
            final String text = Files.readString(file);
            if (file.toString().endsWith(".jsonl")) {
                return text.lines()
                        .map(line -> JsonParser.parseString(line).getAsJsonObject())
                        .toList();
            }
            return List.of(JsonParser.parseString(text).getAsJsonObject());
        } catch (final IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private Set<Path> exports() {
        final Path directory =
                this.context.computeOnClient(
                        client -> client.gameDirectory.toPath().resolve("container-exports"));
        if (!Files.isDirectory(directory)) {
            return Set.of();
        }
        try (Stream<Path> files = Files.list(directory)) {
            return files.collect(Collectors.toSet());
        } catch (final IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private List<Path> added(final Set<Path> before) {
        return this.exports().stream()
                .filter(file -> !before.contains(file))
                .sorted(Comparator.comparing(Path::toString))
                .toList();
    }

    private Path newest(final Set<Path> before) {
        final List<Path> added = this.added(before);
        if (added.size() != 1) {
            throw new AssertionError("Expected one new export, found " + added);
        }
        return added.getFirst();
    }

    private void waitForExports(final Set<Path> before, final int count) {
        for (int tick = 0; tick < TIMEOUT_TICKS; tick++) {
            if (this.added(before).size() == count) {
                return;
            }
            this.context.waitTick();
        }
        throw new AssertionError("Expected " + count + " exports, found " + this.added(before));
    }

    private static void openShop(final ServerPlayer customer) {
        final SimpleContainer wares = new SimpleContainer(MENU_ROWS * 9);
        firstPage(wares);
        customer.openMenu(
                new SimpleMenuProvider(
                        (id, inventory, player) -> new ShopMenu(id, inventory, wares),
                        Component.literal("Riverside Shop")));
    }

    private static void firstPage(final SimpleContainer wares) {
        fill(
                wares,
                ware(Items.OAK_LOG, 32, "Oak Logs", "Price: 4 emeralds"),
                ware(Items.IRON_INGOT, 8, "Iron Ingots", "Price: 6 emeralds"),
                ware(Items.DIAMOND_PICKAXE, 1, "Miner's Pickaxe", "Price: 40 emeralds"),
                ware(Items.GOLDEN_APPLE, 2, "Golden Apples", "Price: 18 emeralds"),
                ware(Items.ENDER_PEARL, 4, "Ender Pearls", "Price: 12 emeralds"),
                ware(Items.NAME_TAG, 1, "Name Tag", "Price: 10 emeralds"),
                ware(Items.SADDLE, 1, "Saddle", "Price: 15 emeralds"));
    }

    private static void secondPage(final SimpleContainer wares) {
        fill(
                wares,
                ware(Items.WHEAT_SEEDS, 16, "Wheat Seeds", "Price: 1 emerald"),
                ware(Items.CARROT, 16, "Carrots", "Price: 2 emeralds"),
                ware(Items.PUMPKIN, 4, "Pumpkins", "Price: 3 emeralds"),
                ware(Items.MELON, 4, "Melons", "Price: 3 emeralds"),
                ware(Items.COCOA_BEANS, 8, "Cocoa Beans", "Price: 4 emeralds"),
                ware(Items.SUGAR_CANE, 16, "Sugar Cane", "Price: 2 emeralds"),
                ware(Items.BONE_MEAL, 32, "Bone Meal", "Price: 5 emeralds"));
    }

    private static void fill(final SimpleContainer wares, final ItemStack... items) {
        for (int index = 0; index < items.length; index++) {
            wares.setItem(WARES[index], items[index]);
        }
        wares.setItem(NEXT_PAGE, named(new ItemStack(Items.ARROW), "Next page"));
    }

    private static ItemStack ware(
            final Item item, final int count, final String name, final String price) {
        final ItemStack stack = named(new ItemStack(item, count), name);
        stack.set(
                DataComponents.LORE,
                new ItemLore(
                        List.of(
                                Component.literal(price)
                                        .withStyle(
                                                style ->
                                                        style.withColor(ChatFormatting.GOLD)
                                                                .withItalic(false)))));
        return stack;
    }

    private static ItemStack named(final ItemStack stack, final String name) {
        stack.set(
                DataComponents.CUSTOM_NAME,
                Component.literal(name)
                        .withStyle(
                                style -> style.withColor(ChatFormatting.GREEN).withItalic(false)));
        return stack;
    }

    /** A server's menu: its items stay where they are, and the arrow changes the page in place. */
    private static final class ShopMenu extends ChestMenu {
        private final SimpleContainer wares;

        ShopMenu(final int id, final Inventory inventory, final SimpleContainer wares) {
            super(MenuType.GENERIC_9x3, id, inventory, wares, MENU_ROWS);
            this.wares = wares;
        }

        @Override
        public void clicked(
                final int slot, final int button, final ContainerInput input, final Player player) {
            if (slot == NEXT_PAGE) {
                secondPage(this.wares);
            }
            this.sendAllDataToRemote();
        }
    }

    private static void buildShop(final MinecraftServer server) {
        final ServerLevel level = server.overworld();
        server.setRespawnData(
                LevelData.RespawnData.of(
                        level.dimension(), BlockPos.containing(STAND), 0.0F, 0.0F));
        for (final String command :
                List.of(
                        "gamerule respawn_radius 0",
                        // film-setting: the light stays the same through the film
                        "gamerule advance_time false",
                        // film-setting: no rain over the captions
                        "gamerule advance_weather false",
                        "gamerule spawn_mobs false",
                        // film-setting: set once, before the player joins
                        "time set noon",
                        "fill -3 -61 2 3 -61 6 minecraft:spruce_planks",
                        "fill -3 -60 6 3 -58 6 minecraft:stripped_oak_log",
                        "fill -3 -60 5 -2 -60 5 minecraft:barrel",
                        "fill 2 -60 5 3 -60 5 minecraft:barrel",
                        "setblock -3 -59 5 minecraft:flowering_azalea",
                        "setblock 3 -59 5 minecraft:lantern",
                        "fill -3 -60 2 -3 -58 2 minecraft:oak_fence",
                        "fill 3 -60 2 3 -58 2 minecraft:oak_fence",
                        "fill -3 -57 2 -2 -57 6 minecraft:red_wool",
                        "fill -1 -57 2 -1 -57 6 minecraft:white_wool",
                        "fill 0 -57 2 0 -57 6 minecraft:red_wool",
                        "fill 1 -57 2 1 -57 6 minecraft:white_wool",
                        "fill 2 -57 2 3 -57 6 minecraft:red_wool",
                        "summon minecraft:villager %s %s %s {NoAI:1b,Silent:1b,Rotation:[180f,0f],VillagerData:{type:\"minecraft:plains\",profession:\"minecraft:cartographer\",level:3}}"
                                .formatted(SHOPKEEPER.x, SHOPKEEPER.y, SHOPKEEPER.z))) {
            server.getCommands()
                    .performPrefixedCommand(
                            server.createCommandSourceStack()
                                    .withPermission(PermissionSet.ALL_PERMISSIONS)
                                    .withSuppressedOutput(),
                            command);
        }
    }
}
