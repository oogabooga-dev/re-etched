package gg.moonflower.etched.client;

import gg.moonflower.etched.api.record.TrackData;
import gg.moonflower.etched.client.radio.RadioCancellation;
import gg.moonflower.etched.client.radio.RadioKey;
import gg.moonflower.etched.client.radio.RecordStreamLoader;
import gg.moonflower.etched.client.radio.sound.RadioSoundInstance;
import gg.moonflower.etched.client.radio.stream.RadioAudioStream;
import gg.moonflower.etched.common.item.LocalRecordPlayback;
import gg.moonflower.etched.common.network.play.PlayRemoteRecordPacket;
import gg.moonflower.etched.mixin.client.LevelRendererAccessor;
import gg.moonflower.etched.neoforge.Etched;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "etched", value = Dist.CLIENT)
public final class RemoteRecordPlayback {
    private static final Map<BlockPos, RemoteRecordPlayback> records = new HashMap<>();
    private final JukeboxBlockEntity owner;
    private final RecordStreamLoader.Load load;
    private final RadioCancellation cancellation = new RadioCancellation();

    private RemoteRecordPlayback(JukeboxBlockEntity owner, String url) {
        this.owner = owner;
        load = RecordStreamLoader.getInstance().open(url, Etched.FORCE_STEREO.get());
    }

    public static void start(PlayRemoteRecordPacket packet) {
        var game = Minecraft.getInstance();
        var pos = packet.pos();
        if (game.level == null || !game.level.hasChunkAt(pos) || TrackData.remoteUrl(packet.url()) == null
                || !(game.level.getBlockEntity(pos) instanceof JukeboxBlockEntity owner)) return;
        game.levelRenderer.stopJukeboxSongAndNotifyNearby(pos);
        var record = new RemoteRecordPlayback(owner, packet.url());
        records.put(pos, record);
        record.load.stream().whenCompleteAsync((audio, failure) -> {
            if (records.get(pos) != record) return;
            if (!record.hasOwner(game)) {
                stop(pos);
            } else if (failure != null) {
                game.gui.setOverlayMessage(Component.translatable("record.etched.downloadFail", packet.title()), true);
                stop(pos);
            } else {
                record.play(game, packet, audio);
            }
        }, game);
    }

    private boolean hasOwner(Minecraft game) {
        return game.level != null && game.level == owner.getLevel() && !owner.isRemoved()
                && game.level.hasChunkAt(owner.getBlockPos()) && game.level.getBlockEntity(owner.getBlockPos()) == owner;
    }

    private void play(Minecraft game, PlayRemoteRecordPacket packet, RadioAudioStream audio) {
        var pos = packet.pos();
        if (!load.transfer(audio)) {
            stop(pos);
            return;
        }
        var above = game.level.getBlockState(pos.above());
        boolean muffled = above.is(BlockTags.WOOL);
        var renderer = (LevelRendererAccessor) game.levelRenderer;
        var sound = new RadioSoundInstance(LocalRecordPlayback.REMOTE_SOUND, new RadioKey(game.level.dimension(), pos), 0, audio, cancellation,
                muffled ? 2 : 4, muffled ? 8 : 16, () -> game.execute(() -> {
                    if (records.get(pos) != this || !hasOwner(game)) return;
                    if (above.isAir() && game.player != null && game.player.distanceToSqr(pos.getCenter()) <= 4096) {
                        game.gui.setNowPlaying(packet.title());
                    }
                    renderer.etched$notifyNearbyEntities(game.level, pos, true);
                }), () -> game.tell(() -> {
                    if (records.get(pos) == this) game.levelRenderer.stopJukeboxSongAndNotifyNearby(pos);
                }));
        renderer.etched$playingJukeboxSongs().put(pos, sound);
        game.getSoundManager().play(sound);
        if (!game.getSoundManager().isActive(sound)) game.levelRenderer.stopJukeboxSongAndNotifyNearby(pos);
    }

    public static void stop(BlockPos pos) {
        var record = records.remove(pos);
        if (record != null) {
            record.cancellation.cancel();
            record.load.close();
        }
    }

    public static void clear() {
        List.copyOf(records.keySet()).forEach(RemoteRecordPlayback::stop);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (records.isEmpty()) return;
        for (var entry : List.copyOf(records.entrySet())) {
            if (!entry.getValue().hasOwner(game)) game.levelRenderer.stopJukeboxSongAndNotifyNearby(entry.getKey());
        }
    }
}
