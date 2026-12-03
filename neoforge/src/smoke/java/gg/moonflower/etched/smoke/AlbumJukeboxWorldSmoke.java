package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.block.AlbumJukeboxBlock;
import gg.moonflower.etched.common.blockentity.AlbumJukeboxBlockEntity;
import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.neoforge.Etched;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class AlbumJukeboxWorldSmoke {
    static final BlockPos POS = new BlockPos(8, 100, 6);

    private static ItemStack record(ServerLevel level, int slot) {
        var barrel = TableWorldSmoke.barrel(level);
        var item = switch (slot % 3) {
            case 0 -> Items.MUSIC_DISC_CAT.getDefaultInstance();
            case 1 -> barrel.getItem(3).copy();
            default -> {
                var cover = Etched.ALBUM_COVER.toStack();
                AlbumCoverItem.setRecords(cover, List.of(barrel.getItem(2), barrel.getItem(3)));
                AlbumCoverItem.setCover(cover, barrel.getItem(3));
                yield cover;
            }
        };
        item.set(DataComponents.CUSTOM_NAME, Component.literal("Album jukebox slot " + slot));
        return item;
    }

    static void craftAndFill(ServerLevel level) {
        var dust = Items.REDSTONE.getDefaultInstance();
        var input = CraftingInput.of(3, 3, List.of(dust, Items.REPEATER.getDefaultInstance(), dust,
                dust, Items.JUKEBOX.getDefaultInstance(), dust, dust, Items.CHEST.getDefaultInstance(), dust));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        var crafted = recipe.value().assemble(input, level.registryAccess());
        check(crafted.is(Etched.ALBUM_JUKEBOX_ITEM.get()) && crafted.getCount() == 1, "crafting result");

        level.getChunkAt(POS);
        if (level.getBlockEntity(POS) instanceof AlbumJukeboxBlockEntity previous) previous.clearContent();
        level.setBlockAndUpdate(POS, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(POS.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(POS.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        var player = FakePlayerFactory.getMinecraft(level);
        var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, crafted, TableWorldSmoke.hit(POS.below()));
        check(Etched.ALBUM_JUKEBOX_ITEM.get().place(context).consumesAction(), "placement");
        var state = level.getBlockState(POS);
        check(state.is(Etched.ALBUM_JUKEBOX.get()) && !state.getValue(AlbumJukeboxBlock.HAS_RECORD)
                && state.getValue(AlbumJukeboxBlock.POWERED)
                && state.getValue(AlbumJukeboxBlock.FACING) == context.getHorizontalDirection().getOpposite(), "placed state");
        level.removeBlock(POS.east(), false);
        check(!level.getBlockState(POS).getValue(AlbumJukeboxBlock.POWERED), "power off");

        var box = (AlbumJukeboxBlockEntity) level.getBlockEntity(POS);
        check(box.getContainerSize() == 9 && box.getMaxStackSize() == 1, "capacity");
        for (var rejected : List.of(Etched.BLANK_MUSIC_DISC.toStack(), Etched.ALBUM_COVER.toStack(), dust)) {
            check(ItemStack.matches(rejected, HopperBlockEntity.addItem(null, box, rejected.copy(), Direction.UP))
                    && box.isEmpty(), "reject non-playable item");
        }
        for (int i = 0; i < 9; i++) {
            check(HopperBlockEntity.addItem(null, box, record(level, i), Direction.UP).isEmpty(), "insert slot " + i);
        }
        check(level.getBlockState(POS).getAnalogOutputSignal(level, POS) == 15, "full comparator");
        var extra = record(level, 9);
        check(ItemStack.matches(extra, HopperBlockEntity.addItem(null, box, extra.copy(), Direction.UP)), "tenth disc");
        check(ItemStack.matches(box.removeItemNoUpdate(3), record(level, 3)), "remove slot 3");
        check(ItemStack.matches(box.removeItem(6, 1), record(level, 6)), "remove slot 6");
        checkSaved(level);
    }

    static void checkSaved(ServerLevel level) {
        checkSlots(level, new int[]{0, 1, 2, -1, 4, 5, -1, 7, 8});
    }

    static void checkMenuEdits(ServerLevel level) {
        checkSlots(level, new int[]{2, 1, -1, 0, 4, 5, -1, 7, 8});
    }

    private static void checkSlots(ServerLevel level, int[] sourceSlots) {
        level.getChunkAt(POS);
        var state = level.getBlockState(POS);
        check(state.is(Etched.ALBUM_JUKEBOX.get()) && state.getValue(AlbumJukeboxBlock.HAS_RECORD)
                && !state.getValue(AlbumJukeboxBlock.POWERED) && state.getAnalogOutputSignal(level, POS) == 11, "saved state");
        var box = (AlbumJukeboxBlockEntity) level.getBlockEntity(POS);
        for (int i = 0; i < 9; i++) {
            var expected = sourceSlots[i] < 0 ? ItemStack.EMPTY : record(level, sourceSlots[i]);
            check(ItemStack.matches(expected, box.getItem(i)), "saved slot " + i);
        }
    }

    static void breakAndCheckDrops(ServerLevel level) {
        checkMenuEdits(level);
        var expected = new ArrayList<ItemStack>();
        expected.add(Etched.ALBUM_JUKEBOX_ITEM.toStack());
        var box = (AlbumJukeboxBlockEntity) level.getBlockEntity(POS);
        for (int i = 0; i < box.getContainerSize(); i++) {
            if (!box.getItem(i).isEmpty()) expected.add(box.getItem(i).copy());
        }
        check(level.destroyBlock(POS, true), "break block");
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(POS).inflate(1.0));
        check(drops.size() == expected.size(), "number of dropped items: " + drops.size());
        for (var stack : expected) {
            check(drops.stream().filter(drop -> ItemStack.matches(stack, drop.getItem())).count() == 1,
                    "exactly one matching drop for " + stack.getHoverName().getString());
        }
    }

    private static void check(boolean value, String detail) {
        if (!value) throw new AssertionError("Album jukebox: " + detail);
    }
}
