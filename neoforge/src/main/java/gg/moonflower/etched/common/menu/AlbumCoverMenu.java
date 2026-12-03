package gg.moonflower.etched.common.menu;

import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class AlbumCoverMenu extends AbstractContainerMenu {
    private final SimpleContainer records = new SimpleContainer(AlbumCoverItem.MAX_RECORDS);
    private final int coverSlot;
    private final ItemStack cover;

    public AlbumCoverMenu(int id, Inventory inventory) {
        this(id, inventory, -1);
    }

    public AlbumCoverMenu(int id, Inventory inventory, int coverSlot) {
        super(Etched.ALBUM_COVER_MENU.get(), id);
        this.coverSlot = coverSlot;
        this.cover = coverSlot < 0 ? ItemStack.EMPTY : inventory.getItem(coverSlot);
        if (coverSlot >= 0) {
            var stored = AlbumCoverItem.getRecords(cover);
            for (int i = 0; i < stored.size(); i++) records.setItem(i, stored.get(i));
            records.addListener(container -> AlbumCoverItem.setRecords(cover, records.getItems()));
        }

        for (int i = 0; i < records.getContainerSize(); i++) {
            addSlot(new Slot(records, i, 62 + i % 3 * 18, 17 + i / 3 * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) { return AlbumCoverItem.isValidRecord(stack); }

                @Override
                public int getMaxStackSize() { return 1; }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addInventorySlot(inventory, 9 + row * 9 + col, 8 + col * 18, 84 + row * 18);
        }
        for (int i = 0; i < 9; i++) addInventorySlot(inventory, i, 8 + 18 * i, 142);
    }

    private void addInventorySlot(Inventory inventory, int index, int x, int y) {
        addSlot(new Slot(inventory, index, x, y) {
            @Override
            public boolean mayPickup(Player player) { return !getItem().is(Etched.ALBUM_COVER.get()); }
        });
    }

    @Override
    public boolean stillValid(Player player) {
        return coverSlot < 0 || (player.getInventory().getItem(coverSlot) == cover && Etched.USE_ALBUM_COVER_MENU.get());
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (type == ClickType.SWAP && (Inventory.isHotbarSlot(button) || button == Inventory.SLOT_OFFHAND)
                && player.getInventory().getItem(button).is(Etched.ALBUM_COVER.get())) return;
        super.clicked(slot, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        ItemStack stack = slot.getItem();
        if (stack.isEmpty() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack original = stack.copy();
        int size = records.getContainerSize();
        if (index < size) {
            if (!moveItemStackTo(stack, size, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            if (!AlbumCoverItem.isValidRecord(stack)) return ItemStack.EMPTY;
            int empty = 0;
            while (empty < size && !records.getItem(empty).isEmpty()) empty++;
            if (empty == size) return ItemStack.EMPTY;
            records.setItem(empty, stack.split(1));
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (coverSlot >= 0 && AlbumCoverItem.getCoverStack(cover).isEmpty()) {
            records.getItems().stream().filter(stack -> !stack.isEmpty()).findFirst()
                    .ifPresent(first -> AlbumCoverItem.setCover(cover, first));
        }
    }
}
