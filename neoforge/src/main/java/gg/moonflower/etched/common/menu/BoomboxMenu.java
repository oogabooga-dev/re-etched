package gg.moonflower.etched.common.menu;

import gg.moonflower.etched.common.item.BoomboxItem;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * @author Ocelot
 */
public class BoomboxMenu extends AbstractContainerMenu {
    private final int boomboxSlot;
    private final ItemStack boombox;

    public BoomboxMenu(int id, Inventory inventory) {
        this(id, inventory, -1);
    }

    public BoomboxMenu(int id, Inventory inventory, int boomboxSlot) {
        super(Etched.BOOMBOX_MENU.get(), id);
        this.boomboxSlot = boomboxSlot;
        var record = new SimpleContainer(1);
        boombox = boomboxSlot < 0 ? ItemStack.EMPTY : inventory.getItem(boomboxSlot);
        if (boomboxSlot >= 0) {
            record.setItem(0, BoomboxItem.getRecord(boombox));
            record.addListener(container -> BoomboxItem.setRecord(boombox, container.getItem(0)));
        }
        addSlot(new Slot(record, 0, 80, 20) {
            @Override
            public boolean mayPlace(ItemStack stack) { return BoomboxItem.accepts(stack); }

            @Override
            public int getMaxStackSize() { return 1; }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addInventorySlot(inventory, 9 + row * 9 + col, 8 + col * 18, 51 + row * 18);
        }
        for (int i = 0; i < 9; i++) addInventorySlot(inventory, i, 8 + i * 18, 109);
    }

    private void addInventorySlot(Inventory inventory, int index, int x, int y) {
        addSlot(new Slot(inventory, index, x, y) {
            @Override
            public boolean mayPickup(Player player) { return !getItem().is(Etched.BOOMBOX.get()); }
        });
    }

    @Override
    public boolean stillValid(Player player) {
        return boomboxSlot < 0 || (player.getInventory().getItem(boomboxSlot) == boombox && Etched.USE_BOOMBOX_MENU.get());
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (type == ClickType.SWAP && (Inventory.isHotbarSlot(button) || button == Inventory.SLOT_OFFHAND)
                && player.getInventory().getItem(button).is(Etched.BOOMBOX.get())) return;
        super.clicked(slot, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        ItemStack stack = slot.getItem();
        if (stack.isEmpty() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack original = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            var record = getSlot(0);
            if (record.hasItem() || !record.mayPlace(stack)) return ItemStack.EMPTY;
            record.setByPlayer(stack.split(1));
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
