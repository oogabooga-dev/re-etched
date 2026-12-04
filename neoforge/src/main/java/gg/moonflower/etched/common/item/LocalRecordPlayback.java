package gg.moonflower.etched.common.item;

import com.google.common.hash.Hashing;
import gg.moonflower.etched.api.record.TrackData;
import gg.moonflower.etched.neoforge.Etched;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;

public final class LocalRecordPlayback {
    public static final SoundEvent REMOTE_SOUND = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath("etched", "record_stream"));

    // Pack-only sounds have no server duration. Keep the 4.x playing state until ejection,
    // leaving room for the end padding in vanilla's integer tick counter.
    private static final float UNTIL_EJECTED = 100_000_000F;

    private LocalRecordPlayback() {}

    public static boolean handles(ItemStack stack) {
        return !stack.has(DataComponents.JUKEBOX_PLAYABLE)
                && (stack.getItem() instanceof EtchedMusicDiscItem || stack.getItem() instanceof AlbumCoverItem);
    }

    public static boolean usesQueue(ItemStack stack) {
        if (stack.getItem() instanceof AlbumCoverItem) return true;
        var recording = stack.get(Etched.RECORDING.get());
        return stack.getItem() instanceof EtchedMusicDiscItem && recording != null && recording.hasAlbumHeader();
    }

    public static Stream<JukeboxSong> albumSongs(ItemStack stack, HolderLookup.Provider lookup) {
        return records(stack).flatMap(record -> localSongs(record, lookup));
    }

    private static Stream<ItemStack> records(ItemStack stack) {
        return stack.getItem() instanceof AlbumCoverItem ? AlbumCoverItem.getRecords(stack).stream() : Stream.of(stack);
    }

    private static Stream<JukeboxSong> localSongs(ItemStack record, HolderLookup.Provider lookup) {
        if (record.has(DataComponents.JUKEBOX_PLAYABLE)) {
            return JukeboxSong.fromStack(lookup, record).stream().map(Holder::value);
        }
        if (!(record.getItem() instanceof EtchedMusicDiscItem disc)) return Stream.empty();
        return disc.localTracks(record).map(track -> engravedSong(track, UNTIL_EJECTED));
    }

    public record AlbumTrack(JukeboxSong song, Optional<String> remoteUrl) {
        public ResourceLocation selectionId() {
            if (remoteUrl.isEmpty()) return song.soundEvent().value().getLocation();
            // The selection packet carries a resource ID. Distinguish URLs even when the slot and index are reused.
            var hash = Hashing.sha256().hashString(remoteUrl.get(), StandardCharsets.UTF_8);
            return ResourceLocation.fromNamespaceAndPath("etched", "remote_record/" + hash);
        }

        public static AlbumTrack local(JukeboxSong song) {
            return new AlbumTrack(song, Optional.empty());
        }
    }

    public static Stream<AlbumTrack> albumTracks(ItemStack stack, HolderLookup.Provider lookup) {
        if (!(stack.getItem() instanceof AlbumCoverItem)) return localSongs(stack, lookup).map(AlbumTrack::local);
        return tracksInSlot(stack, lookup);
    }

    public static Stream<AlbumTrack> tracksInSlot(ItemStack stack, HolderLookup.Provider lookup) {
        return records(stack).flatMap(record -> {
            if (record.has(DataComponents.JUKEBOX_PLAYABLE) || !(record.getItem() instanceof EtchedMusicDiscItem)) {
                return localSongs(record, lookup).map(AlbumTrack::local);
            }
            var recording = record.get(Etched.RECORDING.get());
            if (recording == null) return Stream.empty();
            return recording.tracks().stream().<AlbumTrack>mapMulti((track, songs) -> {
                if (TrackData.localSoundId(track.url()) != null) {
                    songs.accept(AlbumTrack.local(engravedSong(track, UNTIL_EJECTED)));
                } else {
                    var url = TrackData.remoteUrl(track.url());
                    if (url != null) songs.accept(new AlbumTrack(remoteSong(track), Optional.of(url)));
                }
            });
        });
    }

    public static Optional<JukeboxSong> serverSong(ItemStack stack, HolderLookup.Provider lookup) {
        if (usesQueue(stack)) {
            // Each client advances on actual audio completion. The first song's duration
            // must not stop subsequent tracks, whose lengths may be resource-pack specific.
            return albumTracks(stack, lookup).map(AlbumTrack::song).findFirst().map(first ->
                    new JukeboxSong(first.soundEvent(), first.description(), UNTIL_EJECTED, 15));
        }
        if (!(stack.getItem() instanceof EtchedMusicDiscItem disc)) return Optional.empty();
        var remote = disc.singleRemoteTrack(stack);
        if (remote.isPresent()) {
            return Optional.of(remoteSong(remote.get()));
        }
        return disc.singleLocalTrack(stack).map(track -> {
            var id = ResourceLocation.parse(track.url());
            float seconds = lookup.lookupOrThrow(Registries.JUKEBOX_SONG).listElements().map(Holder::value)
                    .filter(song -> song.soundEvent().value().getLocation().equals(id))
                    .map(JukeboxSong::lengthInSeconds).findFirst().orElse(UNTIL_EJECTED);
            return engravedSong(track, seconds);
        });
    }

    private static JukeboxSong remoteSong(TrackData track) {
        return new JukeboxSong(Holder.direct(REMOTE_SOUND), track.getDisplayName(), UNTIL_EJECTED, 15);
    }

    private static JukeboxSong engravedSong(TrackData track, float seconds) {
        return new JukeboxSong(Holder.direct(SoundEvent.createVariableRangeEvent(ResourceLocation.parse(track.url()))),
                track.getDisplayName(), seconds, 15);
    }

    static InteractionResult insert(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var state = level.getBlockState(pos);
        var stack = context.getItemInHand();
        if (!state.is(Blocks.JUKEBOX) || state.getValue(JukeboxBlock.HAS_RECORD)
                || !(level.getBlockEntity(pos) instanceof JukeboxBlockEntity jukebox)
                || serverSong(stack, level.registryAccess()).isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide) {
            var player = context.getPlayer();
            jukebox.setTheItem(stack.consumeAndReturn(1, player));
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, state));
            if (player != null) player.awardStat(Stats.PLAY_RECORD);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
