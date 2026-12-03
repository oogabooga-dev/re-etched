package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.neoforge.Etched;
import gg.moonflower.etched.common.menu.AlbumCoverMenu;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class AlbumMenuWorldSmoke {
    static boolean prepareAfterClose(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) return false;
        var inventory = player.getInventory();
        var barrel = TableWorldSmoke.barrel(player.serverLevel());
        inventory.setItem(0, Etched.ALBUM_COVER.toStack());
        inventory.setItem(1, barrel.getItem(2).copy());
        inventory.setItem(2, barrel.getItem(3).copy());
        player.inventoryMenu.broadcastChanges();
        return true;
    }

    static boolean storeAfterClose(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) return false;
        var barrel = TableWorldSmoke.barrel(player.serverLevel());
        if (!ItemStack.matches(player.getInventory().getItem(8), barrel.getItem(2))) throw new AssertionError("Disc not returned on server");
        barrel.setItem(13, player.getInventory().removeItemNoUpdate(0));
        barrel.setChanged();
        checkSaved(player.serverLevel());
        return true;
    }

    static void checkEnabledMode(ServerLevel level) {
        if (!Etched.USE_ALBUM_COVER_MENU.get()) throw new AssertionError("Reopened world lost menu setting");
        var player = FakePlayerFactory.getMinecraft(level);
        var inventory = player.getInventory();
        var menu = player.inventoryMenu;
        ItemStack cover = Etched.ALBUM_COVER.toStack();
        inventory.selected = 0;
        inventory.setItem(0, cover);
        menu.setCarried(Items.MUSIC_DISC_CAT.getDefaultInstance());
        menu.clicked(36, 1, ClickType.PICKUP, player);
        if (!menu.getCarried().is(Etched.ALBUM_COVER.get()) || !inventory.getItem(0).is(Items.MUSIC_DISC_CAT)
                || !AlbumCoverItem.getRecords(cover).isEmpty()) throw new AssertionError("Direct insertion still active");
        menu.setCarried(ItemStack.EMPTY);
        inventory.setItem(0, cover);
        var album = new AlbumCoverMenu(1, inventory, 0);
        inventory.setItem(1, Etched.BLANK_MUSIC_DISC.toStack());
        album.clicked(37, 0, ClickType.QUICK_MOVE, player);
        if (!inventory.getItem(1).is(Etched.BLANK_MUSIC_DISC.get())) throw new AssertionError("Menu accepted blank");
        album.clicked(10, 0, ClickType.SWAP, player);
        if (inventory.getItem(0) != cover) throw new AssertionError("Cover moved via hotbar key");
        for (int i = 0; i < 10; i++) {
            inventory.setItem(1, Items.MUSIC_DISC_CAT.getDefaultInstance());
            album.clicked(37, 0, ClickType.QUICK_MOVE, player);
        }
        if (AlbumCoverItem.getRecords(cover).size() != 9 || !inventory.getItem(1).is(Items.MUSIC_DISC_CAT)) {
            throw new AssertionError("Wrong capacity or tenth disc consumed");
        }
        var identical = cover.copy();
        inventory.setItem(0, identical);
        if (album.stillValid(player)) throw new AssertionError("Menu attached to replacement cover");
        album.removed(player);
        if (AlbumCoverItem.getCoverStack(identical).isPresent()) throw new AssertionError("Artwork written into replacement");
        player.setShiftKeyDown(true);
        var result = identical.use(level, player, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        if (!result.getResult().consumesAction() || !AlbumCoverItem.getRecords(identical).isEmpty()
                || inventory.countItem(Items.MUSIC_DISC_CAT) != 10) throw new AssertionError("Bulk return in menu mode");
    }

    static void checkSaved(ServerLevel level) {
        var barrel = TableWorldSmoke.barrel(level);
        var cover = barrel.getItem(13);
        var records = AlbumCoverItem.getRecords(cover);
        if (!cover.is(Etched.ALBUM_COVER.get()) || records.size() != 1
                || !ItemStack.matches(records.getFirst(), barrel.getItem(3))
                || !ItemStack.matches(AlbumCoverItem.getCoverStack(cover).orElseThrow(), barrel.getItem(2))) {
            throw new AssertionError("Wrong saved album menu contents or artwork");
        }
    }
}
