package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.neoforge.Etched;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class GrindstoneSmoke {
    static final int TOP_RESULT = 14;
    private static final int BOTTOM_RESULT = 15;

    static void run(ServerLevel level, BarrelBlockEntity barrel, boolean reopen) {
        ItemStack plain = Etched.ALBUM_COVER.toStack();
        plain.set(DataComponents.CUSTOM_NAME, Component.literal("Архив записей"));
        AlbumCoverItem.setRecords(plain, List.of(barrel.getItem(2), barrel.getItem(3)));
        if (!reopen) {
            ItemStack decorated = plain.copy();
            AlbumCoverItem.setCover(decorated, Items.MUSIC_DISC_CAT.getDefaultInstance());
            ServerPlayer player = FakePlayerFactory.getMinecraft(level);
            var menu = new GrindstoneMenu(1, player.getInventory(), ContainerLevelAccess.create(level, barrel.getBlockPos()));
            check(!menu.getSlot(0).mayPlace(plain) && !menu.getSlot(1).mayPlace(plain), "plain cover");
            barrel.setItem(TOP_RESULT, takeResult(menu, player, 0, decorated, plain));
            barrel.setItem(BOTTOM_RESULT, takeResult(menu, player, 1, decorated, plain));

            ItemStack empty = Etched.ALBUM_COVER.toStack();
            AlbumCoverItem.setCover(empty, Items.MUSIC_DISC_CAT.getDefaultInstance());
            takeResult(menu, player, 0, empty, Etched.ALBUM_COVER.toStack());
            menu.getSlot(0).set(decorated.copy());
            menu.getSlot(1).set(decorated.copy());
            check(!menu.getSlot(2).hasItem(), "two decorated covers");

            ItemStack pick = Items.IRON_PICKAXE.getDefaultInstance();
            pick.setDamageValue(180);
            menu.getSlot(0).set(pick.copy());
            check(!menu.getSlot(2).hasItem(), "mixed inputs");
            menu.getSlot(1).set(pick.copy());
            ItemStack repaired = menu.getSlot(2).getItem();
            check(repaired.is(Items.IRON_PICKAXE) && repaired.getDamageValue() < pick.getDamageValue(), "vanilla repair");
            barrel.setChanged();
        }
        check(ItemStack.matches(plain, barrel.getItem(TOP_RESULT)) && ItemStack.matches(plain, barrel.getItem(BOTTOM_RESULT)),
                "persisted results retain name, both discs and their components in order");
    }

    private static ItemStack takeResult(GrindstoneMenu menu, ServerPlayer player, int slot, ItemStack decorated, ItemStack expected) {
        menu.setCarried(decorated.copy());
        menu.clicked(slot, 0, ClickType.PICKUP, player);
        check(menu.getCarried().isEmpty() && ItemStack.matches(decorated, menu.getSlot(slot).getItem()), "input before take");
        check(ItemStack.matches(expected, menu.getSlot(2).getItem()), "preview");
        menu.clicked(2, 0, ClickType.PICKUP, player);
        ItemStack result = menu.getCarried();
        check(ItemStack.matches(expected, result), "collected cover");
        check(!menu.getSlot(0).hasItem() && !menu.getSlot(1).hasItem() && !menu.getSlot(2).hasItem(), "inputs consumed");
        menu.setCarried(ItemStack.EMPTY);
        return result;
    }

    private static void check(boolean value, String detail) {
        if (!value) throw new AssertionError("Grindstone: " + detail);
    }
}
