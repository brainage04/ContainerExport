package io.github.brainage04.containerexport;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestMouse;
import io.github.brainage04.minecraftmodconventions.ClientGameTestPlayerActions;
import io.github.brainage04.minecraftmodconventions.GalleryKit;
import io.github.brainage04.minecraftmodconventions.GalleryView;
import io.github.brainage04.minecraftmodconventions.NaturalGallery;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Takes the three store pictures of ContainerExport, each in another place. */
@SuppressWarnings("UnstableApiUsage") // Fabric marks its client GameTest API experimental
public final class ContainerExportGallery implements FabricClientGameTest {
    // The places are picked for the clearing-frozen-peak-ring world in gallery-worlds.json.
    private static final GalleryView PLAINS = new GalleryView(104.5D, 93.0D, 0.5D, -16.0F, 12.0F);
    private static final GalleryView MEADOW =
            new GalleryView(-1903.5D, 94.0D, 1704.5D, 96.4F, 12.0F);
    private static final GalleryView HILLTOP =
            new GalleryView(-10.5D, 120.0D, -290.5D, 131.6F, 12.0F);

    private static final double SHOPKEEPER_DISTANCE = 2.5D;
    private static final double FACE_HEIGHT = 1.55D;
    private static final int HOVER_TICKS = 6;

    @Override
    public void runTest(final ClientGameTestContext context) {
        ContainerExportShowcase.registerShop();
        // film-setting: nothing may attack the viewer while a menu is open
        NaturalGallery.run(
                context, Difficulty.PEACEFUL, _ -> PLAINS, ContainerExportGallery::takePictures);
    }

    private static void takePictures(final NaturalGallery gallery) {
        final ClientGameTestContext context = gallery.context();
        final ContainerExportShowcase shop =
                new ContainerExportShowcase(context, gallery.server());
        if (gallery.wants("01-export-any-menu")) {
            arriveAtShop(gallery, PLAINS);
            shop.visitShop();
            shop.press(InputConstants.KEY_F8);
            ClientGameTestCommands.awaitChat(context, "Exported 63 slots to");
            shop.pointAt(ContainerExportShowcase.WARES[2]);
            gallery.capture("01-export-any-menu");
            shop.leave();
        }
        if (gallery.wants("02-open-the-file-from-the-chat")) {
            arriveAtShop(gallery, MEADOW);
            shop.visitShop();
            shop.press(InputConstants.KEY_F8);
            ClientGameTestCommands.awaitChat(context, "Exported 63 slots to");
            shop.leave();
            context.getInput().pressKey(options -> options.keyChat);
            context.waitForScreen(ChatScreen.class);
            ClientGameTestMouse.glideTo(
                    context, context.computeOnClient(ContainerExportShowcase::folderLink));
            context.waitTicks(HOVER_TICKS);
            gallery.capture("02-open-the-file-from-the-chat");
            shop.leave();
        }
        if (gallery.wants("03-your-own-keys")) {
            gallery.arrive(HILLTOP, kit(), _ -> {});
            shop.openKeyBinds();
            gallery.capture("03-your-own-keys");
            context.setScreen(() -> null);
        }
    }

    private static void arriveAtShop(final NaturalGallery gallery, final GalleryView view) {
        final Direction ahead = Direction.fromYRot(view.yaw());
        final BlockPos feet = BlockPos.containing(view.position());
        final Vec3 shopkeeper = view.at(SHOPKEEPER_DISTANCE, 0.0D, 0.0D);
        gallery.arrive(
                view,
                kit(),
                viewer -> {
                    final ServerLevel level = viewer.level();
                    for (final int side : new int[] {-2, 2}) {
                        final BlockPos barrel =
                                feet.relative(ahead, 4).relative(ahead.getClockWise(), side);
                        level.setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState());
                        level.setBlockAndUpdate(barrel.above(), Blocks.LANTERN.defaultBlockState());
                    }
                    final Villager villager =
                            EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
                    final float yaw = GalleryView.yawTowards(shopkeeper, view.position());
                    villager.snapTo(shopkeeper.x, shopkeeper.y, shopkeeper.z, yaw, 0.0F);
                    villager.setYBodyRot(yaw);
                    villager.setYHeadRot(yaw);
                    villager.setNoAi(true);
                    level.addFreshEntity(villager);
                });
        ClientGameTestPlayerActions.lookAt(
                gallery.context(), shopkeeper.add(0.0D, FACE_HEIGHT, 0.0D));
    }

    private static GalleryKit kit() {
        return GalleryKit.wearing(
                        Items.IRON_HELMET,
                        Items.DIAMOND_CHESTPLATE,
                        Items.IRON_LEGGINGS,
                        Items.DIAMOND_BOOTS)
                .hotbar(
                        new ItemStack(Items.DIAMOND_SWORD),
                        new ItemStack(Items.IRON_AXE),
                        new ItemStack(Items.IRON_SHOVEL),
                        new ItemStack(Items.DIAMOND_PICKAXE),
                        new ItemStack(Items.BREAD, 23),
                        new ItemStack(Items.GOLDEN_APPLE, 3),
                        new ItemStack(Items.LAVA_BUCKET),
                        new ItemStack(Items.COBBLESTONE, 52),
                        new ItemStack(Items.WATER_BUCKET))
                .vitals(18.0F, 17, 14, 0.4F, 0.0F);
    }
}
