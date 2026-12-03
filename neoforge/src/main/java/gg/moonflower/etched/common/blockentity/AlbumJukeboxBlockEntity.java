package gg.moonflower.etched.common.blockentity;

import gg.moonflower.etched.client.AlbumJukeboxPlayback;
import gg.moonflower.etched.common.block.AlbumJukeboxBlock;
import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.common.menu.AlbumJukeboxMenu;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class AlbumJukeboxBlockEntity extends RandomizableContainerBlockEntity implements WorldlyContainer {
    private static final int[] SLOTS = {0, 1, 2, 3, 4, 5, 6, 7, 8};
    private NonNullList<ItemStack> items = NonNullList.withSize(SLOTS.length, ItemStack.EMPTY);

    public AlbumJukeboxBlockEntity(BlockPos pos, BlockState state) {
        super(Etched.ALBUM_JUKEBOX_BE.get(), pos, state);
    }

    @Override
    public int getContainerSize() { return SLOTS.length; }

    @Override
    public int getMaxStackSize() { return 1; }

    @Override
    protected NonNullList<ItemStack> getItems() { return items; }

    @Override
    protected void setItems(NonNullList<ItemStack> items) { this.items = items; }

    @Override
    protected Component getDefaultName() { return Component.translatable("container.etched.album_jukebox"); }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new AlbumJukeboxMenu(id, inventory, this);
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf data) {
        data.writeBlockPos(worldPosition);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(SLOTS.length, ItemStack.EMPTY);
        if (!tryLoadLootTable(tag)) ContainerHelper.loadAllItems(tag, items, registries);
        if (level != null && level.isClientSide) AlbumJukeboxPlayback.inventoryChanged(this);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) AlbumJukeboxPlayback.inventoryChanged(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return ContainerHelper.saveAllItems(new CompoundTag(), items, registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!trySaveLootTable(tag)) ContainerHelper.saveAllItems(tag, items, registries);
    }

    @Override
    public int[] getSlotsForFace(Direction side) { return SLOTS; }

    public static boolean acceptsRecord(ItemStack stack) {
        return AlbumCoverItem.isValidRecord(stack) || !AlbumCoverItem.getRecords(stack).isEmpty();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) { return acceptsRecord(stack); }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return true; }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        var stack = super.removeItemNoUpdate(slot);
        if (!stack.isEmpty()) setChanged();
        return stack;
    }

    @Override
    public void clearContent() {
        super.clearContent();
        setChanged();
    }

    @Override
    public void setChanged() {
        if (level != null && !level.isClientSide && level.getBlockEntity(worldPosition) == this) {
            var state = getBlockState();
            boolean hasRecord = items.stream().anyMatch(stack -> !stack.isEmpty());
            if (state.getValue(AlbumJukeboxBlock.HAS_RECORD) != hasRecord) {
                level.setBlock(worldPosition, state.setValue(AlbumJukeboxBlock.HAS_RECORD, hasRecord), Block.UPDATE_ALL);
            } else {
                level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
            }
        }
        super.setChanged();
    }
}
