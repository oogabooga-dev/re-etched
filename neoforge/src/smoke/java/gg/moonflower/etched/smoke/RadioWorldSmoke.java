package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.block.RadioBlock;
import gg.moonflower.etched.common.blockentity.RadioBlockEntity;
import gg.moonflower.etched.neoforge.Etched;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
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
    private static final BlockPos PORTAL_POS = POWERED.south(3);
    static final String FIRST = "https://192.0.2.1/first";
    static final String SECOND = "https://192.0.2.1/second";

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
        checkPortalRadio(level);
        checkSaved(level, FIRST);
    }

    private static void checkPortalRadio(ServerLevel level) {
        var player = FakePlayerFactory.getMinecraft(level);
        level.setBlockAndUpdate(PORTAL_POS.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(PORTAL_POS, Etched.RADIO.get().defaultBlockState());
        var radio = radio(level, PORTAL_POS);
        radio.setUrl(FIRST);
        var cake = new ItemStack(Items.CAKE, 2);
        var state = level.getBlockState(PORTAL_POS);
        var hit = TableWorldSmoke.hit(PORTAL_POS);
        check(state.useItemOn(cake, level, player, InteractionHand.MAIN_HAND, hit).consumesAction(), "cake interaction");
        state = level.getBlockState(PORTAL_POS);
        check(state.getValue(RadioBlock.PORTAL) && cake.getCount() == 1 && radio == radio(level, PORTAL_POS)
                && FIRST.equals(radio.getUrl()), "cake must preserve the configured radio");
        check(state.getBlock().getCloneItemStack(level, PORTAL_POS, state).is(Etched.PORTAL_RADIO_ITEM.get()),
                "portal radio pick block");
        var drops = Block.getDrops(state, level, PORTAL_POS, radio);
        check(drops.size() == 1 && drops.getFirst().is(Etched.PORTAL_RADIO_ITEM.get()), "portal radio drop");
        radio.setUrl("");
        var pos = PORTAL_POS.east();
        level.removeBlock(pos, false);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var placement = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, drops.getFirst(), TableWorldSmoke.hit(pos.below()));
        check(Etched.PORTAL_RADIO_ITEM.get().place(placement).consumesAction() && level.getBlockState(pos).getValue(RadioBlock.PORTAL),
                "place dropped portal radio");

        var stack = Etched.RADIO_ITEM.toStack(3);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Portal test"));
        var dropped = new ItemEntity(level, pos.getX(), pos.getY() + 2, pos.getZ(), stack);
        level.addFreshEntity(dropped);
        var nether = level.getServer().getLevel(Level.NETHER);
        var moved = dropped.changeDimension(new DimensionTransition(nether, dropped.position(), Vec3.ZERO, 0, 0, DimensionTransition.DO_NOTHING));
        check(moved instanceof ItemEntity item && ItemStack.matches(item.getItem(), stack.transmuteCopy(Etched.PORTAL_RADIO_ITEM.get())),
                "dropped radio keeps count and components in the Nether");
        moved.discard();
    }

    static void checkSaved(ServerLevel level, String stoppedUrl) {
        level.getChunkAt(STOPPED);
        level.getChunkAt(POWERED);
        check(level.getBlockState(PORTAL_POS).getValue(RadioBlock.PORTAL), "saved portal variant");
        checkState(level, PORTAL_POS, FIRST, false, false);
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
