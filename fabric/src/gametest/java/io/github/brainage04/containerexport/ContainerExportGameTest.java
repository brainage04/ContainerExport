package io.github.brainage04.containerexport;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.JsonOps;
import io.github.brainage04.containerexport.mixin.ContainerScreenAccessMixin;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.GameTestRecorderEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

@SuppressWarnings("UnstableApiUsage")
public final class ContainerExportGameTest implements FabricClientGameTest {
    private static final int SETTLED_PAGE_TICKS = 20;
    private static final int SIDE_MOUSE_BUTTON = 4;

    @Override
    public void runTest(final ClientGameTestContext context) {
        if (GameTestRecorderEnvironment.isFilm()) {
            ContainerExportShowcase.film(context);
            return;
        }
        ClientGameTestServers.withDedicatedServer(
                context,
                "ContainerExport GameTest",
                server -> {
                    final BlockPos position =
                            server.computeOnServer(
                                    minecraftServer -> {
                                        final var player =
                                                minecraftServer
                                                        .getPlayerList()
                                                        .getPlayers()
                                                        .getFirst();
                                        player.setGameMode(GameType.SURVIVAL);
                                        final BlockPos pos = player.blockPosition().offset(2, 0, 0);
                                        player.level()
                                                .setBlock(pos, Blocks.CHEST.defaultBlockState(), 3);
                                        final ChestBlockEntity chest =
                                                (ChestBlockEntity)
                                                        player.level().getBlockEntity(pos);
                                        final ItemStack diamond = new ItemStack(Items.DIAMOND, 5);
                                        diamond.set(
                                                DataComponents.CUSTOM_NAME,
                                                Component.literal("Test Gem")
                                                        .withStyle(
                                                                ChatFormatting.GREEN,
                                                                ChatFormatting.BOLD));
                                        diamond.set(
                                                DataComponents.LORE,
                                                new ItemLore(
                                                        List.of(
                                                                Component.literal("Cost: 10 coins")
                                                                        .withStyle(
                                                                                ChatFormatting
                                                                                        .GOLD))));
                                        final CompoundTag custom = new CompoundTag();
                                        custom.putString("menu_entry", "gem");
                                        diamond.set(
                                                DataComponents.CUSTOM_DATA, CustomData.of(custom));
                                        chest.setItem(0, diamond);
                                        final ItemStack sword = new ItemStack(Items.IRON_SWORD);
                                        sword.setDamageValue(3);
                                        sword.enchant(
                                                minecraftServer
                                                        .registryAccess()
                                                        .lookupOrThrow(Registries.ENCHANTMENT)
                                                        .getOrThrow(Enchantments.UNBREAKING),
                                                2);
                                        sword.remove(DataComponents.ATTRIBUTE_MODIFIERS);
                                        chest.setItem(1, sword);
                                        player.getInventory()
                                                .setItem(9, new ItemStack(Items.APPLE, 4));
                                        player.openMenu(
                                                new SimpleMenuProvider(
                                                        (id, inventory, ignored) ->
                                                                ChestMenu.threeRows(
                                                                        id, inventory, chest),
                                                        Component.literal("Export / Test")
                                                                .withStyle(ChatFormatting.AQUA)));
                                        return pos;
                                    });
                    context.waitForScreen(ContainerScreen.class);
                    context.waitFor(
                            client ->
                                    client.player.containerMenu.getSlot(0).getItem().getCount()
                                            == 5);
                    final Path directory =
                            context.computeOnClient(
                                    client ->
                                            client.gameDirectory
                                                    .toPath()
                                                    .resolve("container-exports"));
                    checkKeyNames(context);
                    final Set<Path> before = files(directory, ".json");
                    context.getInput().pressKey(InputConstants.KEY_F8);
                    final Path exported = onlyNew(directory, ".json", before);
                    final JsonObject data = json(exported);
                    check(data.get("size").getAsInt() == 63, "all chest and player slots");
                    check(data.get("rows").getAsInt() == 3, "chest row count");
                    check(data.get("containerSize").getAsInt() == 27, "container size");
                    check(
                            data.get("playerInventorySize").getAsInt() == 36,
                            "player inventory size");
                    check(
                            data.get("menuType").getAsString().equals("minecraft:generic_9x3"),
                            "menu type");
                    check(
                            data.get("serverAddress").getAsString().startsWith("localhost:"),
                            "server address");
                    java.time.OffsetDateTime.parse(data.get("timestamp").getAsString());
                    check(
                            data.getAsJsonObject("title")
                                    .get("plain")
                                    .getAsString()
                                    .equals("Export / Test"),
                            "title text");
                    check(
                            data.getAsJsonObject("title").get("json").toString().contains("aqua"),
                            "title formatting");
                    check(
                            exported.getFileName()
                                    .toString()
                                    .matches("[0-9]{8}-[0-9]{6}-Export-Test(-[0-9]+)?\\.json"),
                            "safe filename");
                    final JsonArray slots = data.getAsJsonArray("slots");
                    final JsonObject gem = slots.get(0).getAsJsonObject();
                    check(gem.get("itemId").getAsString().equals("minecraft:diamond"), "item id");
                    check(gem.get("count").getAsInt() == 5, "item count");
                    check(
                            gem.get("inventory").getAsString().equals("container"),
                            "container ownership");
                    check(
                            gem.getAsJsonObject("displayName")
                                    .get("plain")
                                    .getAsString()
                                    .equals("Test Gem"),
                            "display name");
                    check(
                            gem.get("components").toString().contains("minecraft:custom_data"),
                            "full components");
                    check(
                            gem.get("componentPatch").toString().contains("green"),
                            "component formatting");
                    check(
                            slots.get(2).getAsJsonObject().get("empty").getAsBoolean(),
                            "explicit empty slot");
                    check(
                            slots.get(27)
                                    .getAsJsonObject()
                                    .get("inventory")
                                    .getAsString()
                                    .equals("player"),
                            "player ownership");
                    check(
                            slots.get(27)
                                    .getAsJsonObject()
                                    .get("itemId")
                                    .getAsString()
                                    .equals("minecraft:apple"),
                            "player item");
                    context.runOnClient(
                            client -> {
                                final var ops =
                                        client.getConnection()
                                                .registryAccess()
                                                .createSerializationContext(JsonOps.INSTANCE);
                                for (int index : new int[] {0, 1}) {
                                    final ItemStack decoded =
                                            ItemStack.CODEC
                                                    .parse(
                                                            ops,
                                                            slots.get(index)
                                                                    .getAsJsonObject()
                                                                    .get("stack"))
                                                    .getOrThrow();
                                    check(
                                            ItemStack.matches(
                                                    decoded,
                                                    client.player
                                                            .containerMenu
                                                            .getSlot(index)
                                                            .getItem()),
                                            "real ItemStack codec round trip " + index);
                                }
                                check(
                                        !client.options.advancedItemTooltips,
                                        "tooltip flag restored");
                                final var screen = (AbstractContainerScreen<?>) client.gui.screen();
                                for (boolean advanced : new boolean[] {false, true}) {
                                    client.options.advancedItemTooltips = advanced;
                                    try {
                                        final var actual =
                                                ((ContainerScreenAccessMixin) screen)
                                                        .containerexport$tooltip(
                                                                screen.getMenu()
                                                                        .getSlot(0)
                                                                        .getItem());
                                        final JsonArray recorded =
                                                gem.getAsJsonObject("tooltips")
                                                        .getAsJsonArray(
                                                                advanced ? "advanced" : "normal");
                                        check(
                                                recorded.size() == actual.size(),
                                                "tooltip line count");
                                        for (int i = 0; i < actual.size(); i++) {
                                            check(
                                                    recorded.get(i)
                                                            .getAsJsonObject()
                                                            .get("plain")
                                                            .getAsString()
                                                            .equals(actual.get(i).getString()),
                                                    "exact rendered tooltip line " + i);
                                            final var encoded =
                                                    net.minecraft.network.chat
                                                            .ComponentSerialization.CODEC
                                                            .encodeStart(ops, actual.get(i))
                                                            .getOrThrow();
                                            check(
                                                    recorded.get(i)
                                                            .getAsJsonObject()
                                                            .get("json")
                                                            .equals(encoded),
                                                    "exact tooltip JSON component " + i);
                                        }
                                    } finally {
                                        client.options.advancedItemTooltips = false;
                                    }
                                }
                            });
                    final double[] cursor =
                            context.computeOnClient(
                                    client -> {
                                        final var screen = client.gui.screen();
                                        return new double[] {
                                            (screen.width / 2 - 88 + 16)
                                                    * (double) client.getWindow().getScreenWidth()
                                                    / screen.width,
                                            (screen.height / 2 - 84 + 26)
                                                    * (double) client.getWindow().getScreenHeight()
                                                    / screen.height
                                        };
                                    });
                    context.getInput().setCursorPos(cursor[0], cursor[1]);
                    context.waitFor(
                            client ->
                                    ((ContainerScreenAccessMixin) client.gui.screen())
                                                            .containerexport$hoveredSlot()
                                                    != null
                                            && ((ContainerScreenAccessMixin) client.gui.screen())
                                                            .containerexport$hoveredSlot()
                                                            .index
                                                    == 0);
                    final Set<Path> sessionsBefore = files(directory, ".jsonl");
                    context.getInput().pressKey(InputConstants.KEY_F9);
                    final Path session = onlyNew(directory, ".jsonl", sessionsBefore);
                    final Path restarted;
                    context.getInput().pressKey(InputConstants.KEY_F9);
                    try {
                        final List<String> lines = Files.readAllLines(session);
                        check(lines.size() == 2, "hovered item append");
                        check(
                                JsonParser.parseString(lines.getFirst())
                                        .getAsJsonObject()
                                        .getAsJsonObject("slot")
                                        .get("itemId")
                                        .getAsString()
                                        .equals("minecraft:diamond"),
                                "hovered item identity");
                        Files.delete(session);
                        context.getInput().pressKey(InputConstants.KEY_F9);
                        restarted = onlyNew(directory, ".jsonl", sessionsBefore);
                        check(
                                json(restarted)
                                        .getAsJsonObject("slot")
                                        .get("itemId")
                                        .getAsString()
                                        .equals("minecraft:diamond"),
                                "first hovered item after deleting the session");
                        context.getInput().pressKey(InputConstants.KEY_F9);
                        check(Files.readAllLines(restarted).size() == 2, "resumed session append");
                    } catch (IOException e) {
                        throw new AssertionError(e);
                    }
                    final Set<Path> beforeEnable = files(directory, ".json");
                    context.getInput().pressKey(InputConstants.KEY_F10);
                    check(
                            json(onlyNew(directory, ".json", beforeEnable))
                                            .getAsJsonArray("slots")
                                            .get(0)
                                            .getAsJsonObject()
                                            .get("count")
                                            .getAsInt()
                                    == 5,
                            "enabling auto in a synchronized menu saves immediately");
                    final Set<Path> autoBefore = files(directory, ".json");
                    server.runOnServer(
                            minecraftServer ->
                                    minecraftServer
                                            .getPlayerList()
                                            .getPlayers()
                                            .getFirst()
                                            .containerMenu
                                            .sendAllDataToRemote());
                    server.runOnServer(
                            minecraftServer -> {
                                final var player =
                                        minecraftServer.getPlayerList().getPlayers().getFirst();
                                ((ChestBlockEntity) player.level().getBlockEntity(position))
                                        .getItem(0)
                                        .setCount(6);
                                player.containerMenu.broadcastChanges();
                            });
                    context.waitFor(
                            client ->
                                    client.player.containerMenu.getSlot(0).getItem().getCount()
                                            == 6);
                    context.waitTicks(5);
                    check(files(directory, ".json").equals(autoBefore), "no premature auto export");
                    context.waitFor(client -> files(directory, ".json").size() > autoBefore.size());
                    final Path automatic = onlyNew(directory, ".json", autoBefore);
                    check(
                            json(automatic)
                                            .getAsJsonArray("slots")
                                            .get(0)
                                            .getAsJsonObject()
                                            .get("count")
                                            .getAsInt()
                                    == 6,
                            "auto export uses final content");
                    final Set<Path> settled = files(directory, ".json");
                    context.waitTicks(SETTLED_PAGE_TICKS);
                    check(files(directory, ".json").equals(settled), "one export per settled page");
                    server.runOnServer(
                            minecraftServer -> {
                                final var player =
                                        minecraftServer.getPlayerList().getPlayers().getFirst();
                                ((ChestBlockEntity) player.level().getBlockEntity(position))
                                        .getItem(0)
                                        .setCount(7);
                                player.containerMenu.sendAllDataToRemote();
                            });
                    context.waitFor(
                            client ->
                                    client.player.containerMenu.getSlot(0).getItem().getCount()
                                            == 7);
                    check(
                            json(onlyNew(directory, ".json", settled))
                                            .getAsJsonArray("slots")
                                            .get(0)
                                            .getAsJsonObject()
                                            .get("count")
                                            .getAsInt()
                                    == 7,
                            "a complete replacement page exports on receipt");
                    context.waitTicks(SETTLED_PAGE_TICKS);
                    onlyNew(directory, ".json", settled);
                    // A server may reuse the menu id and send the slots well after the title.
                    final Set<Path> beforeReopen = files(directory, ".json");
                    server.runOnServer(
                            minecraftServer -> {
                                final var player =
                                        minecraftServer.getPlayerList().getPlayers().getFirst();
                                player.connection.send(
                                        new ClientboundOpenScreenPacket(
                                                player.containerMenu.containerId,
                                                player.containerMenu.getType(),
                                                Component.literal("Reopened")));
                                player.connection.send(
                                        new ClientboundContainerSetContentPacket(
                                                player.containerMenu.containerId,
                                                player.containerMenu.getStateId(),
                                                List.of(player.containerMenu.getSlot(0).getItem()),
                                                ItemStack.EMPTY));
                            });
                    context.waitFor(
                            client ->
                                    client.gui.screen() instanceof ContainerScreen screen
                                            && screen.getTitle().getString().equals("Reopened")
                                            && screen.getMenu().getSlot(0).getItem().getCount()
                                                    == 7);
                    context.waitTicks(SETTLED_PAGE_TICKS);
                    check(
                            files(directory, ".json").equals(beforeReopen),
                            "a short slot list must not export a partial menu");
                    server.runOnServer(
                            minecraftServer ->
                                    minecraftServer
                                            .getPlayerList()
                                            .getPlayers()
                                            .getFirst()
                                            .containerMenu
                                            .sendAllDataToRemote());
                    context.waitFor(client -> client.player.containerMenu.getSlot(1).hasItem());
                    final JsonObject reopened = json(onlyNew(directory, ".json", beforeReopen));
                    check(
                            reopened.getAsJsonArray("slots")
                                    .get(1)
                                    .getAsJsonObject()
                                    .get("itemId")
                                    .getAsString()
                                    .equals("minecraft:iron_sword"),
                            "the first complete update is saved directly");
                    final Set<Path> beforeEmpty = files(directory, ".json");
                    server.runOnServer(
                            minecraftServer -> {
                                final var player =
                                        minecraftServer.getPlayerList().getPlayers().getFirst();
                                ((ChestBlockEntity) player.level().getBlockEntity(position))
                                        .clearContent();
                                player.containerMenu.sendAllDataToRemote();
                            });
                    context.waitFor(client -> !client.player.containerMenu.getSlot(0).hasItem());
                    final JsonArray empty =
                            json(onlyNew(directory, ".json", beforeEmpty)).getAsJsonArray("slots");
                    for (int i = 0; i < 27; i++) {
                        check(
                                empty.get(i).getAsJsonObject().get("empty").getAsBoolean(),
                                "an authoritative empty chest still exports");
                    }
                    final Set<Path> afterPages = files(directory, ".json");
                    context.getInput().pressKey(InputConstants.KEY_F10);
                    context.getInput().pressKey(InputConstants.KEY_ESCAPE);
                    context.waitForScreen(null);
                    context.getInput().pressKey(InputConstants.KEY_ESCAPE);
                    context.waitForScreen(PauseScreen.class);
                    context.getInput().pressKey(InputConstants.KEY_F8);
                    context.getInput().pressKey(InputConstants.KEY_F9);
                    context.getInput().pressKey(InputConstants.KEY_F10);
                    check(files(directory, ".json").equals(afterPages), "no pause menu export");
                    check(
                            onlyNew(directory, ".jsonl", sessionsBefore).equals(restarted),
                            "no new session from the pause menu");
                    try {
                        check(Files.readAllLines(restarted).size() == 2, "no pause menu append");
                    } catch (IOException e) {
                        throw new AssertionError(e);
                    }
                    context.getInput().pressKey(InputConstants.KEY_ESCAPE);
                    context.waitForScreen(null);
                    context.getInput().pressKey(options -> options.keyInventory);
                    context.waitForScreen(InventoryScreen.class);
                    context.waitTicks(SETTLED_PAGE_TICKS);
                    check(
                            files(directory, ".json").equals(afterPages),
                            "F10 on the pause menu leaves auto-export off");
                    context.getInput().pressKey(InputConstants.KEY_F8);
                    final JsonObject inventory = json(onlyNew(directory, ".json", afterPages));
                    check(
                            inventory.get("menuType").isJsonNull(),
                            "unregistered player inventory menu");
                    check(
                            inventory.get("size").getAsInt() == 46,
                            "player inventory screen exported");
                    final Set<Path> beforeInventoryAuto = files(directory, ".json");
                    context.getInput().pressKey(InputConstants.KEY_F10);
                    onlyNew(directory, ".json", beforeInventoryAuto);
                    final Set<Path> beforeInventoryUpdate = files(directory, ".json");
                    context.runOnClient(
                            client ->
                                    client.player
                                            .getInventory()
                                            .setItem(9, new ItemStack(Items.APPLE, 6)));
                    context.waitTicks(SETTLED_PAGE_TICKS);
                    final JsonObject updated =
                            json(onlyNew(directory, ".json", beforeInventoryUpdate))
                                    .getAsJsonArray("slots")
                                    .get(9)
                                    .getAsJsonObject();
                    check(
                            updated.get("itemId").getAsString().equals("minecraft:apple")
                                    && updated.get("count").getAsInt() == 6,
                            "auto export tracks local player inventory screen changes");
                    context.getInput().pressKey(InputConstants.KEY_F10);
                    // Rebinding must affect the input path, not just the Controls display.
                    for (InputConstants.Key key :
                            List.of(
                                    InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F7),
                                    InputConstants.Type.MOUSE.getOrCreate(SIDE_MOUSE_BUTTON))) {
                        context.runOnClient(client -> ContainerExport.EXPORT.setKey(key));
                        final Set<Path> reboundBefore = files(directory, ".json");
                        context.getInput().pressKey(key);
                        onlyNew(directory, ".json", reboundBefore);
                    }
                    context.runOnClient(
                            client ->
                                    ContainerExport.EXPORT.setKey(
                                            ContainerExport.EXPORT.getDefaultKey()));
                    context.getInput().pressKey(InputConstants.KEY_ESCAPE);
                    context.waitForScreen(null);
                    context.getInput().pressKey(InputConstants.KEY_F8);
                    ClientGameTestCommands.awaitChat(
                            context,
                            "[ContainerExport] Exported 63 slots to ",
                            "[ContainerExport] Exported 1 slot to ",
                            "[ContainerExport] Auto-Export is now On.",
                            "[ContainerExport] Auto-Export is now Off.",
                            "[ContainerExport] Open a container or inventory screen first");
                });
    }

    private static Set<Path> files(final Path directory, final String extension) {
        if (!Files.exists(directory)) {
            return Set.of();
        }
        try (var paths = Files.list(directory)) {
            return paths.filter(path -> path.getFileName().toString().endsWith(extension))
                    .collect(Collectors.toSet());
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static Path onlyNew(
            final Path directory, final String extension, final Set<Path> before) {
        final Set<Path> added = new HashSet<>(files(directory, extension));
        added.removeAll(before);
        check(added.size() == 1, "exactly one new " + extension + " export, got " + added);
        return added.iterator().next();
    }

    private static JsonObject json(final Path file) {
        try {
            return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void checkKeyNames(final ClientGameTestContext context) {
        for (final String name :
                context.computeOnClient(
                        client ->
                                Stream.of(client.options.keyMappings)
                                        .map(KeyMapping::getName)
                                        .filter(key -> key.startsWith("key.containerexport."))
                                        .map(I18n::get)
                                        .toList())) {
            check(
                    Stream.of(name.split("[ -]"))
                            .allMatch(word -> Character.isUpperCase(word.charAt(0))),
                    "the game writes the names of keys with capitals: " + name);
        }
    }

    private static void check(final boolean condition, final String description) {
        if (!condition) {
            throw new AssertionError(description);
        }
    }
}
