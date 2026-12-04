package gg.moonflower.etched.smoke;

import static gg.moonflower.etched.smoke.TableWorldSmoke.INTRO;
import static gg.moonflower.etched.smoke.TableWorldSmoke.OUTRO;

import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import gg.moonflower.etched.neoforge.Etched;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;

@EventBusSubscriber(modid = "etched_smoke", value = Dist.CLIENT)
public final class JukeboxClientSmoke {
    private static final BlockPos POS = TableWorldSmoke.TABLE.east();
    private static final String CAT = "minecraft:music_disc.cat";
    private static final String THIRTEEN = "minecraft:music_disc.13";
    private static final String RECORD_STREAM = "etched:record_stream";
    private enum Sample {
        TABLE(THIRTEEN), REMOTE_PENDING(), REMOTE_PLAY(RECORD_STREAM), VORBIS_PLAY(RECORD_STREAM), WAV_PLAY(RECORD_STREAM), BANDCAMP_PLAY(RECORD_STREAM), BANDCAMP_ALBUM(RECORD_STREAM, RECORD_STREAM), SOUNDCLOUD_SET(RECORD_STREAM, RECORD_STREAM),
        MIXED_END(INTRO, RECORD_STREAM, OUTRO), MIXED_PENDING(), MIXED_EJECT(RECORD_STREAM), PACK("etched_smoke:pack_track"), VANILLA(CAT),
        DISC_END(INTRO, OUTRO), DISC_EJECT(INTRO, CAT),
        ADVANCE(INTRO, CAT), HOPPER(INTRO, CAT), EARLY_EJECTION(THIRTEEN), NATURAL_END(INTRO, OUTRO, INTRO);

        TableWorldSmoke.Recording remoteRecording() {
            return switch (this) {
                case REMOTE_PENDING, REMOTE_PLAY -> TableWorldSmoke.Recording.MP3;
                case VORBIS_PLAY -> TableWorldSmoke.Recording.VORBIS;
                case BANDCAMP_ALBUM -> TableWorldSmoke.Recording.BANDCAMP_ALBUM;
                case SOUNDCLOUD_SET -> TableWorldSmoke.Recording.SOUNDCLOUD_SET;
                case BANDCAMP_PLAY -> TableWorldSmoke.Recording.BANDCAMP;
                case WAV_PLAY -> TableWorldSmoke.Recording.WAV;
                default -> null;
            };
        }

        boolean waitsForEnd() { return this == NATURAL_END || this == DISC_END || this == MIXED_END || this == SOUNDCLOUD_SET; }

        final List<String> expectedStarts;
        Sample(String... expectedStarts) { this.expectedStarts = List.of(expectedStarts); }
    }

    private enum Step { PREPARE, INSERT, HOPPER_BLOCKED, PLAYING, EJECT, STOPPED, RETURN }
    private static Step step = Step.PREPARE;
    private static Sample sample = Sample.TABLE;
    private static int ticks;
    private static int silentTicks;
    private static CompletableFuture<?> serverCheck;
    private static ItemStack expected;
    private static HopperAlbumFeed feed;
    private static CompletableFuture<Boolean> blockedCheck;
    private static final List<SoundInstance> starts = new CopyOnWriteArrayList<>();

    @SubscribeEvent
    public static void onStreamingSource(PlayStreamingSourceEvent event) {
        var sound = event.getSound();
        if (sound.getSource() == SoundSource.RECORDS && sound.getX() == POS.getX() + 0.5
                && sound.getY() == POS.getY() + 0.5 && sound.getZ() == POS.getZ() + 0.5 && event.getChannel().playing()) {
            starts.add(sound);
        }
    }

    static boolean tick(Minecraft game) {
        if (++ticks > 500) throw new AssertionError("Jukebox " + sample + " timed out at " + step + ", starts " + starts);
        var player = game.player;
        var server = game.getSingleplayerServer();
        var id = player.getUUID();
        if (serverCheck != null) {
            if (!serverCheck.isDone()) return false;
            serverCheck.join();
            serverCheck = null;
        }
        if (step != Step.PREPARE) {
            var observed = starts.stream().map(sound -> sound.getLocation().toString()).toList();
            var expectedStarts = sample.expectedStarts;
            if (observed.size() > expectedStarts.size() || !observed.equals(expectedStarts.subList(0, observed.size()))) {
                throw new AssertionError(sample + " unexpectedly played " + observed);
            }
        }
        switch (step) {
            case PREPARE -> {
                starts.clear();
                silentTicks = 0;
                serverCheck = server.submit(() -> prepare(server.getPlayerList().getPlayer(id)));
                step = sample == Sample.HOPPER ? Step.HOPPER_BLOCKED : Step.INSERT;
            }
            case INSERT -> {
                if (!game.level.getBlockState(POS).is(Blocks.JUKEBOX) || !ItemStack.matches(player.getMainHandItem(), expected)) return false;
                click(game);
                step = Step.PLAYING;
            }
            case HOPPER_BLOCKED -> {
                if (blockedCheck == null) blockedCheck = server.submit(feed::releaseAfterBlockedTransfers);
                if (!blockedCheck.isDone()) return false;
                boolean released = blockedCheck.join();
                blockedCheck = null;
                if (!released) return false;
                step = Step.PLAYING;
            }
            case PLAYING -> {
                if (sample == Sample.REMOTE_PENDING || sample == Sample.MIXED_PENDING) {
                    DiscHttpFixture.checkRequests();
                    boolean pending = sample == Sample.MIXED_PENDING ? DiscHttpFixture.coverPending : DiscHttpFixture.pendingOpen;
                    if (!pending || !game.level.getBlockState(POS).getValue(JukeboxBlock.HAS_RECORD)) return false;
                    step = Step.EJECT;
                    return false;
                }
                if (starts.size() < sample.expectedStarts.size() || !player.getMainHandItem().isEmpty() || !game.level.getBlockState(POS).getValue(JukeboxBlock.HAS_RECORD)) return false;
                if (sample.waitsForEnd()) {
                    if (game.getSoundManager().isActive(starts.getLast())) return false;
                    // Keep the record inserted long enough to detect an unwanted restart.
                    if (++silentTicks < 25) return false;
                }
                serverCheck = server.submit(() -> {
                    var level = server.overworld();
                    var box = (JukeboxBlockEntity)level.getBlockEntity(POS);
                    if (!ItemStack.matches(box.getTheItem(), expected) || !box.getSongPlayer().isPlaying()
                            || box.getComparatorOutput() != (sample == Sample.VANILLA ? 2 : 15)) throw new AssertionError("Wrong playing record or signal");
                    if (sample == Sample.HOPPER) feed.checkTransferred();
                    var restored = new JukeboxBlockEntity(POS, box.getBlockState());
                    restored.loadWithComponents(box.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
                    var clock = restored.getSongPlayer();
                    if (!ItemStack.matches(restored.getTheItem(), expected) || !clock.isPlaying()
                            || clock.getTicksSinceSongStarted() != box.getSongPlayer().getTicksSinceSongStarted()) {
                        throw new AssertionError("Jukebox lost its record or playback clock on load");
                    }
                });
                step = Step.EJECT;
            }
            case EJECT -> {
                if (!starts.isEmpty() && !sample.waitsForEnd() && !game.getSoundManager().isActive(starts.getLast())) throw new AssertionError("Song stopped before ejection");
                click(game);
                step = Step.STOPPED;
            }
            case STOPPED -> {
                DiscHttpFixture.checkRequests();
                if (sample == Sample.VORBIS_PLAY && !DiscHttpFixture.vorbisClosed) return false;
                if (sample == Sample.BANDCAMP_ALBUM && !DiscHttpFixture.albumDiscClosed) return false;
                if (sample == Sample.BANDCAMP_PLAY && !DiscHttpFixture.bandcampClosed) return false;
                if (sample == Sample.WAV_PLAY && !DiscHttpFixture.wavClosed) return false;
                if (sample == Sample.MIXED_PENDING && !DiscHttpFixture.coverPendingClosed
                        || sample == Sample.MIXED_EJECT && !DiscHttpFixture.coverPlayingClosed) return false;
                if (sample == Sample.REMOTE_PENDING || sample == Sample.REMOTE_PLAY) {
                    boolean finished = DiscHttpFixture.jukeboxFinished();
                    if (!DiscHttpFixture.pendingClosed || sample == Sample.REMOTE_PLAY && !finished) return false;
                }
                if (game.level.getBlockState(POS).getValue(JukeboxBlock.HAS_RECORD) || starts.stream().anyMatch(game.getSoundManager()::isActive)) return false;
                serverCheck = server.submit(() -> storeEjected(server.getPlayerList().getPlayer(id)));
                step = Step.RETURN;
            }
            case RETURN -> {
                // Allow a stale completion to surface even after the physical item was returned.
                if (ticks < 25) return false;
                if (sample == Sample.NATURAL_END) return true;
                sample = Sample.values()[sample.ordinal() + 1];
                step = Step.PREPARE;
            }
        }
        ticks = 0;
        return false;
    }

    private static void click(Minecraft game) {
        if (!game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND, TableWorldSmoke.hit(POS)).consumesAction()) {
            throw new AssertionError("Jukebox click failed at " + step);
        }
    }

    private static void prepare(ServerPlayer player) {
        var level = player.serverLevel();
        var barrel = TableWorldSmoke.barrel(level);
        if (sample == Sample.TABLE) {
            // This fixture is suspended above the terrain. Catch drops while the client waits for the audio stop.
            for (BlockPos floor : BlockPos.betweenClosed(POS.offset(-3, -1, -3), POS.offset(3, -1, 3))) {
                level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
            }
            level.setBlockAndUpdate(POS, Blocks.JUKEBOX.defaultBlockState());
            expected = barrel.removeItem(8, 1);
        } else if (sample.remoteRecording() != null) {
            expected = sample.remoteRecording().storage(level).removeItem(sample.remoteRecording().slot, 1);
        } else if (sample == Sample.MIXED_END || sample == Sample.MIXED_PENDING || sample == Sample.MIXED_EJECT) {
            var remote = barrel.getItem(TableWorldSmoke.Recording.MP3.slot);
            var local = barrel.getItem(8);
            var track = Etched.ETCHED_MUSIC_DISC.get().getAlbum(local).orElseThrow();
            var intro = local.copy();
            var outro = local.copy();
            EtchedMusicDiscItem.setMusic(intro, track.withUrl(INTRO));
            EtchedMusicDiscItem.setMusic(outro, track.withUrl(OUTRO));
            expected = Etched.ALBUM_COVER.toStack();
            AlbumCoverItem.setCover(expected, local);
            AlbumCoverItem.setRecords(expected, sample == Sample.MIXED_END
                    ? List.of(intro, remote, outro) : List.of(remote, outro));
        } else if (sample == Sample.PACK) {
            if (BuiltInRegistries.SOUND_EVENT.containsKey(ResourceLocation.parse(sample.expectedStarts.getFirst()))) {
                throw new AssertionError("Pack-only fixture unexpectedly registered a server sound");
            }
            expected = barrel.getItem(8).copy();
            var track = Etched.ETCHED_MUSIC_DISC.get().getAlbum(expected).orElseThrow();
            EtchedMusicDiscItem.setMusic(expected, track.withUrl(sample.expectedStarts.getFirst()));
        } else if (sample == Sample.DISC_END || sample == Sample.DISC_EJECT) {
            expected = TableWorldSmoke.multiTrackDisc(level, sample == Sample.DISC_EJECT);
        } else if (sample == Sample.VANILLA) {
            expected = Items.MUSIC_DISC_CAT.getDefaultInstance();
            expected.set(DataComponents.CUSTOM_NAME, Component.literal("Jukebox control"));
        }
        if (sample == Sample.ADVANCE || sample == Sample.HOPPER || sample == Sample.EARLY_EJECTION || sample == Sample.NATURAL_END) {
            var disc = barrel.getItem(8);
            var intro = disc.copy();
            var track = Etched.ETCHED_MUSIC_DISC.get().getAlbum(disc).orElseThrow();
            EtchedMusicDiscItem.setMusic(intro, track.withUrl(INTRO));
            expected = Etched.ALBUM_COVER.toStack();
            AlbumCoverItem.setCover(expected, disc);
            var records = switch (sample) {
                case ADVANCE, HOPPER -> List.of(intro, Items.MUSIC_DISC_CAT.getDefaultInstance());
                case EARLY_EJECTION -> List.of(disc, intro);
                case NATURAL_END -> {
                    var multi = disc.copy();
                    // The album header must never be treated as an audio track.
                    EtchedMusicDiscItem.setMusic(multi, track, track.withUrl(INTRO), track.withUrl(OUTRO));
                    yield List.of(multi, intro);
                }
                default -> throw new AssertionError(sample);
            };
            AlbumCoverItem.setRecords(expected, records);
        }
        if (sample == Sample.HOPPER) {
            if (!player.getMainHandItem().isEmpty()) throw new AssertionError("Hopper test needs an empty hand");
            feed = new HopperAlbumFeed(level, POS, expected);
            return;
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, expected.copy());
        player.inventoryMenu.broadcastChanges();
    }

    private static void storeEjected(ServerPlayer player) {
        var level = player.serverLevel();
        var box = (JukeboxBlockEntity)level.getBlockEntity(POS);
        if (box.getSongPlayer().isPlaying() || !box.getTheItem().isEmpty() || box.getComparatorOutput() != 0) {
            throw new AssertionError("Jukebox still occupied or playing");
        }
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(POS).inflate(4), entity -> ItemStack.matches(entity.getItem(), expected));
        ItemStack returned;
        if (drops.size() == 1) {
            var drop = drops.getFirst();
            returned = drop.getItem().copy();
            drop.discard();
        } else {
            // Pickup can precede the audio engine acknowledging the stop on a slower client.
            int slot = player.getInventory().findSlotMatchingItem(expected);
            if (!drops.isEmpty() || slot < 0 || !ItemStack.matches(player.getInventory().getItem(slot), expected)) {
                throw new AssertionError("Missing or duplicate ejected " + expected);
            }
            returned = player.getInventory().removeItemNoUpdate(slot);
        }
        if (sample == Sample.TABLE) {
            TableWorldSmoke.barrel(level).setItem(8, returned);
            TableWorldSmoke.checkSavedRecording(level);
        } else if (sample.remoteRecording() != null) {
            var recording = sample.remoteRecording();
            recording.storage(level).setItem(recording.slot, returned);
            TableWorldSmoke.checkRemoteDisc(level, recording);
        } else if (sample == Sample.DISC_EJECT) {
            TableWorldSmoke.barrel(level).setItem(TableWorldSmoke.EJECTED_MULTI_DISC_SLOT, returned);
            TableWorldSmoke.checkSavedMultiTrackDisc(level);
        }
    }
}
