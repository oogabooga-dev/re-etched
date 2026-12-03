package gg.moonflower.etched.smoke;

import gg.moonflower.etched.client.screen.EtchingScreen;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem.LabelPattern;
import gg.moonflower.etched.neoforge.Etched;
import java.io.IOException;
import java.util.Map;
import gg.moonflower.etched.common.item.AlbumCoverItem;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "etched_smoke", value = Dist.CLIENT)
public final class TableClientSmoke {
    private enum Step { OPEN, INSERT, TYPE, CLEAR, RETYPE, TAKE, CHECK_INVENTORY, SAVE, COVER, JUKEBOX, DONE }
    private static Step step = Step.OPEN;
    private static int ticks;
    private static Step lastStep;
    private static CompletableFuture<Void> saved;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws IOException {
        if (!Boolean.getBoolean("etched.smoke.tableClient") || step == Step.DONE) return;
        Minecraft game = Minecraft.getInstance();
        if (lastStep != step) {
            com.mojang.logging.LogUtils.getLogger().info("Table smoke: {}", step);
            lastStep = step;
        }
        if (++ticks > 4800) throw new AssertionError("Timed out at table step " + step + ", screen " + game.screen);
        var player = game.player;
        if (player == null || game.level == null || game.gameMode == null || game.getOverlay() != null) return;
        if (step == Step.COVER) {
            if (AlbumMenuClientSmoke.tick(game)) step = Step.JUKEBOX;
            return;
        }
        if (step == Step.JUKEBOX) {
            if (JukeboxClientSmoke.tick(game)) finish(game);
            return;
        }
        if (step == Step.OPEN) {
            if (game.screen != null || !game.level.getBlockState(TableWorldSmoke.TABLE).is(Etched.ETCHING_TABLE.get())
                    || !player.getInventory().getItem(2).is(Etched.COMPLEX_MUSIC_LABEL.get())) return;
            var resetCover = player.getInventory().getItem(4);
            if (!resetCover.is(Etched.ALBUM_COVER.get())) return;
            if (AlbumCoverItem.getRecords(resetCover).size() != 2 || AlbumCoverItem.getCoverStack(resetCover).isPresent()) {
                throw new AssertionError("Unexpected synchronized grindstone result");
            }
            DiscModelSmoke.checkLayers(game, resetCover, Map.of(0, "etched:item/default_album_cover"));
            game.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, TableWorldSmoke.hit(TableWorldSmoke.TABLE));
            step = Step.INSERT;
            return;
        }
        if (!(game.screen instanceof EtchingScreen screen)) return;
        var menu = screen.getMenu();
        switch (step) {
            case INSERT -> {
                game.gameMode.handleInventoryMouseClick(menu.containerId, 31, 0, ClickType.QUICK_MOVE, player);
                game.gameMode.handleInventoryMouseClick(menu.containerId, 32, 0, ClickType.QUICK_MOVE, player);
                step = Step.TYPE;
            }
            case TYPE -> {
                var field = field(screen);
                if (!field.isVisible() || !menu.getSlot(1).hasItem()) return;
                field.setValue("music_disc.13");
                int patternX = screen.getGuiLeft() + 47 + 14 * LabelPattern.EYE.ordinal();
                if (!screen.mouseClicked(patternX, screen.getGuiTop() + 66, 0)) throw new AssertionError("Pattern click");
                step = Step.CLEAR;
            }
            case CLEAR -> {
                if (!menu.getSlot(2).hasItem()) return;
                var field = field(screen);
                field.setValue("https://example.invalid/deferred");
                step = Step.RETYPE;
            }
            case RETYPE -> {
                if (menu.getSlot(2).hasItem()) return;
                field(screen).setValue("music_disc.13");
                step = Step.TAKE;
            }
            case TAKE -> {
                var result = menu.getSlot(2).getItem();
                if (!result.is(Etched.ETCHED_MUSIC_DISC.get()) || EtchedMusicDiscItem.getPattern(result) != LabelPattern.EYE) return;
                game.gameMode.handleInventoryMouseClick(menu.containerId, 2, 0, ClickType.QUICK_MOVE, player);
                step = Step.CHECK_INVENTORY;
            }
            case CHECK_INVENTORY -> {
                if (menu.getSlot(0).hasItem() || menu.getSlot(1).hasItem()) return;
                var server = game.getSingleplayerServer();
                var id = player.getUUID();
                saved = server.submit(() -> TableWorldSmoke.storeResult(server.getPlayerList().getPlayer(id)));
                step = Step.SAVE;
            }
            case SAVE -> {
                if (!saved.isDone()) return;
                saved.join();
                player.closeContainer();
                step = Step.COVER;
            }
        }
    }

    private static void finish(Minecraft game) throws IOException {
        InstalledJarSmoke.pass("recorded a disc, edited an album cover and played local records in a vanilla jukebox");
        step = Step.DONE;
        game.stop();
    }

    private static EditBox field(EtchingScreen screen) {
        return screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
    }
}
