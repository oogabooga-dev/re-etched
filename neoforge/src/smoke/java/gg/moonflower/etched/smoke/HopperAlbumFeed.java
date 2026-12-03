package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;

/** A ticking side hopper feeds two distinct covers into the same jukebox. Server thread only. */
final class HopperAlbumFeed {
    private final ServerLevel level;
    private final JukeboxBlockEntity jukebox;
    private final HopperBlockEntity hopper;
    private final ItemStack silentCover = Etched.ALBUM_COVER.toStack();
    private final ItemStack album;
    private long occupiedSince = -1;

    HopperAlbumFeed(ServerLevel level, BlockPos pos, ItemStack album) {
        this.level = level;
        this.album = album.copy();
        jukebox = (JukeboxBlockEntity) level.getBlockEntity(pos);
        if (!jukebox.isEmpty()) throw new AssertionError("Jukebox already occupied before hopper test");
        var hopperPos = pos.east();
        level.setBlockAndUpdate(hopperPos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.WEST));
        hopper = (HopperBlockEntity) level.getBlockEntity(hopperPos);
        AlbumCoverItem.setCover(silentCover, TableWorldSmoke.barrel(level).getItem(8));
        hopper.setItem(0, silentCover.copy());
        hopper.setItem(1, album.copy());
        hopper.setChanged();
    }

    boolean releaseAfterBlockedTransfers() {
        if (jukebox.isEmpty() && occupiedSince < 0) return false;
        if (!ItemStack.matches(jukebox.getTheItem(), silentCover) || !hopper.getItem(0).isEmpty()
                || !ItemStack.matches(hopper.getItem(1), album) || jukebox.getSongPlayer().isPlaying()
                || !hopper.getBlockState().getValue(HopperBlock.ENABLED) || jukebox.canPlaceItem(0, album)) {
            throw new AssertionError("Enabled hopper failed to retain the waiting album beside the occupied jukebox");
        }
        long tick = hopper.getLastUpdateTime();
        if (occupiedSince < 0) occupiedSince = tick;
        if (tick - occupiedSince < 2 * HopperBlockEntity.MOVE_ITEM_SPEED) return false;

        var returned = jukebox.removeTheItem();
        if (!ItemStack.matches(returned, silentCover)) throw new AssertionError("First cover changed during transfer");
        TableWorldSmoke.barrel(level).setItem(16, returned);
        return true;
    }

    void checkTransferred() {
        if (!hopper.isEmpty() || !ItemStack.matches(jukebox.getTheItem(), album)
                || !ItemStack.matches(TableWorldSmoke.barrel(level).getItem(16), silentCover)) {
            throw new AssertionError("Hopper transfer lost, duplicated or changed a cover");
        }
        level.removeBlock(hopper.getBlockPos(), false);
    }
}
