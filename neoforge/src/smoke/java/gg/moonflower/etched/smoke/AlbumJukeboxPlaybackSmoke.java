package gg.moonflower.etched.smoke;

import static gg.moonflower.etched.smoke.TableWorldSmoke.INTRO;
import static gg.moonflower.etched.smoke.TableWorldSmoke.OUTRO;

import gg.moonflower.etched.common.blockentity.AlbumJukeboxBlockEntity;
import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.neoforge.Etched;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;

@EventBusSubscriber(modid = "etched_smoke", value = Dist.CLIENT)
public final class AlbumJukeboxPlaybackSmoke {
    private static final String COVER = "etched_smoke:album_cover_track";
    private static final String CAT = "minecraft:music_disc.cat";
    private static final BlockPos POS = AlbumJukeboxWorldSmoke.POS.south(3);
    private static final List<SoundInstance> starts = new CopyOnWriteArrayList<>();
    private static volatile boolean savedBoxStarted;
    private static final List<String> expected = List.of(INTRO, OUTRO, COVER, INTRO, OUTRO, CAT, INTRO, CAT, CAT);
    private enum Step { PLACE, LOOP, LONG_TRACK, POWERED, RESUMED, NEXT_SLOT, EMPTY, REFILLED, BROKEN }
    private static Step step = Step.PLACE;
    private static int ticks;
    private static CompletableFuture<Void> pending;

    @SubscribeEvent
    public static void onStreamingSource(PlayStreamingSourceEvent event) {
        var sound = event.getSound();
        if (sound.getSource() != SoundSource.RECORDS || !event.getChannel().playing()) return;
        var pos = BlockPos.containing(sound.getX(), sound.getY(), sound.getZ());
        if (pos.equals(AlbumJukeboxWorldSmoke.POS) && sound.getLocation().toString().equals(CAT)) savedBoxStarted = true;
        if (pos.equals(POS)) starts.add(sound);
    }

    static boolean tick(Minecraft game) {
        if (++ticks > 500) throw new AssertionError("Album playback timed out at " + step + " with " + observed());
        if (pending != null) {
            if (!pending.isDone()) return false;
            pending.join();
            pending = null;
        }
        var observed = observed();
        if (observed.size() > expected.size() || !observed.equals(expected.subList(0, observed.size()))) {
            throw new AssertionError("Unexpected album jukebox starts at " + step + ": " + observed);
        }
        switch (step) {
            case PLACE -> {
                if (!savedBoxStarted) throw new AssertionError("Saved album jukebox did not start Cat on chunk load");
                mutate(game, level -> {
                    level.setBlockAndUpdate(POS, Etched.ALBUM_JUKEBOX.get().defaultBlockState());
                    var multi = TableWorldSmoke.multiTrackDisc(level, false);
                    var single = multi.copy();
                    var song = Etched.ETCHED_MUSIC_DISC.get().getAlbum(single).orElseThrow().withUrl(COVER);
                    EtchedMusicDiscItem.setMusic(single, song);
                    var cover = Etched.ALBUM_COVER.toStack();
                    AlbumCoverItem.setRecords(cover, List.of(single));
                    box(level).setItem(2, multi);
                    box(level).setItem(7, cover);
                });
                step = Step.LOOP;
            }
            case LOOP -> {
                if (observed.size() < 4) return false;
                mutate(game, level -> box(level).setItem(7, Items.MUSIC_DISC_CAT.getDefaultInstance()));
                step = Step.LONG_TRACK;
            }
            case LONG_TRACK -> {
                if (observed.size() < 6) return false;
                NoteParticleSmoke.check(game.level, POS, 1.2D, true);
                mutate(game, level -> level.setBlockAndUpdate(POS.east(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
                step = Step.POWERED;
            }
            case POWERED -> {
                if (!silent(game, 6)) return false;
                NoteParticleSmoke.check(game.level, POS, 1.2D, false);
                mutate(game, level -> level.removeBlock(POS.east(), false));
                step = Step.RESUMED;
            }
            case RESUMED -> {
                if (observed.size() < 7) return false;
                mutate(game, level -> box(level).removeItem(2, 1));
                step = Step.NEXT_SLOT;
            }
            case NEXT_SLOT -> {
                if (observed.size() < 8) return false;
                mutate(game, level -> box(level).removeItem(7, 1));
                step = Step.EMPTY;
            }
            case EMPTY -> {
                if (!silent(game, 8)) return false;
                mutate(game, level -> box(level).setItem(8, Items.MUSIC_DISC_CAT.getDefaultInstance()));
                step = Step.REFILLED;
            }
            case REFILLED -> {
                if (observed.size() < 9) return false;
                mutate(game, level -> level.removeBlock(POS, false));
                step = Step.BROKEN;
            }
            case BROKEN -> {
                if (!silent(game, expected.size())) return false;
                com.mojang.logging.LogUtils.getLogger().info("Album jukebox positional starts: {}", observed);
                return true;
            }
        }
        ticks = 0;
        return false;
    }

    private static List<String> observed() {
        return starts.stream().map(sound -> sound.getLocation().toString()).toList();
    }

    private static boolean silent(Minecraft game, int count) {
        if (starts.size() != count) throw new AssertionError("Unexpected restart at " + step + ": " + observed());
        return ticks >= 40 && starts.stream().noneMatch(game.getSoundManager()::isActive);
    }

    private static void mutate(Minecraft game, Consumer<ServerLevel> change) {
        var server = game.getSingleplayerServer();
        pending = server.submit(() -> change.accept(server.overworld()));
    }

    private static AlbumJukeboxBlockEntity box(ServerLevel level) {
        return (AlbumJukeboxBlockEntity) level.getBlockEntity(POS);
    }
}
