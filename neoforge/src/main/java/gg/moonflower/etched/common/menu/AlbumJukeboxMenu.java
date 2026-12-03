package gg.moonflower.etched.common.menu;

import gg.moonflower.etched.common.blockentity.AlbumJukeboxBlockEntity;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class AlbumJukeboxMenu extends AbstractContainerMenu {
    private static final int RECORD_SLOTS = 9;
    private final Container records;

    private final BlockPos pos;

    public AlbumJukeboxMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(id, inventory, new SimpleContainer(RECORD_SLOTS), data.readBlockPos());
    }

    public AlbumJukeboxMenu(int id, Inventory inventory, AlbumJukeboxBlockEntity box) {
        this(id, inventory, box, box.getBlockPos());
    }

    private AlbumJukeboxMenu(int id, Inventory inventory, Container records, BlockPos pos) {
        super(Etched.ALBUM_JUKEBOX_MENU.get(), id);
        checkContainerSize(records, RECORD_SLOTS);
        this.records = records;
        this.pos = pos;
        records.startOpen(inventory.player);
        for (int i = 0; i < RECORD_SLOTS; i++) {
            addSlot(new Slot(records, i, 62 + i % 3 * 18, 17 + i / 3 * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) { return AlbumJukeboxBlockEntity.acceptsRecord(stack); }

                @Override
                public int getMaxStackSize() { return 1; }
            });
        }
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, 9 + i, 8 + i % 9 * 18, 84 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, 8 + i * 18, 142));
    }

    public BlockPos pos() { return pos; }

    @Override
    public boolean stillValid(Player player) { return records.stillValid(player); }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack original = stack.copy();
        if (index < RECORD_SLOTS) {
            if (!moveItemStackTo(stack, RECORD_SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, RECORD_SLOTS, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        records.stopOpen(player);
    }
}
