package gg.moonflower.etched.common.item;

import gg.moonflower.etched.api.record.TrackData;
import gg.moonflower.etched.neoforge.Etched;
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
        var records = stack.getItem() instanceof AlbumCoverItem ? AlbumCoverItem.getRecords(stack).stream() : Stream.of(stack);
        return records.flatMap(record -> {
            if (record.has(DataComponents.JUKEBOX_PLAYABLE)) {
                return JukeboxSong.fromStack(lookup, record).stream().map(Holder::value);
            }
            if (!(record.getItem() instanceof EtchedMusicDiscItem disc)) return Stream.empty();
            return disc.localTracks(record).map(track -> engravedSong(track, UNTIL_EJECTED));
        });
    }

    public static Optional<JukeboxSong> serverSong(ItemStack stack, HolderLookup.Provider lookup) {
        if (usesQueue(stack)) {
            // Each client advances on actual audio completion. The first song's duration
            // must not stop subsequent tracks, whose lengths may be resource-pack specific.
            return albumSongs(stack, lookup).findFirst().map(first ->
                    new JukeboxSong(first.soundEvent(), first.description(), UNTIL_EJECTED, 15));
        }
        if (!(stack.getItem() instanceof EtchedMusicDiscItem disc)) return Optional.empty();
        var remote = disc.singleRemoteTrack(stack);
        if (remote.isPresent()) {
            return Optional.of(new JukeboxSong(Holder.direct(REMOTE_SOUND),
                    remote.get().getDisplayName(), UNTIL_EJECTED, 15));
        }
        return disc.singleLocalTrack(stack).map(track -> {
            var id = ResourceLocation.parse(track.url());
            float seconds = lookup.lookupOrThrow(Registries.JUKEBOX_SONG).listElements().map(Holder::value)
                    .filter(song -> song.soundEvent().value().getLocation().equals(id))
                    .map(JukeboxSong::lengthInSeconds).findFirst().orElse(UNTIL_EJECTED);
            return engravedSong(track, seconds);
        });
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
