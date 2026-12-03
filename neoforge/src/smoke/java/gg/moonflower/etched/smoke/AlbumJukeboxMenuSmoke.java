package gg.moonflower.etched.smoke;

import gg.moonflower.etched.client.screen.AlbumJukeboxScreen;
import gg.moonflower.etched.common.menu.AlbumJukeboxMenu;
import gg.moonflower.etched.neoforge.Etched;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import gg.moonflower.etched.common.blockentity.AlbumJukeboxBlockEntity;

final class AlbumJukeboxMenuSmoke {
    private enum Step { PREPARE, OPEN, MOVE, FULL, CLOSE, REOPEN, VERIFY, WALK_AWAY }
    private static Step step = Step.PREPARE;
    private static int ticks;
    private static int firstMenuId;
    private static List<ItemStack> original;
    private static CompletableFuture<?> pending;

    static boolean tick(Minecraft game) {
        if (++ticks > 400) throw new AssertionError("Album jukebox menu timed out at " + step + ", screen " + game.screen);
        if (pending != null) {
            if (!pending.isDone()) return false;
            pending.join();
            pending = null;
        }
        var player = game.player;
        var server = game.getSingleplayerServer();
        var id = player.getUUID();
        var pos = AlbumJukeboxWorldSmoke.POS;
        if (step == Step.PREPARE) {
            pending = server.submit(() -> prepare(server.getPlayerList().getPlayer(id)));
            step = Step.OPEN;
        } else if (step == Step.OPEN || step == Step.REOPEN) {
            if (game.screen != null || !player.getInventory().getItem(1).is(Etched.BLANK_MUSIC_DISC.get())
                    || player.distanceToSqr(pos.getCenter()) > 10) return false;
            if (!game.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, TableWorldSmoke.hit(pos)).consumesAction()) {
                throw new AssertionError("Right-click did not open album jukebox");
            }
            step = step == Step.OPEN ? Step.MOVE : Step.VERIFY;
        } else if (step == Step.WALK_AWAY) {
            return game.screen == null && player.containerMenu == player.inventoryMenu;
        } else {
            if (!(game.screen instanceof AlbumJukeboxScreen screen)) return false;
            var menu = screen.getMenu();
            if (!menu.getSlot(8).hasItem()) return false; // Initial contents may follow the open packet.
            switch (step) {
                case MOVE -> {
                    firstMenuId = menu.containerId;
                    checkLayout(menu, false);
                    click(game, menu, 37, ClickType.PICKUP); // Blank disc on the cursor.
                    click(game, menu, 6, ClickType.PICKUP);
                    if (menu.getSlot(6).hasItem() || !menu.getCarried().is(Etched.BLANK_MUSIC_DISC.get())) {
                        throw new AssertionError("Manual insertion accepted a blank disc");
                    }
                    click(game, menu, 37, ClickType.PICKUP);
                    click(game, menu, 37, ClickType.QUICK_MOVE);
                    if (!menu.getSlot(37).getItem().is(Etched.BLANK_MUSIC_DISC.get())) throw new AssertionError("Shift-click consumed blank");
                    click(game, menu, 0, ClickType.PICKUP);
                    click(game, menu, 3, ClickType.PICKUP);
                    click(game, menu, 2, ClickType.QUICK_MOVE);
                    if (!ItemStack.matches(menu.getSlot(44).getItem(), original.get(2))) throw new AssertionError("Cover lost on extraction");
                    click(game, menu, 44, ClickType.QUICK_MOVE);
                    checkLayout(menu, true);
                    click(game, menu, 38, ClickType.QUICK_MOVE);
                    step = Step.FULL;
                }
                case FULL -> {
                    if (menu.getSlot(38).getItem().getCount() != 1) throw new AssertionError("Expected one playable paper left in inventory");
                    click(game, menu, 38, ClickType.QUICK_MOVE);
                    for (int slot : List.of(2, 6)) {
                        var stack = menu.getSlot(slot).getItem();
                        if (!stack.is(Items.PAPER) || stack.getCount() != 1 || !stack.has(DataComponents.JUKEBOX_PLAYABLE)) {
                            throw new AssertionError("Incorrect slot limit or components at " + slot);
                        }
                        click(game, menu, slot, ClickType.QUICK_MOVE);
                    }
                    step = Step.CLOSE;
                }
                case CLOSE -> {
                    if (menu.getSlot(38).getItem().getCount() != 3 || !menu.getCarried().isEmpty()) {
                        throw new AssertionError("Stack lost on round trip");
                    }
                    checkLayout(menu, true);
                    player.closeContainer();
                    step = Step.REOPEN;
                }
                case VERIFY -> {
                    if (menu.containerId == firstMenuId) throw new AssertionError("Old menu still open");
                    checkLayout(menu, true);
                    if (!menu.getSlot(37).getItem().is(Etched.BLANK_MUSIC_DISC.get()) || menu.getSlot(38).getItem().getCount() != 3) {
                        throw new AssertionError("Server returned different player contents");
                    }
                    pending = server.submit(() -> {
                        var owner = server.getPlayerList().getPlayer(id);
                        AlbumJukeboxWorldSmoke.checkMenuEdits(owner.serverLevel());
                        var away = pos.east(24);
                        owner.serverLevel().setBlockAndUpdate(away.below(), Blocks.STONE.defaultBlockState());
                        owner.teleportTo(owner.serverLevel(), away.getX() + 0.5, away.getY(), away.getZ() + 0.5, 0, 0);
                    });
                    step = Step.WALK_AWAY;
                }
                default -> throw new AssertionError(step);
            }
        }
        ticks = 0;
        return false;
    }

    private static void prepare(ServerPlayer player) {
        var level = player.serverLevel();
        var pos = AlbumJukeboxWorldSmoke.POS;
        var box = (AlbumJukeboxBlockEntity) level.getBlockEntity(pos);
        original = new ArrayList<>();
        for (int slot = 0; slot < 9; slot++) original.add(box.getItem(slot).copy());
        level.setBlockAndUpdate(pos.south().below(), Blocks.STONE.defaultBlockState());
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5, 180, 0);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.getInventory().setItem(1, Etched.BLANK_MUSIC_DISC.toStack());
        var paper = new ItemStack(Items.PAPER, 3);
        paper.set(DataComponents.JUKEBOX_PLAYABLE, Items.MUSIC_DISC_CAT.getDefaultInstance().get(DataComponents.JUKEBOX_PLAYABLE));
        player.getInventory().setItem(2, paper);
        player.inventoryMenu.broadcastChanges();
    }

    private static void checkLayout(AlbumJukeboxMenu menu, boolean moved) {
        for (int i = 0; i < original.size(); i++) {
            var expected = original.get(i);
            if (moved && i == 0) expected = original.get(2);
            if (moved && i == 2) expected = ItemStack.EMPTY;
            if (moved && i == 3) expected = original.get(0);
            if (!ItemStack.matches(menu.getSlot(i).getItem(), expected)) throw new AssertionError("Wrong synchronized jukebox slot " + i);
        }
    }

    private static void click(Minecraft game, AlbumJukeboxMenu menu, int slot, ClickType type) {
        game.gameMode.handleInventoryMouseClick(menu.containerId, slot, 0, type, game.player);
    }
}
