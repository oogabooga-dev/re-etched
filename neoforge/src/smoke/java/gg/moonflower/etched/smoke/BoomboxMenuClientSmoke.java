package gg.moonflower.etched.smoke;

import gg.moonflower.etched.client.screen.BoomboxScreen;
import gg.moonflower.etched.common.item.BoomboxItem;
import gg.moonflower.etched.common.menu.BoomboxMenu;
import gg.moonflower.etched.neoforge.Etched;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

final class BoomboxMenuClientSmoke {
    private enum Step { PREPARE, OPEN, MOVE, REOPEN, VERIFY, SAVE }
    private static Step step = Step.PREPARE;
    private static CompletableFuture<Void> pending;
    private static CompletableFuture<Boolean> saved;
    private static int ticks;
    private static int firstMenuId;

    static boolean tick(Minecraft game) {
        if (++ticks > 400) throw new AssertionError("Boombox menu timed out at " + step + ", screen " + game.screen);
        if (pending != null) {
            if (!pending.isDone()) return false;
            pending.join();
            pending = null;
        }
        var player = game.player;
        var server = game.getSingleplayerServer();
        var id = player.getUUID();
        switch (step) {
            case PREPARE -> {
                pending = server.submit(() -> BoomboxWorldSmoke.prepareMenu(server.getPlayerList().getPlayer(id)));
                step = Step.OPEN;
            }
            case OPEN, REOPEN -> {
                if (game.screen != null || !player.getInventory().getItem(1).is(Etched.BOOMBOX.get())) return false;
                player.getInventory().selected = 1;
                if (!game.gameMode.useItem(player, InteractionHand.MAIN_HAND).consumesAction()) {
                    throw new AssertionError("Use did not open the boombox");
                }
                step = step == Step.OPEN ? Step.MOVE : Step.VERIFY;
            }
            case MOVE -> {
                if (!(game.screen instanceof BoomboxScreen screen)) return false;
                var menu = screen.getMenu();
                var cover = menu.getSlot(0).getItem().copy();
                if (cover.isEmpty()) return false;
                if (!cover.is(Etched.ALBUM_COVER.get())) throw new AssertionError("Missing cover in boombox");
                firstMenuId = menu.containerId;
                click(game, menu, 0, ClickType.PICKUP);
                click(game, menu, 31, ClickType.PICKUP);
                game.gameMode.handleInventoryMouseClick(menu.containerId, 31, 1, ClickType.SWAP, player);
                if (!ItemStack.matches(menu.getSlot(31).getItem(), cover)
                        || !player.getMainHandItem().is(Etched.BOOMBOX.get())) throw new AssertionError("Hotbar swap moved boombox");
                click(game, menu, 31, ClickType.PICKUP);
                click(game, menu, 0, ClickType.PICKUP);
                click(game, menu, 0, ClickType.QUICK_MOVE);
                if (!ItemStack.matches(menu.getSlot(36).getItem(), cover)) throw new AssertionError("Lost cover during transfer");
                click(game, menu, 30, ClickType.QUICK_MOVE);
                click(game, menu, 30, ClickType.QUICK_MOVE);
                player.closeContainer();
                step = Step.REOPEN;
            }
            case VERIFY -> {
                if (!(game.screen instanceof BoomboxScreen screen)) return false;
                var menu = screen.getMenu();
                if (!menu.getSlot(30).hasItem()) return false;
                if (menu.containerId == firstMenuId || !ItemStack.matches(menu.getSlot(0).getItem(), InstalledJarSmoke.SAMPLE_DISC.toStack())
                        || menu.getSlot(30).getItem().getCount() != 2 || !BoomboxItem.isPaused(player.getMainHandItem())) {
                    throw new AssertionError("Wrong reopened boombox contents or pause");
                }
                player.closeContainer();
                step = Step.SAVE;
            }
            case SAVE -> {
                if (saved != null) {
                    if (!saved.isDone()) return false;
                    if (saved.join()) return true;
                }
                saved = server.submit(() -> {
                    var owner = server.getPlayerList().getPlayer(id);
                    if (owner.containerMenu != owner.inventoryMenu) return false;
                    BoomboxWorldSmoke.storeMenuResult(owner);
                    return true;
                });
            }
        }
        return false;
    }

    private static void click(Minecraft game, BoomboxMenu menu, int slot, ClickType type) {
        game.gameMode.handleInventoryMouseClick(menu.containerId, slot, 0, type, game.player);
    }
}
