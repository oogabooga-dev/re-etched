package gg.moonflower.etched.client;

import gg.moonflower.etched.common.block.AlbumJukeboxBlock;
import gg.moonflower.etched.common.blockentity.AlbumJukeboxBlockEntity;
import gg.moonflower.etched.common.item.LocalRecordPlayback;
import gg.moonflower.etched.common.menu.AlbumJukeboxMenu;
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
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "etched", value = Dist.CLIENT)
public final class AlbumJukeboxPlayback {
    private static final Map<AlbumJukeboxBlockEntity, AlbumJukeboxPlayback> players = new HashMap<>();

    public record NowPlaying(int slot, int number, int total, Component title) {}
    private record LocalTrack(int sourceIndex, JukeboxSong song) {}

    private final AlbumJukeboxBlockEntity box;
    private int slot;
    private int track;
    private ItemStack record = ItemStack.EMPTY;
    private List<LocalTrack> songs = List.of();
    private SoundInstance current;
    private boolean inventoryChanged = true;

    private AlbumJukeboxPlayback(AlbumJukeboxBlockEntity box) {
        this.box = box;
    }

    public static void inventoryChanged(AlbumJukeboxBlockEntity box) {
        players.computeIfAbsent(box, AlbumJukeboxPlayback::new).inventoryChanged = true;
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
        if (player == null || player.current == null || !ItemStack.matches(menu.getSlot(player.slot).getItem(), player.record)) return null;
        return new NowPlaying(player.slot, player.track + 1, player.songs.size(), player.songs.get(player.track).song().description());
    }

    public static void skip(AlbumJukeboxMenu menu, boolean forward) {
        var game = Minecraft.getInstance();
        var player = forMenu(menu);
        if (player == null || game.player.isSpectator() || player.muted(game) || player.current == null
                || !ItemStack.matches(player.record, player.box.getItem(player.slot))
                || !ItemStack.matches(player.record, menu.getSlot(player.slot).getItem())) return;
        player.advance(game, forward);
        if (player.current != null) {
            var selected = player.songs.get(player.track);
            PacketDistributor.sendToServer(new SelectAlbumTrackPacket(menu.containerId, player.slot, selected.sourceIndex(),
                    selected.song().soundEvent().value().getLocation()));
        }
    }

    public static void receive(SelectAlbumTrackPacket packet) {
        var game = Minecraft.getInstance();
        if (game.player == null || !(game.player.containerMenu instanceof AlbumJukeboxMenu menu)
                || packet.containerId() != menu.containerId) return;
        var player = forMenu(menu);
        if (player == null || packet.slot() < 0 || packet.slot() >= player.box.getContainerSize() || player.muted(game)) return;
        var songs = player.localSongs(game, packet.slot());
        for (int i = 0; i < songs.size(); i++) {
            var entry = songs.get(i);
            if (entry.sourceIndex() == packet.track() && entry.song().soundEvent().value().getLocation().equals(packet.sound())) {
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
            if (current == null || !ItemStack.matches(box.getItem(slot), record)) {
                stop(game);
                playFromSlot(game, slot, true);
                return;
            }
        }
        if (current == null) return;
        if (game.getSoundManager().isActive(current)) {
            notifyNearby(true);
        } else {
            advance(game, true);
        }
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

    private List<LocalTrack> localSongs(Minecraft game, int slot) {
        var stack = box.getItem(slot);
        if (stack.isEmpty()) return List.of();
        var songs = new ArrayList<LocalTrack>();
        var candidates = LocalRecordPlayback.albumSongs(stack, game.level.registryAccess()).iterator();
        for (int sourceIndex = 0; candidates.hasNext(); sourceIndex++) {
            var song = candidates.next();
            var sounds = game.getSoundManager().getSoundEvent(song.soundEvent().value().getLocation());
            if (sounds != null && sounds.getWeight() > 0) songs.add(new LocalTrack(sourceIndex, song));
        }
        return songs;
    }

    private void playFromSlot(Minecraft game, int firstSlot, boolean forward) {
        int size = box.getContainerSize();
        for (int offset = 0; offset < size; offset++) {
            int candidate = Math.floorMod(firstSlot + (forward ? offset : -offset), size);
            var available = localSongs(game, candidate);
            if (available.isEmpty()) continue;
            start(game, candidate, available, forward ? 0 : available.size() - 1);
            return;
        }
        stop(game);
        slot = 0;
    }

    private void start(Minecraft game, int slot, List<LocalTrack> songs, int track) {
        this.slot = slot;
        this.songs = songs;
        this.track = track;
        record = box.getItem(slot).copy();
        play(game);
    }

    private void play(Minecraft game) {
        if (current != null) game.getSoundManager().stop(current);
        var pos = box.getBlockPos();
        var above = game.level.getBlockState(pos.above());
        var song = songs.get(track).song();
        current = new SimpleSoundInstance(song.soundEvent().value(), SoundSource.RECORDS,
                above.is(BlockTags.WOOL) ? 2F : 4F, 1F, SoundInstance.createUnseededRandom(), pos);
        game.getSoundManager().play(current);
        // A refused sound has no channel whose completion could advance the record.
        if (!game.getSoundManager().isActive(current)) {
            stop(game);
            return;
        }
        if (above.isAir() && game.player != null && game.player.distanceToSqr(pos.getCenter()) <= 4096) {
            game.gui.setNowPlaying(song.description());
        }
        notifyNearby(true);
    }

    private void notifyNearby(boolean playing) {
        var pos = box.getBlockPos();
        for (var entity : box.getLevel().getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3.45))) {
            entity.setRecordPlayingNearby(pos, playing);
        }
    }

    private void stop(Minecraft game) {
        if (current != null) {
            game.getSoundManager().stop(current);
            if (game.level != null && box.getLevel() == game.level) notifyNearby(false);
            current = null;
        }
        record = ItemStack.EMPTY;
        songs = List.of();
    }

    private void reset(Minecraft game) {
        stop(game);
        slot = 0;
        inventoryChanged = true;
    }
}
