package gg.moonflower.etched.smoke;

import gg.moonflower.etched.client.screen.AlbumCoverScreen;
import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.neoforge.Etched;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

final class AlbumMenuClientSmoke {
    private enum Step { PREPARE, OPEN, INSERT, CLOSE, REOPEN, TAKE, CHECK, FINISH }
    private static Step step = Step.PREPARE;
    private static Step lastStep;
    private static int ticksAtStep;
    private static CompletableFuture<Boolean> checked;

    static boolean tick(Minecraft game) {
        var player = game.player;
        if (lastStep != step) {
            com.mojang.logging.LogUtils.getLogger().info("Album menu smoke: {}", step);
            lastStep = step;
            ticksAtStep = 0;
        }
        if (++ticksAtStep > 400) {
            throw new AssertionError("Album step " + step + ", screen " + game.screen + ", hand " + player.getMainHandItem()
                    + ", slots " + player.containerMenu.getItems() + ", cursor " + player.containerMenu.getCarried());
        }
        if (step == Step.PREPARE || step == Step.FINISH) {
            if (checked != null) {
                if (!checked.isDone()) return false;
                if (checked.join()) {
                    checked = null;
                    if (step == Step.FINISH) return true;
                    step = Step.OPEN;
                    return false;
                }
            }
            var server = game.getSingleplayerServer();
            var id = player.getUUID();
            boolean prepare = step == Step.PREPARE;
            checked = server.submit(() -> {
                var owner = server.getPlayerList().getPlayer(id);
                return prepare ? AlbumMenuWorldSmoke.prepareAfterClose(owner) : AlbumMenuWorldSmoke.storeAfterClose(owner);
            });
            return false;
        }
        if (step == Step.OPEN || step == Step.REOPEN) {
            ItemStack cover = player.getMainHandItem();
            if (game.screen != null || !cover.is(Etched.ALBUM_COVER.get())) return false;
            if (step == Step.REOPEN && AlbumCoverItem.getCoverStack(cover).isEmpty()) return false;
            if (!Etched.USE_ALBUM_COVER_MENU.get()) throw new AssertionError("Client album setting disabled");
            game.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            step = step == Step.OPEN ? Step.INSERT : Step.TAKE;
            return false;
        }
        if (!(game.screen instanceof AlbumCoverScreen screen)) return false;
        var menu = screen.getMenu();
        switch (step) {
            case INSERT -> {
                if (!menu.getSlot(38).hasItem()) return false;
                game.gameMode.handleInventoryMouseClick(menu.containerId, 37, 0, ClickType.QUICK_MOVE, player);
                game.gameMode.handleInventoryMouseClick(menu.containerId, 38, 0, ClickType.PICKUP, player);
                game.gameMode.handleInventoryMouseClick(menu.containerId, 8, 0, ClickType.PICKUP, player);
                game.gameMode.handleInventoryMouseClick(menu.containerId, 7, 0, ClickType.SWAP, player);
                step = Step.CLOSE;
            }
            case CLOSE -> {
                if (!menu.getSlot(0).hasItem() || !menu.getSlot(8).hasItem()) return false;
                if (menu.getSlot(7).hasItem() || !player.getMainHandItem().is(Etched.ALBUM_COVER.get())) {
                    throw new AssertionError("Menu moved its own cover");
                }
                player.closeContainer();
                step = Step.REOPEN;
            }
            case TAKE -> {
                if (!menu.getSlot(0).hasItem() || !menu.getSlot(1).hasItem()) return false;
                game.gameMode.handleInventoryMouseClick(menu.containerId, 0, 0, ClickType.QUICK_MOVE, player);
                step = Step.CHECK;
            }
            case CHECK -> {
                if (menu.getSlot(0).hasItem() || !menu.getSlot(44).hasItem()) return false;
                player.closeContainer();
                step = Step.FINISH;
            }
        }
        return false;
    }
}
