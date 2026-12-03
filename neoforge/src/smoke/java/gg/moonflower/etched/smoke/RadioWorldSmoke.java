package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.block.RadioBlock;
import gg.moonflower.etched.common.blockentity.RadioBlockEntity;
import gg.moonflower.etched.neoforge.Etched;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class RadioWorldSmoke {
    static final BlockPos STOPPED = new BlockPos(10, 100, 2);
    static final BlockPos POWERED = STOPPED.east(4);
    static final String FIRST = "https://radio.example.invalid/first";
    static final String SECOND = "https://radio.example.invalid/second";

    static void craftAndPlace(ServerLevel level) {
        var player = FakePlayerFactory.getMinecraft(level);
        var menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(level, STOPPED));
        check(level.getServer().getAdvancements().get(ResourceLocation.parse("etched:recipes/decorations/radio")) != null,
                "missing recipe advancement");
        for (var pos : List.of(STOPPED, POWERED)) {
            level.getChunkAt(pos);
            level.removeBlock(pos, false);
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            var ingredients = List.of(Items.REDSTONE, Items.COPPER_INGOT, Items.REDSTONE,
                    Items.IRON_INGOT, Items.NOTE_BLOCK, Items.IRON_INGOT, Items.OAK_PLANKS, Items.BIRCH_PLANKS, Items.SPRUCE_PLANKS);
            for (int i = 0; i < ingredients.size(); i++) menu.getSlot(i + 1).set(ingredients.get(i).getDefaultInstance());
            menu.clicked(0, 0, ClickType.PICKUP, player);
            var result = menu.getCarried();
            check(result.is(Etched.RADIO_ITEM.get()) && result.getCount() == 1, "wrong crafting output");
            for (int i = 1; i <= 9; i++) check(!menu.getSlot(i).hasItem(), "unused crafting ingredient");
            menu.setCarried(ItemStack.EMPTY);
            var yaw = player.getYRot();
            try {
                player.setYRot(22.5F);
                var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, result, TableWorldSmoke.hit(pos.below()));
                check(Etched.RADIO_ITEM.get().place(context).consumesAction(), "placement failed");
            } finally {
                player.setYRot(yaw);
            }
            var radio = radio(level, pos);
            check(radio.getBlockState().getValue(RadioBlock.ROTATION) == 9, "wrong placement rotation");
            check(radio.getUrl() == null && !radio.isManuallyEnabled(), "new radio already configured");
            radio.setUrl(FIRST);
            checkState(level, pos, FIRST, true, true);
            level.removeBlock(pos.east(), false);
            checkState(level, pos, FIRST, true, false);
            radio.setUrl("");
            level.setBlockAndUpdate(pos.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            checkState(level, pos, FIRST, false, true);
            if (pos.equals(STOPPED)) level.removeBlock(pos.east(), false);
            else radio.setUrl(SECOND);
        }
        checkSaved(level, FIRST);
    }

    static void checkSaved(ServerLevel level, String stoppedUrl) {
        level.getChunkAt(STOPPED);
        level.getChunkAt(POWERED);
        checkState(level, STOPPED, stoppedUrl, false, false);
        checkState(level, POWERED, SECOND, true, true);
    }

    static void reopen(ServerLevel level) {
        checkSaved(level, FIRST);
        level.removeBlock(POWERED.east(), false);
        checkState(level, POWERED, SECOND, true, false);
        level.setBlockAndUpdate(POWERED.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(STOPPED.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.removeBlock(STOPPED.east(), false);
        checkSaved(level, FIRST);
    }

    static RadioBlockEntity radio(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof RadioBlockEntity radio) return radio;
        throw new AssertionError("Missing radio at " + pos);
    }

    static void checkState(Level level, BlockPos pos, String expectedUrl, boolean enabled, boolean powered) {
        var radio = radio(level, pos);
        check(expectedUrl.equals(radio.getUrl()) && radio.isManuallyEnabled() == enabled
                        && radio.getBlockState().getValue(RadioBlock.POWERED) == powered
                        && radio.isConfiguredAndEnabled() == (enabled && !powered), "wrong station or control state at " + pos);
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError("Radio: " + message);
    }
}
