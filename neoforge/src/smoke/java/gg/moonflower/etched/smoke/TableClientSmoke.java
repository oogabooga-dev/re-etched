package gg.moonflower.etched.smoke;

import gg.moonflower.etched.client.screen.EtchingScreen;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem.LabelPattern;
import gg.moonflower.etched.neoforge.Etched;
import gg.moonflower.etched.mixin.client.GuiAccessor;
import gg.moonflower.etched.smoke.TableWorldSmoke.Recording;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.io.IOException;
import java.util.Map;
import gg.moonflower.etched.common.item.AlbumCoverItem;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import gg.moonflower.etched.common.block.AlbumJukeboxBlock;
import net.minecraft.util.RandomSource;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "etched_smoke", value = Dist.CLIENT)
public final class TableClientSmoke {
    private enum Step { RADIO, PROVIDERS, OPEN, INSERT, TYPE, CLEAR, RETYPE, TAKE, CHECK_INVENTORY, SAVE, REMOTE_INPUT, REMOTE_REJECT, REMOTE_REFILL, REMOTE_OPEN, REMOTE_PREVIEW, REMOTE_TAKE, REMOTE_INVENTORY, REMOTE_SAVE, COVER, JUKEBOX, ALBUM_PLAYBACK, ALBUM_CONTROLS, ALBUM_JUKEBOX, MINECART, DEVICE_FORMATS, PROVIDER_COVER, BOOMBOX, BOOMBOX_PLAYBACK, DISCONNECTED, DONE }
    private static Step step = Step.RADIO;
    private static Recording recording = Recording.LOCAL;
    private static int ticks;
    private static Step lastStep;
    private static CompletableFuture<Boolean> saved;
    private static CompletableFuture<Boolean> refilled;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws IOException {
        if (!Boolean.getBoolean("etched.smoke.tableClient") || step == Step.DONE) return;
        Minecraft game = Minecraft.getInstance();
        if (lastStep != step) {
            com.mojang.logging.LogUtils.getLogger().info("Table smoke: {}", step);
            lastStep = step;
            ticks = 0;
        }
        if (++ticks > 4800) throw new AssertionError("Timed out at table step " + step + ", screen " + game.screen);
        if (step == Step.DISCONNECTED) {
            if (!DiscHttpFixture.checkRequests()) return;
            InstalledJarSmoke.pass("radio block models, item icon and station synchronization passed; tuned and reopened two radios, applied Play and Stop under redstone, ignored stale and invalid commands; confirmed, selected, removed and cleared recent stations; played direct MP3 and Ogg/Vorbis and followed M3U and PLS fallback stations, displayed two ICY track titles and the radio fallback on one playing channel, completed a Bandcamp track and two-track album in order, played a SoundCloud set from MP3 through segmented AAC, stayed responsive on stalled sockets, closed each connection on redstone and Stop; both dominant arms, playing and paused boombox transforms, attack swing and inventory pose passed; boombox followed the player and dropped item, switched hands, looped an inventory album, stopped on pause, pickup and world exit; carried and dropped the etched MP3 boombox, cancelled a pending request, reported a failed download and repeated a finite track; opened and reopened the boombox menu, moved a cover manually and by shift-click and saved one playable from a stack; boombox icon and held models, synchronized pause and contained records in tooltip; base model on persisted grindstone result; etched local, HTTP MP3, Ogg/Vorbis and PCM WAV discs, played Vorbis and WAV from their saved URLs and closed both connections on ejection, etched Bandcamp page metadata and opened its fresh media URL on playback, cancelled pending and playing MP3 downloads on ejection; opened, filled, reopened and emptied a slot in the album menu; played and ejected table recording, pack-only sound and vanilla Cat through positional OpenAL channels; mixed cover played local, MP3 and local tracks in order, cancelled the pending or playing MP3 on ejection and returned the intact cover; local album advanced in order and stopped at the end; enabled hopper retained the waiting album until the jukebox was free, then played both tracks; standalone multi-track discs skipped the header, finished in order and cancelled remaining tracks on ejection; moved records and a filled cover through the album jukebox screen and reopened its nine synchronized slots; album jukebox played on chunk load, looped across sparse slots and a cover, reset on redstone, stopped on empty and on block removal; Last/Next, slot highlight and viewer selection passed for local tracks and MP3; finished a finite MP3 into the adjacent selection, skipped a pending download, stopped the stream on redstone and resumed at the first occupied slot");
            step = Step.DONE;
            game.stop();
            return;
        }
        var player = game.player;
        if (player == null || game.level == null || game.gameMode == null || game.getOverlay() != null) return;
        if (step == Step.RADIO) {
            if (RadioClientSmoke.tick(game)) step = Step.PROVIDERS;
            return;
        }
        if (step == Step.PROVIDERS) {
            if (ProviderRadioSmoke.tick(game)) step = Step.OPEN;
            return;
        }
        if (step == Step.COVER) {
            if (AlbumMenuClientSmoke.tick(game)) step = Step.JUKEBOX;
            return;
        }
        if (step == Step.JUKEBOX) {
            if (JukeboxClientSmoke.tick(game)) step = Step.ALBUM_PLAYBACK;
            return;
        }
        if (step == Step.ALBUM_PLAYBACK) {
            if (AlbumJukeboxPlaybackSmoke.tick(game)) step = Step.ALBUM_CONTROLS;
            return;
        }
        if (step == Step.ALBUM_CONTROLS) {
            if (AlbumJukeboxControlsSmoke.tick(game)) step = Step.ALBUM_JUKEBOX;
            return;
        }
        if (step == Step.ALBUM_JUKEBOX) {
            if (AlbumJukeboxMenuSmoke.tick(game)) step = Step.MINECART;
            return;
        }
        if (step == Step.MINECART) {
            if (MinecartClientSmoke.tick(game)) step = Step.DEVICE_FORMATS;
            return;
        }
        if (step == Step.DEVICE_FORMATS) {
            if (DeviceFormatsSmoke.tick(game)) step = Step.PROVIDER_COVER;
            return;
        }
        if (step == Step.PROVIDER_COVER) {
            if (ProviderCoverSmoke.tick(game)) step = Step.BOOMBOX;
            return;
        }
        if (step == Step.BOOMBOX) {
            if (BoomboxMenuClientSmoke.tick(game)) step = Step.BOOMBOX_PLAYBACK;
            return;
        }
        if (step == Step.BOOMBOX_PLAYBACK) {
            if (BoomboxPlaybackSmoke.tick(game)) step = Step.DISCONNECTED;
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
            var boombox = player.getInventory().getItem(5);
            if (!boombox.is(Etched.BOOMBOX.get())) return;
            BoomboxClientSmoke.check(game, boombox);
            checkAlbumJukeboxModels(game);
            DiscModelSmoke.checkLayers(game, resetCover, Map.of(0, "etched:item/default_album_cover"));
            game.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, TableWorldSmoke.hit(TableWorldSmoke.TABLE));
            step = Step.INSERT;
            return;
        }
        if (step == Step.REMOTE_REFILL) {
            if (refilled != null && !refilled.isDone()) return;
            if (refilled != null && refilled.join()) {
                refilled = null;
                step = Step.REMOTE_OPEN;
                return;
            }
            var server = game.getSingleplayerServer();
            var id = player.getUUID();
            refilled = server.submit(() -> {
                var owner = server.getPlayerList().getPlayer(id);
                if (owner.containerMenu != owner.inventoryMenu) return false;
                var barrel = TableWorldSmoke.barrel(owner.serverLevel());
                owner.getInventory().setItem(1, barrel.getItem(1).copyWithCount(1));
                owner.getInventory().setItem(2, barrel.getItem(7).copyWithCount(1));
                owner.inventoryMenu.sendAllDataToRemote();
                return true;
            });
            return;
        }
        if (step == Step.REMOTE_OPEN) {
            if (game.screen != null || !player.getInventory().getItem(1).is(Etched.BLANK_MUSIC_DISC.get())
                    || !player.getInventory().getItem(2).is(Etched.COMPLEX_MUSIC_LABEL.get())) return;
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
                step = recording == Recording.LOCAL ? Step.TYPE : Step.REMOTE_INPUT;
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
                field.setValue("file:///invalid");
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
            case CHECK_INVENTORY, REMOTE_INVENTORY -> {
                if (saved != null && !saved.isDone()) return;
                if (saved != null && saved.join()) {
                    saved = null;
                    step = recording == Recording.LOCAL ? Step.SAVE : Step.REMOTE_SAVE;
                    return;
                }
                if (menu.getSlot(0).hasItem() || menu.getSlot(1).hasItem()) return;
                var server = game.getSingleplayerServer();
                var id = player.getUUID();
                var taken = recording;
                int menuId = menu.containerId;
                saved = server.submit(() -> {
                    var owner = server.getPlayerList().getPlayer(id);
                    var serverMenu = owner.containerMenu;
                    if (serverMenu.containerId != menuId) throw new AssertionError("Server closed the etching table");
                    // Client prediction can clear its slots before the server processes the click.
                    if (serverMenu.getSlot(0).hasItem() || serverMenu.getSlot(1).hasItem()) return false;
                    TableWorldSmoke.storeResult(owner, taken);
                    if (taken == Recording.LOCAL) {
                        var barrel = TableWorldSmoke.barrel(owner.serverLevel());
                        serverMenu.getSlot(0).set(barrel.getItem(1).copyWithCount(1));
                        serverMenu.getSlot(1).set(barrel.getItem(7).copyWithCount(1));
                        serverMenu.broadcastChanges();
                    }
                    return true;
                });
            }
            case SAVE -> {
                try (var vorbis = game.getResourceManager().open(ResourceLocation.withDefaultNamespace("sounds/records/cat.ogg"))) {
                    var prefix = vorbis.readNBytes(65_536);
                    if (prefix.length != 65_536) throw new AssertionError("Short Vorbis fixture");
                    DiscHttpFixture.start(prefix);
                    recording = Recording.MP3;
                }
                step = Step.REMOTE_INPUT;
            }
            case REMOTE_INPUT -> {
                if (!menu.getSlot(0).hasItem() || !menu.getSlot(1).hasItem() || !field(screen).isVisible()) return;
                if (recording != Recording.MP3 && recording != Recording.VORBIS && recording != Recording.WAV) {
                    field(screen).setValue(recording.url());
                    step = Step.REMOTE_TAKE;
                } else if (recording != Recording.MP3) {
                    field(screen).setValue(DiscHttpFixture.base + previewPath());
                    step = Step.REMOTE_PREVIEW;
                } else {
                    field(screen).setValue(DiscHttpFixture.base + "/page.mp3");
                    step = Step.REMOTE_REJECT;
                }
            }
            case REMOTE_REJECT -> {
                DiscHttpFixture.jukeboxFinished();
                var error = Component.translatable("screen.etched.etching_table.error.invalid_url");
                if (!DiscHttpFixture.rejectedPageSent || !error.equals(((GuiAccessor) game.gui).getOverlayMessageString())) return;
                if (menu.getSlot(2).hasItem()) throw new AssertionError("HTML became a playable record");
                field(screen).setValue(recording.url());
                step = Step.REMOTE_TAKE;
            }
            case REMOTE_PREVIEW -> {
                DiscHttpFixture.checkRequests();
                var result = menu.getSlot(2).getItem();
                if (!Etched.ETCHED_MUSIC_DISC.get().singleRemoteTrack(result)
                        .map(track -> track.url().equals(DiscHttpFixture.base + previewPath())).orElse(false)) return;
                field(screen).setValue(recording.url());
                step = Step.REMOTE_TAKE;
            }
            case REMOTE_TAKE -> {
                DiscHttpFixture.jukeboxFinished();
                var result = menu.getSlot(2).getItem();
                if (!Etched.ETCHED_MUSIC_DISC.get().getAlbum(result)
                        .map(track -> track.url().equals(recording.url())).orElse(false)) return;
                game.gameMode.handleInventoryMouseClick(menu.containerId, 2, 0, ClickType.QUICK_MOVE, player);
                step = Step.REMOTE_INVENTORY;
            }
            case REMOTE_SAVE -> {
                player.closeContainer();
                if (recording != Recording.SOUNDCLOUD_SET) {
                    recording = Recording.values()[recording.ordinal() + 1];
                    step = Step.REMOTE_REFILL;
                } else {
                    step = Step.COVER;
                }
            }
        }
    }

    private static void checkAlbumJukeboxModels(Minecraft game) {
        var state = game.level.getBlockState(AlbumJukeboxWorldSmoke.POS);
        if (!state.is(Etched.ALBUM_JUKEBOX.get()) || !state.getValue(AlbumJukeboxBlock.HAS_RECORD)) {
            throw new AssertionError("Missing filled album jukebox on client");
        }
        for (boolean filled : new boolean[]{false, true}) {
            var variant = state.setValue(AlbumJukeboxBlock.HAS_RECORD, filled);
            var quads = game.getBlockRenderer().getBlockModel(variant)
                    .getQuads(variant, variant.getValue(AlbumJukeboxBlock.FACING), RandomSource.create(0));
            String sprite = filled ? "etched:block/album_jukebox_front_full" : "etched:block/album_jukebox_front";
            if (quads.size() != 1 || !quads.getFirst().getSprite().contents().name().toString().equals(sprite)) {
                throw new AssertionError("Wrong front texture for album jukebox: " + sprite);
            }
        }
    }

    private static String previewPath() {
        return recording == Recording.VORBIS ? DiscHttpFixture.VORBIS_PREVIEW : DiscHttpFixture.WAV_PREVIEW;
    }

    private static EditBox field(EtchingScreen screen) {
        return screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
    }
}
