package gg.moonflower.etched.client;

import gg.moonflower.etched.client.radio.RadioCancellation;
import gg.moonflower.etched.client.radio.RadioKey;
import gg.moonflower.etched.client.radio.RadioStatusMessages;
import gg.moonflower.etched.client.radio.RecordStreamLoader;
import gg.moonflower.etched.client.radio.sound.RadioSoundInstance;
import gg.moonflower.etched.client.radio.stream.RadioAudioStream;
import gg.moonflower.etched.common.block.AlbumJukeboxBlock;
import gg.moonflower.etched.common.blockentity.AlbumJukeboxBlockEntity;
import gg.moonflower.etched.common.item.LocalRecordPlayback;
import gg.moonflower.etched.common.item.LocalRecordPlayback.AlbumTrack;
import gg.moonflower.etched.common.menu.AlbumJukeboxMenu;
import gg.moonflower.etched.neoforge.Etched;
import gg.moonflower.etched.common.network.play.SelectAlbumTrackPacket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "etched", value = Dist.CLIENT)
public final class AlbumJukeboxPlayback {
    private static final Map<AlbumJukeboxBlockEntity, AlbumJukeboxPlayback> players = new HashMap<>();

    public record NowPlaying(int slot, int number, int total, Component title) {}
    private record SlotTrack(int sourceIndex, AlbumTrack entry) {}

    private final AlbumJukeboxBlockEntity box;
    private int slot;
    private int track;
    private ItemStack record = ItemStack.EMPTY;
    private List<SlotTrack> songs = List.of();
    private SoundInstance current;
    private RecordStreamLoader.Load load;
    private boolean inventoryChanged = true;

    private AlbumJukeboxPlayback(AlbumJukeboxBlockEntity box) {
        this.box = box;
    }

    public static void inventoryChanged(AlbumJukeboxBlockEntity box) {
        players.computeIfAbsent(box, AlbumJukeboxPlayback::new).inventoryChanged = true;
    }

    public static boolean isPlaying(AlbumJukeboxBlockEntity box) {
        var player = players.get(box);
        return player != null && player.current != null && Minecraft.getInstance().getSoundManager().isActive(player.current);
    }

    public static void soundReloaded() {
        players.values().forEach(player -> player.reset(Minecraft.getInstance()));
    }

    @Nullable
    private static AlbumJukeboxPlayback forMenu(AlbumJukeboxMenu menu) {
        var game = Minecraft.getInstance();
        if (game.player == null || game.player.containerMenu != menu || game.level == null
                || !game.level.hasChunkAt(menu.pos())
                || !(game.level.getBlockEntity(menu.pos()) instanceof AlbumJukeboxBlockEntity box)
                || box.getBlockState().getValue(AlbumJukeboxBlock.POWERED)) return null;
        return players.get(box);
    }

    @Nullable
    public static NowPlaying nowPlaying(AlbumJukeboxMenu menu) {
        var player = forMenu(menu);
        if (player == null || (player.current == null && player.load == null) || !ItemStack.matches(menu.getSlot(player.slot).getItem(), player.record)) return null;
        return new NowPlaying(player.slot, player.track + 1, player.songs.size(), player.songs.get(player.track).entry().song().description());
    }

    public static void skip(AlbumJukeboxMenu menu, boolean forward) {
        var game = Minecraft.getInstance();
        var player = forMenu(menu);
        if (player == null || game.player.isSpectator() || player.muted(game) || player.songs.isEmpty()
                || !ItemStack.matches(player.record, player.box.getItem(player.slot))
                || !ItemStack.matches(player.record, menu.getSlot(player.slot).getItem())) return;
        player.advance(game, forward);
        if (!player.songs.isEmpty()) {
            var selected = player.songs.get(player.track);
            PacketDistributor.sendToServer(new SelectAlbumTrackPacket(menu.containerId, player.slot, selected.sourceIndex(),
                    selected.entry().selectionId()));
        }
    }

    public static void receive(SelectAlbumTrackPacket packet) {
        var game = Minecraft.getInstance();
        if (game.player == null || !(game.player.containerMenu instanceof AlbumJukeboxMenu menu)
                || packet.containerId() != menu.containerId) return;
        var player = forMenu(menu);
        if (player == null || packet.slot() < 0 || packet.slot() >= player.box.getContainerSize() || player.muted(game)) return;
        var songs = player.slotTracks(game, packet.slot());
        for (int i = 0; i < songs.size(); i++) {
            var candidate = songs.get(i);
            if (candidate.sourceIndex() == packet.track() && candidate.entry().selectionId().equals(packet.sound())) {
                player.start(game, packet.slot(), songs, i);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        players.values().removeIf(player -> {
            var box = player.box;
            var pos = box.getBlockPos();
            if (box.isRemoved() || game.level == null || box.getLevel() != game.level
                    || !game.level.hasChunkAt(pos) || game.level.getBlockEntity(pos) != box) {
                player.stop(game);
                return true;
            }
            if (!game.isPaused()) player.update(game);
            return false;
        });
    }

    private boolean muted(Minecraft game) {
        return game.options.getSoundSourceVolume(SoundSource.RECORDS) == 0
                || game.options.getSoundSourceVolume(SoundSource.MASTER) == 0;
    }

    private void update(Minecraft game) {
        if (box.getBlockState().getValue(AlbumJukeboxBlock.POWERED) || muted(game)) {
            reset(game);
            return;
        }
        if (inventoryChanged) {
            inventoryChanged = false;
            if (songs.isEmpty() || !ItemStack.matches(box.getItem(slot), record)) {
                stop(game);
                playFromSlot(game, slot, true);
                return;
            }
        }
        if (load != null && current == null) {
            startReadyStream(game);
            return;
        }
        if (current == null) return;
        if (game.getSoundManager().isActive(current)) {
            notifyNearby(true);
        } else if (load == null) {
            advance(game, true);
        } else {
            var end = load.stream().join().termination().toCompletableFuture().getNow(null);
            if (end != null && end.state() == RadioAudioStream.TerminalState.EOF) advance(game, true);
            else if (end != null && end.state() == RadioAudioStream.TerminalState.FAILED) downloadFailed(game, end.failure());
            else stopSound(game);
        }
    }

    private void startReadyStream(Minecraft game) {
        var ready = load.stream();
        if (!ready.isDone()) return;
        if (ready.isCompletedExceptionally()) {
            downloadFailed(game, ready.isCancelled() ? null : ready.exceptionNow());
            return;
        }
        var audio = ready.join();
        if (!load.transfer(audio)) {
            downloadFailed(game, null);
            return;
        }
        var pos = box.getBlockPos();
        boolean muffled = game.level.getBlockState(pos.above()).is(BlockTags.WOOL);
        current = new RadioSoundInstance(LocalRecordPlayback.REMOTE_SOUND, new RadioKey(game.level.dimension(), pos),
                0, audio, new RadioCancellation(), muffled ? 2 : 4, muffled ? 8 : 16, () -> {}, () -> {});
        startSound(game);
    }

    private void advance(Minecraft game, boolean forward) {
        int step = forward ? 1 : -1;
        int next = track + step;
        if (next >= 0 && next < songs.size()) {
            track = next;
            play(game);
        } else {
            playFromSlot(game, slot + step, forward);
        }
    }

    private List<SlotTrack> slotTracks(Minecraft game, int slot) {
        var stack = box.getItem(slot);
        if (stack.isEmpty()) return List.of();
        var songs = new ArrayList<SlotTrack>();
        var candidates = LocalRecordPlayback.tracksInSlot(stack, game.level.registryAccess()).iterator();
        for (int sourceIndex = 0; candidates.hasNext(); sourceIndex++) {
            var entry = candidates.next();
            if (entry.remoteUrl().isEmpty()) {
                var sounds = game.getSoundManager().getSoundEvent(entry.song().soundEvent().value().getLocation());
                if (sounds == null || sounds.getWeight() == 0) continue;
            }
            songs.add(new SlotTrack(sourceIndex, entry));
        }
        return songs;
    }

    private void playFromSlot(Minecraft game, int firstSlot, boolean forward) {
        int size = box.getContainerSize();
        for (int offset = 0; offset < size; offset++) {
            int candidate = Math.floorMod(firstSlot + (forward ? offset : -offset), size);
            var available = slotTracks(game, candidate);
            if (available.isEmpty()) continue;
            start(game, candidate, available, forward ? 0 : available.size() - 1);
            return;
        }
        stop(game);
        slot = 0;
    }

    private void start(Minecraft game, int slot, List<SlotTrack> songs, int track) {
        this.slot = slot;
        this.songs = songs;
        this.track = track;
        record = box.getItem(slot).copy();
        play(game);
    }

    private void play(Minecraft game) {
        stopSound(game);
        var entry = songs.get(track).entry();
        if (entry.remoteUrl().isPresent()) {
            load = RecordStreamLoader.getInstance().open(entry.remoteUrl().get(), Etched.FORCE_STEREO.get());
            return;
        }
        var pos = box.getBlockPos();
        var above = game.level.getBlockState(pos.above());
        current = new SimpleSoundInstance(entry.song().soundEvent().value(), SoundSource.RECORDS,
                above.is(BlockTags.WOOL) ? 2F : 4F, 1F, SoundInstance.createUnseededRandom(), pos);
        startSound(game);
    }

    private void startSound(Minecraft game) {
        var pos = box.getBlockPos();
        game.getSoundManager().play(current);
        // A refused sound has no channel whose completion could advance the record.
        if (!game.getSoundManager().isActive(current)) {
            stop(game);
            return;
        }
        if (game.level.getBlockState(pos.above()).isAir() && game.player != null && game.player.distanceToSqr(pos.getCenter()) <= 4096) {
            game.gui.setNowPlaying(songs.get(track).entry().song().description());
        }
        notifyNearby(true);
    }

    private void notifyNearby(boolean playing) {
        var pos = box.getBlockPos();
        for (var entity : box.getLevel().getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3.45))) {
            entity.setRecordPlayingNearby(pos, playing);
        }
    }

    private void downloadFailed(Minecraft game, @Nullable Throwable failure) {
        game.gui.setOverlayMessage(RadioStatusMessages.forRecordFailure(songs.get(track).entry().song().description(), failure), true);
        // Keep the slot selected so the listener can skip a broken track without retrying it every tick.
        stopSound(game);
    }

    private void stopSound(Minecraft game) {
        if (load != null) {
            if (current instanceof RadioSoundInstance stream) stream.requestStop();
            load.close();
            load = null;
        }
        if (current != null) {
            game.getSoundManager().stop(current);
            if (game.level != null && box.getLevel() == game.level) notifyNearby(false);
            current = null;
        }
    }

    private void stop(Minecraft game) {
        stopSound(game);
        record = ItemStack.EMPTY;
        songs = List.of();
    }

    private void reset(Minecraft game) {
        stop(game);
        slot = 0;
        inventoryChanged = true;
    }
}
