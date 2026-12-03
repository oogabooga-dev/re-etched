package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.common.item.BoomboxItem;
import gg.moonflower.etched.common.menu.BoomboxMenu;
import gg.moonflower.etched.neoforge.Etched;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class BoomboxWorldSmoke {
    static final int BARREL_SLOT = 18;

    static void run(ServerLevel level, BarrelBlockEntity barrel, boolean reopen) {
        var player = FakePlayerFactory.getMinecraft(level);
        var menu = player.inventoryMenu;
        var boxSlot = menu.getSlot(25);
        var recordSlot = menu.getSlot(26);
        var cover = Etched.ALBUM_COVER.toStack();
        AlbumCoverItem.setRecords(cover, List.of(barrel.getItem(2), barrel.getItem(3)));
        AlbumCoverItem.setCover(cover, barrel.getItem(3));
        if (reopen) {
            var stored = barrel.getItem(BARREL_SLOT);
            check(stored.is(Etched.BOOMBOX.get()) && BoomboxItem.isPaused(stored)
                    && ItemStack.matches(cover, BoomboxItem.getRecord(stored)), "saved pause, cover art and both recordings");
            var copy = stored.copy();
            toggle(player, copy, InteractionHand.OFF_HAND, false);
            boxSlot.set(copy);
            menu.setCarried(ItemStack.EMPTY);
            menu.clicked(boxSlot.index, 1, ClickType.PICKUP, player);
            check(ItemStack.matches(cover, menu.getCarried()) && !copy.has(DataComponents.CONTAINER), "extracted intact cover after restart");
            menu.setCarried(ItemStack.EMPTY);
            boxSlot.set(ItemStack.EMPTY);
            return;
        }

        var boombox = craft(level, player);
        boxSlot.set(ItemStack.EMPTY);
        menu.setCarried(boombox);
        var playable = InstalledJarSmoke.SAMPLE_DISC.toStack(3);
        recordSlot.set(playable);
        menu.clicked(recordSlot.index, 1, ClickType.PICKUP, player);
        check(recordSlot.getItem().getCount() == 2 && ItemStack.matches(BoomboxItem.getRecord(boombox), playable.copyWithCount(1)),
                "one playable item taken from stack");
        menu.clicked(recordSlot.index, 1, ClickType.PICKUP, player);
        check(recordSlot.getItem().getCount() == 2, "occupied boombox refused a second item");
        menu.clicked(5, 1, ClickType.PICKUP, player);
        check(!menu.getSlot(5).hasItem() && BoomboxItem.getRecord(boombox).getCount() == 1, "helmet slot refused extraction");
        menu.clicked(boxSlot.index, 1, ClickType.PICKUP, player);
        check(ItemStack.matches(boxSlot.getItem(), playable.copyWithCount(1)) && BoomboxItem.getRecord(boombox).isEmpty(),
                "held boombox extracted into empty slot");
        boxSlot.set(ItemStack.EMPTY);

        recordSlot.set(Etched.BLANK_MUSIC_DISC.toStack());
        menu.clicked(recordSlot.index, 1, ClickType.PICKUP, player);
        check(recordSlot.getItem().is(Etched.BLANK_MUSIC_DISC.get()) && BoomboxItem.getRecord(boombox).isEmpty(), "blank refused");
        for (var emptyRecord : List.of(Etched.ETCHED_MUSIC_DISC.toStack(), Etched.ALBUM_COVER.toStack())) {
            recordSlot.set(emptyRecord.copy());
            menu.clicked(recordSlot.index, 1, ClickType.PICKUP, player);
            check(!recordSlot.hasItem() && ItemStack.matches(emptyRecord, BoomboxItem.getRecord(boombox)), "4.x record type accepted");
            menu.clicked(recordSlot.index, 1, ClickType.PICKUP, player);
            check(ItemStack.matches(emptyRecord, recordSlot.getItem()), "empty record returned intact");
        }

        menu.clicked(boxSlot.index, 0, ClickType.PICKUP, player);
        var cat = Items.MUSIC_DISC_CAT.getDefaultInstance();
        cat.set(DataComponents.CUSTOM_NAME, Component.literal("Named Cat"));
        menu.setCarried(cat.copy());
        menu.clicked(boxSlot.index, 1, ClickType.PICKUP, player);
        check(menu.getCarried().isEmpty() && ItemStack.matches(cat, BoomboxItem.getRecord(boxSlot.getItem())), "cursor disc inserted");
        var second = barrel.getItem(3).copy();
        menu.setCarried(second);
        menu.clicked(boxSlot.index, 1, ClickType.PICKUP, player);
        check(ItemStack.matches(menu.getCarried(), barrel.getItem(3)) && ItemStack.matches(cat, BoomboxItem.getRecord(boxSlot.getItem())),
                "occupied slot preserved both discs");
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(boxSlot.index, 1, ClickType.PICKUP, player);
        check(ItemStack.matches(cat, menu.getCarried()) && BoomboxItem.getRecord(boxSlot.getItem()).isEmpty(), "cursor received exact disc");

        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(boxSlot.index, 0, ClickType.PICKUP, player);
        recordSlot.set(cover.copy());
        menu.clicked(recordSlot.index, 1, ClickType.PICKUP, player);
        var filled = menu.getCarried();
        check(!recordSlot.hasItem() && ItemStack.matches(cover, BoomboxItem.getRecord(filled)), "filled cover inserted intact");
        menu.setCarried(ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.MAIN_HAND, filled);
        check(filled.use(level, player, InteractionHand.MAIN_HAND).getResult() == InteractionResult.FAIL
                && !BoomboxItem.isPaused(filled), "ordinary use in default inventory mode");
        toggle(player, filled, InteractionHand.MAIN_HAND, true);
        barrel.setItem(BARREL_SLOT, filled);
    }

    static void prepareMenu(ServerPlayer player) {
        var inv = player.getInventory();
        var original = TableWorldSmoke.barrel(player.serverLevel()).getItem(BARREL_SLOT);
        inv.clearContent();
        inv.setItem(0, original.copy());
        inv.setItem(1, original.copy());
        inv.setItem(2, InstalledJarSmoke.SAMPLE_DISC.toStack(3));
        player.inventoryMenu.broadcastChanges();
    }

    static void storeMenuResult(ServerPlayer player) {
        var barrel = TableWorldSmoke.barrel(player.serverLevel());
        var inv = player.getInventory();
        check(player.containerMenu == player.inventoryMenu, "menu closed on server");
        check(ItemStack.matches(inv.getItem(0), barrel.getItem(BARREL_SLOT)), "identical neighbouring boombox intact");
        check(ItemStack.matches(inv.getItem(8), BoomboxItem.getRecord(inv.getItem(0))), "cover returned intact");
        check(ItemStack.matches(inv.getItem(2), InstalledJarSmoke.SAMPLE_DISC.toStack(2)), "two playable items left");
        barrel.setItem(BARREL_SLOT, inv.removeItemNoUpdate(1));
        barrel.setChanged();
    }

    static void checkMenuWorld(ServerLevel level) {
        var box = TableWorldSmoke.barrel(level).getItem(BARREL_SLOT);
        check(Etched.USE_BOOMBOX_MENU.get() && BoomboxItem.isPaused(box)
                && ItemStack.matches(BoomboxItem.getRecord(box), InstalledJarSmoke.SAMPLE_DISC.toStack()), "saved menu edit and pause");
        var player = FakePlayerFactory.getMinecraft(level);
        var inv = player.getInventory();
        var empty = Etched.BOOMBOX.toStack();
        inv.selected = 0;
        inv.setItem(0, empty);
        var menu = player.inventoryMenu;
        menu.setCarried(Items.MUSIC_DISC_CAT.getDefaultInstance());
        menu.clicked(36, 1, ClickType.PICKUP, player);
        check(menu.getCarried().is(Etched.BOOMBOX.get()) && inv.getItem(0).is(Items.MUSIC_DISC_CAT), "direct cursor insertion disabled");
        menu.clicked(36, 1, ClickType.PICKUP, player);
        check(BoomboxItem.getRecord(empty).isEmpty() && inv.getItem(0).is(Etched.BOOMBOX.get()), "direct slot insertion disabled");
        menu.setCarried(ItemStack.EMPTY);

        var opened = new BoomboxMenu(1, inv, 0);
        inv.setItem(1, Etched.BLANK_MUSIC_DISC.toStack());
        opened.clicked(29, 0, ClickType.QUICK_MOVE, player);
        check(!opened.getSlot(0).hasItem() && inv.getItem(1).is(Etched.BLANK_MUSIC_DISC.get()), "blank refused");
        inv.setItem(0, empty.copy());
        check(!opened.stillValid(player), "identical replacement invalidated open menu");
        toggle(player, empty, InteractionHand.OFF_HAND, true);
    }

    private static void toggle(ServerPlayer player, ItemStack box, InteractionHand hand, boolean paused) {
        player.setItemInHand(hand, box);
        player.setShiftKeyDown(true);
        try {
            check(box.use(player.level(), player, hand).getResult().consumesAction() && BoomboxItem.isPaused(box) == paused, "toggle pause");
        } finally {
            player.setShiftKeyDown(false);
            player.setItemInHand(hand, ItemStack.EMPTY);
        }
    }

    private static ItemStack craft(ServerLevel level, ServerPlayer player) {
        var menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(level, BlockPos.ZERO));
        for (int slot : List.of(2, 4, 6, 7, 9)) menu.getSlot(slot).set(Items.IRON_INGOT.getDefaultInstance());
        menu.getSlot(5).set(Items.REDSTONE.getDefaultInstance());
        menu.getSlot(8).set(Items.JUKEBOX.getDefaultInstance());
        menu.clicked(0, 0, ClickType.PICKUP, player);
        var result = menu.getCarried();
        check(result.is(Etched.BOOMBOX.get()) && result.getCount() == 1 && result.getMaxStackSize() == 1, "crafting result");
        for (int i = 1; i <= 9; i++) check(!menu.getSlot(i).hasItem(), "consumed ingredients");
        check(level.getServer().getAdvancements().get(ResourceLocation.parse("etched:recipes/misc/boombox")) != null, "recipe unlock");
        menu.setCarried(ItemStack.EMPTY);
        return result;
    }

    private static void check(boolean valid, String detail) {
        if (!valid) throw new AssertionError("Boombox: " + detail);
    }
}
