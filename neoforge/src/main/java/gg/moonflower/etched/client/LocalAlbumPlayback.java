package gg.moonflower.etched.client;

import gg.moonflower.etched.common.item.LocalRecordPlayback.AlbumTrack;
import gg.moonflower.etched.mixin.client.LevelRendererAccessor;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "etched", value = Dist.CLIENT)
public final class LocalAlbumPlayback {
    private static final Map<BlockPos, LocalAlbumPlayback> albums = new HashMap<>();
    private final JukeboxBlockEntity owner;
    private final Iterator<AlbumTrack> remaining;
    private SoundInstance current;

    private LocalAlbumPlayback(JukeboxBlockEntity owner, List<AlbumTrack> songs) {
        this.owner = owner;
        this.remaining = songs.iterator();
    }

    public static void start(BlockPos pos, List<JukeboxSong> songs) {
        startMixed(pos, songs.stream().map(AlbumTrack::local).toList());
    }

    public static void startMixed(BlockPos pos, List<AlbumTrack> songs) {
        var game = Minecraft.getInstance();
        if (game.level == null || songs.isEmpty() || !game.level.hasChunkAt(pos)
                || !(game.level.getBlockEntity(pos) instanceof JukeboxBlockEntity owner)) return;
        var album = new LocalAlbumPlayback(owner, songs);
        album.resume(game, pos);
    }

    public static void clear() {
        albums.clear();
    }

    private static SoundInstance at(Minecraft game, BlockPos pos) {
        return ((LevelRendererAccessor)game.levelRenderer).etched$playingJukeboxSongs().get(pos);
    }

    private void resume(Minecraft game, BlockPos pos) {
        if (playNextLocalOrStream(game, pos)) albums.put(pos, this);
        else albums.remove(pos);
    }

    /** Returns true while vanilla owns a local sound that needs polling. */
    private boolean playNextLocalOrStream(Minecraft game, BlockPos pos) {
        var entry = remaining.next();
        if (entry.remoteUrl().isPresent()) {
            // While loading or playing, the remote record owns the continuation. Ejection cancels it.
            RemoteRecordPlayback.start(pos, entry.remoteUrl().get(), entry.song().description(),
                    remaining.hasNext() ? () -> resume(game, pos) : null);
            return false;
        }
        game.levelRenderer.playJukeboxSong(Holder.direct(entry.song()), pos);
        current = at(game, pos);
        return true;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (!game.isPaused()) albums.entrySet().removeIf(entry -> entry.getValue().finished(game, entry.getKey()));
    }

    private boolean finished(Minecraft game, BlockPos pos) {
        // Vanilla drops this exact sound on ejection and replaces it on a new start.
        // Only a sound that still belongs to this jukebox can advance the album.
        if (current == null || at(game, pos) != current) return true;
        if (game.level == null || owner.getLevel() != game.level || owner.isRemoved()
                || !game.level.hasChunkAt(pos) || game.level.getBlockEntity(pos) != owner) {
            game.levelRenderer.stopJukeboxSongAndNotifyNearby(pos);
            return true;
        }
        if (game.getSoundManager().isActive(current)) return false;
        if (remaining.hasNext()) return !playNextLocalOrStream(game, pos);
        game.levelRenderer.stopJukeboxSongAndNotifyNearby(pos);
        return true;
    }
}
