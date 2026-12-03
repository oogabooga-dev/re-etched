package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.neoforge.Etched;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.network.connection.ConnectionType;

final class AlbumCoverSmoke {
    private static final int COVER_SLOT = 22;
    private static final int RECORD_SLOT = 23;

    static void run(ServerLevel level, BarrelBlockEntity barrel, boolean reopen) {
        ServerPlayer player = FakePlayerFactory.getMinecraft(level);
        var menu = player.inventoryMenu;
        ItemStack single = barrel.getItem(2), album = barrel.getItem(3);
        if (!reopen) {
            ItemStack cover = craft(level, player);
            menu.setCarried(cover);
            menu.getSlot(RECORD_SLOT).set(single.copy());
            menu.clicked(RECORD_SLOT, 1, ClickType.PICKUP, player);
            check(!menu.getSlot(RECORD_SLOT).hasItem(), "first disc transferred into held cover");
            menu.clicked(COVER_SLOT, 0, ClickType.PICKUP, player);
            menu.setCarried(album.copy());
            menu.clicked(COVER_SLOT, 1, ClickType.PICKUP, player);
            check(menu.getCarried().isEmpty(), "second disc transferred into slotted cover");
            barrel.setItem(12, menu.getSlot(COVER_SLOT).remove(1));
            barrel.setChanged();
        }

        ItemStack stored = barrel.getItem(12);
        check(stored.is(Etched.ALBUM_COVER.get()) && stored.getMaxStackSize() == 1, "saved cover");
        var records = AlbumCoverItem.getRecords(stored);
        check(records.size() == 2 && ItemStack.matches(single, records.get(0)) && ItemStack.matches(album, records.get(1)),
                "ordered discs including tracks, inscription, colors and pattern");
        check(ItemStack.matches(single, AlbumCoverItem.getCoverStack(stored).orElseThrow()), "first disc set artwork");
        if (reopen) {
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess(), ConnectionType.NEOFORGE);
            try {
                ItemStack.STREAM_CODEC.encode(buffer, stored);
                ItemStack synced = ItemStack.STREAM_CODEC.decode(buffer);
                check(ItemStack.matches(stored, synced) && !buffer.isReadable(), "inventory network codec");
                verifyBulkReturn(player, synced, single, album);
            } finally {
                buffer.release();
            }
            menu.getSlot(COVER_SLOT).set(barrel.removeItemNoUpdate(12));
            menu.clicked(COVER_SLOT, 1, ClickType.PICKUP, player);
            check(ItemStack.matches(album, menu.getCarried()), "last disc out first");
            menu.clicked(RECORD_SLOT, 0, ClickType.PICKUP, player);
            menu.clicked(COVER_SLOT, 0, ClickType.PICKUP, player);
            menu.clicked(5, 1, ClickType.PICKUP, player); // Helmet slot refuses the disc.
            check(AlbumCoverItem.getRecords(menu.getCarried()).size() == 1, "failed extraction kept disc");
            menu.clicked(COVER_SLOT, 1, ClickType.PICKUP, player);
            check(ItemStack.matches(single, menu.getSlot(COVER_SLOT).getItem()), "first disc out last");
            check(AlbumCoverItem.getRecords(menu.getCarried()).isEmpty()
                    && ItemStack.matches(single, AlbumCoverItem.getCoverStack(menu.getCarried()).orElseThrow()), "empty cover retained artwork");
            menu.setCarried(ItemStack.EMPTY);
            menu.getSlot(COVER_SLOT).set(ItemStack.EMPTY);
            menu.getSlot(RECORD_SLOT).set(ItemStack.EMPTY);
            verifyCapacity(player, single);
        }
    }

    private static void verifyBulkReturn(ServerPlayer player, ItemStack cover, ItemStack first, ItemStack second) {
        player.setItemInHand(InteractionHand.MAIN_HAND, cover);
        player.setShiftKeyDown(true);
        try {
            var result = cover.use(player.level(), player, InteractionHand.MAIN_HAND);
            check(result.getResult().consumesAction() && AlbumCoverItem.getRecords(cover).isEmpty(), "empty all by using held cover");
            check(ItemStack.matches(first, AlbumCoverItem.getCoverStack(cover).orElseThrow()), "empty all retains artwork");
            for (var disc : List.of(first, second)) {
                check(player.getInventory().items.stream().filter(stack -> ItemStack.matches(stack, disc)).count() == 1,
                        "returned each complete disc exactly once");
            }
        } finally {
            player.setShiftKeyDown(false);
        }
    }

    private static ItemStack craft(ServerLevel level, ServerPlayer player) {
        var menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(level, BlockPos.ZERO));
        for (int i = 1; i <= 9; i++) menu.getSlot(i).set(i == 5 ? Etched.MUSIC_LABEL.toStack() : Items.PAPER.getDefaultInstance());
        menu.clicked(0, 0, ClickType.PICKUP, player);
        ItemStack cover = menu.getCarried();
        check(cover.is(Etched.ALBUM_COVER.get()) && cover.getCount() == 1, "paper and label recipe");
        for (int i = 1; i <= 9; i++) check(!menu.getSlot(i).hasItem(), "consumed ingredients");
        check(level.getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath("etched", "recipes/misc/album_cover")) != null,
                "recipe unlock");
        menu.setCarried(ItemStack.EMPTY);
        return cover;
    }

    private static void verifyCapacity(ServerPlayer player, ItemStack single) {
        var menu = player.inventoryMenu;
        ItemStack cover = Etched.ALBUM_COVER.toStack();
        menu.getSlot(COVER_SLOT).set(cover);
        for (ItemStack invalid : List.of(Etched.BLANK_MUSIC_DISC.toStack(), Etched.ETCHED_MUSIC_DISC.toStack(),
                Etched.ALBUM_COVER.toStack(), Items.PAPER.getDefaultInstance())) {
            menu.setCarried(invalid.copy());
            menu.clicked(COVER_SLOT, 1, ClickType.PICKUP, player);
            check(ItemStack.matches(invalid, menu.getCarried()) && AlbumCoverItem.getRecords(cover).isEmpty(), "rejected ingredient");
        }
        for (int i = 0; i < AlbumCoverItem.MAX_RECORDS; i++) {
            menu.setCarried(Items.MUSIC_DISC_CAT.getDefaultInstance());
            menu.clicked(COVER_SLOT, 1, ClickType.PICKUP, player);
            check(menu.getCarried().isEmpty(), "vanilla disc inserted");
        }
        menu.setCarried(single.copy());
        menu.clicked(COVER_SLOT, 1, ClickType.PICKUP, player);
        check(ItemStack.matches(single, menu.getCarried()) && AlbumCoverItem.getRecords(cover).size() == 9, "tenth disc retained");
        menu.setCarried(ItemStack.EMPTY);
        menu.getSlot(COVER_SLOT).set(ItemStack.EMPTY);
    }

    private static void check(boolean valid, String detail) {
        if (!valid) throw new AssertionError("Album cover: " + detail);
    }
}
