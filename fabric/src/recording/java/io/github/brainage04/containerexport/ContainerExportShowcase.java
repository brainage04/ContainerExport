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
import io.github.brainage04.minecraftmodconventions.ClientGameTestStages;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.github.brainage04.minecraftmodconventions.FilmMeasurements;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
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
    private static final int VIEW_CHUNKS = 5;

    private static final int MENU_ROWS = 3;
    private static final int MENU_WIDTH = 176;
    private static final int SLOT_CENTRE = 8;
    private static final int[] WARES = {10, 11, 12, 13, 14, 15, 16};
    private static final int NEXT_PAGE = 26;
    private static final int GUI_SCALE = 2;
    private static final double SHOP_REACH = 8.0D;
    private static final int JOINED_TICKS = 100;

    private static final int LOAD_TIMEOUT_TICKS = 2400;
    private static final int SETTLED_TICKS = 40;
    private static final int TIMEOUT_TICKS = 200;

    /**
     * The hand waits this long after a menu opens, or its first movement would fall before the
     * menu's first picture.
     */
    private static final int MENU_OPEN_TICKS = 3;

    private static final int LOOK_TICKS = 16;
    private static final Vec3 FAR_BESIDE_SHOPKEEPER = SHOPKEEPER_FACE.add(-2.0D, -0.3D, 0.0D);
    private static final Vec3 BESIDE_SHOPKEEPER = SHOPKEEPER_FACE.add(-0.8D, -0.3D, 0.0D);

    private final ClientGameTestContext context;

    private ContainerExportShowcase(final ClientGameTestContext context) {
        this.context = context;
    }

    public static void film(final ClientGameTestContext context) {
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
        ClientGameTestRecorder.startRecording(context);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getServer().runOnServer(ContainerExportShowcase::buildShop);
            new ContainerExportShowcase(context).film();
        } finally {
            ClientGameTestRecorder.stopRecording(context);
        }
    }

    private void film() {
        ClientGameTestStages.allowSettingForTake(
                this.context, "renderDistance", "Load the whole shop before filming");
        ClientGameTestStages.allowSettingForTake(
                this.context, "guiScale", "Leave room for the shop and input overlay");
        this.context.runOnClient(
                client -> {
                    client.options.guiScale().set(GUI_SCALE);
                    client.resizeGui();
                    client.options.renderDistance().set(VIEW_CHUNKS);
                    client.options.broadcastOptions();
                });
        ClientGameTestWaits.waitForWholeView(this.context, SETTLED_TICKS, LOAD_TIMEOUT_TICKS);
        ClientGameTestPlayerActions.lookAt(this.context, FAR_BESIDE_SHOPKEEPER);
        ClientGameTestWaits.waitForWholeView(this.context, SETTLED_TICKS, LOAD_TIMEOUT_TICKS);
        ClientGameTestPlayerActions.lookAt(this.context, SHOPKEEPER_FACE);
        this.context.waitTicks(JOINED_TICKS);
        ClientGameTestCommands.clearChat(this.context);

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
        ClientGameTestRecorder.clearTable();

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
                "F10 turns on automatic export",
                "Each complete page saves as it arrives",
                () -> {
                    this.press(InputConstants.KEY_F10);
                    ClientGameTestCommands.awaitChat(this.context, "Auto-Export is now On.");
                    this.visitShop();
                    final Path first = this.newest(before);
                    requirePage(first, Items.OAK_LOG);
                    this.pointAt(WARES[2]);
                    this.click(NEXT_PAGE);
                    this.context.waitFor(
                            client ->
                                    client.player
                                            .containerMenu
                                            .getSlot(WARES[0])
                                            .getItem()
                                            .is(Items.WHEAT_SEEDS));
                    final Path second = this.newestWithFirst(before, first);
                    requirePage(second, Items.WHEAT_SEEDS);
                    this.pointAt(WARES[3]);
                    this.leave();
                    if (this.added(before).size() != 2) {
                        throw new AssertionError("Expected just one export per page");
                    }
                });
        this.press(InputConstants.KEY_F10);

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

        final Set<Path> beforeManual = this.exports();
        this.stage(
                "menu.export",
                "F8 exports the open menu",
                "Items, names, tooltips and counts, as JSON",
                () -> {
                    this.visitShop();
                    this.press(InputConstants.KEY_F8);
                    this.leave();
                    this.showMenuFile(this.newest(beforeManual));
                    this.lookAround();
                });
        ClientGameTestRecorder.clearTable();
        final Path file = this.newest(beforeManual);
        this.stage(
                "menu.file",
                "Open the JSON from chat",
                "Press T and click the file name",
                () -> {
                    this.context.getInput().pressKey(options -> options.keyChat);
                    this.context.waitForScreen(ChatScreen.class);
                    final Vec2 link =
                            this.context.computeOnClient(client -> fileLink(client, file));
                    ClientGameTestMouse.glideTo(this.context, link);
                    this.rest(18);
                    // Never launch desktop applications during unattended GameTests.
                    if (Boolean.getBoolean("containerexport.showcase.openFile")) {
                        ClientGameTestMouse.click(
                                this.context, link, InputConstants.MOUSE_BUTTON_LEFT);
                        this.rest(110);
                    } else {
                        this.leave();
                    }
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

    private static Vec2 fileLink(final Minecraft client, final Path file) {
        final int height = client.getWindow().getGuiScaledHeight();
        final int width = client.getWindow().getGuiScaledWidth();
        for (int y = height - 20; y > 0; y -= 4) {
            for (int x = 35; x < width; x += 35) {
                final var finder = new ActiveTextCollector.ClickableStyleFinder(client.font, x, y);
                client.gui
                        .hud
                        .getChat()
                        .captureClickableText(
                                finder,
                                height,
                                client.gui.hud.getGuiTicks(),
                                ChatComponent.DisplayMode.FOREGROUND);
                final Style style = finder.result();
                if (style != null
                        && style.getClickEvent() instanceof ClickEvent.OpenFile link
                        && link.file()
                                .toPath()
                                .normalize()
                                .equals(file.toAbsolutePath().normalize())) {
                    return new Vec2(x, y);
                }
            }
        }
        throw new AssertionError("No chat link to " + file);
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

    private Path newestWithFirst(final Set<Path> before, final Path first) {
        final Set<Path> existing = new java.util.HashSet<>(before);
        existing.add(first);
        return this.newest(existing);
    }

    private static void requirePage(final Path file, final Item first) {
        final JsonArray slots = read(file).getFirst().getAsJsonArray("slots");
        if (slots.size() != 63
                || !slots.get(WARES[0])
                        .getAsJsonObject()
                        .get("itemId")
                        .getAsString()
                        .equals(
                                net.minecraft.core.registries.BuiltInRegistries.ITEM
                                        .getKey(first)
                                        .toString())
                || slots.get(NEXT_PAGE).getAsJsonObject().get("empty").getAsBoolean()) {
            throw new AssertionError("Incomplete or incorrect shop page: " + file);
        }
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
        final Inventory inventory = server.getPlayerList().getPlayers().getFirst().getInventory();
        inventory.setItem(0, new ItemStack(Items.IRON_SWORD));
        inventory.setItem(1, new ItemStack(Items.IRON_PICKAXE));
        inventory.setItem(2, new ItemStack(Items.BREAD, 12));
        inventory.setItem(9, new ItemStack(Items.EMERALD, 24));
        server.setRespawnData(
                LevelData.RespawnData.of(
                        level.dimension(), BlockPos.containing(STAND), 0.0F, 0.0F));
        for (final String command :
                List.of(
                        "gamemode survival @a",
                        "tp @a 0.5 -60 0.5 0 0",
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
