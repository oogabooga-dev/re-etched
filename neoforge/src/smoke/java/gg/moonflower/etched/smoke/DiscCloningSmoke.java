package gg.moonflower.etched.smoke;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class DiscCloningSmoke {
    static void run(ServerLevel level, BarrelBlockEntity barrel, boolean reopen) {
        ItemStack vanilla = Items.MUSIC_DISC_CAT.getDefaultInstance();
        vanilla.set(DataComponents.CUSTOM_NAME, Component.literal("Именная пластинка"));
        ItemStack single = barrel.getItem(2);
        ItemStack album = barrel.getItem(3);
        if (!reopen) {
            ServerPlayer player = FakePlayerFactory.getMinecraft(level);
            ItemStack blank = barrel.getItem(1).copyWithCount(3);
            var menu = player.inventoryMenu;
            menu.getSlot(1).set(single.copy());
            check(!menu.getSlot(0).hasItem(), "disc alone");
            menu.getSlot(4).set(album.copy());
            check(!menu.getSlot(0).hasItem(), "two originals");
            menu.getSlot(4).set(blank.copy());
            menu.getSlot(2).set(Items.PAPER.getDefaultInstance());
            check(!menu.getSlot(0).hasItem(), "extra ingredient");
            menu.getSlot(2).set(ItemStack.EMPTY);
            menu.getSlot(1).set(blank.copy());
            check(!menu.getSlot(0).hasItem(), "two blanks");
            menu.getSlot(1).set(Items.DIRT.getDefaultInstance());
            check(!menu.getSlot(0).hasItem(), "unrelated item with blank");
            menu.getSlot(1).set(ItemStack.EMPTY);
            menu.getSlot(4).set(ItemStack.EMPTY);

            barrel.setItem(9, craft(player, single, blank, 1, 4));
            barrel.setItem(10, craft(player, album, blank, 4, 1));
            barrel.setItem(11, craft(player, vanilla, blank.copyWithCount(1), 3, 4));
            barrel.setChanged();
        }
        check(ItemStack.matches(single, barrel.getItem(9)), "single track copy");
        check(ItemStack.matches(album, barrel.getItem(10)), "album copy with all components");
        check(ItemStack.matches(vanilla, barrel.getItem(11)), "named vanilla copy");
    }

    private static ItemStack craft(ServerPlayer player, ItemStack original, ItemStack blank, int discSlot, int blankSlot) {
        var menu = player.inventoryMenu;
        menu.getSlot(discSlot).set(original.copy());
        menu.getSlot(blankSlot).set(blank.copy());
        check(ItemStack.matches(original, menu.getSlot(0).getItem()), "crafting preview");
        menu.clicked(0, 0, ClickType.PICKUP, player);
        ItemStack copy = menu.getCarried();
        check(ItemStack.matches(original, copy), "collected one complete copy");
        check(ItemStack.matches(original, menu.getSlot(discSlot).getItem()), "original returned to its slot");
        check(ItemStack.matches(blank.copyWithCount(blank.getCount() - 1), menu.getSlot(blankSlot).getItem()), "one blank consumed");
        check(menu.getSlot(0).hasItem() == (blank.getCount() > 1), "repeat craft availability");
        menu.setCarried(ItemStack.EMPTY);
        menu.getSlot(discSlot).set(ItemStack.EMPTY);
        menu.getSlot(blankSlot).set(ItemStack.EMPTY);
        return copy;
    }

    private static void check(boolean value, String detail) {
        if (!value) throw new AssertionError("Disc cloning: " + detail);
    }
}
