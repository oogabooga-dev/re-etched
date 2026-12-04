package gg.moonflower.etched.client;

import gg.moonflower.etched.api.record.TrackData;
import gg.moonflower.etched.client.radio.RecordStreamLoader;
import gg.moonflower.etched.client.radio.stream.RadioAudioStream;
import gg.moonflower.etched.common.item.BoomboxItem;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.network.chat.Component;
import gg.moonflower.etched.common.item.LocalRecordPlayback;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jetbrains.annotations.Nullable;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid = "etched", value = Dist.CLIENT)
public final class BoomboxPlayback {
    private static final Map<Entity, BoomboxPlayback> players = new HashMap<>();

    private final ItemContainerContents contents;
    private final List<JukeboxSong> songs;
    private final boolean nativeDisc;
    @Nullable private final TrackData remote;
    private RecordStreamLoader.Load load;
    private EntityBoundSoundInstance current;
    private int track;

    private BoomboxPlayback(Minecraft game, ItemContainerContents contents) {
        this.contents = contents;
        var record = contents.copyOne();
        nativeDisc = record.has(DataComponents.JUKEBOX_PLAYABLE);
        remote = !nativeDisc && record.getItem() instanceof EtchedMusicDiscItem disc
                ? disc.singleRemoteTrack(record).orElse(null) : null;
        songs = LocalRecordPlayback.albumSongs(record, game.level.registryAccess()).filter(song -> {
            var sounds = game.getSoundManager().getSoundEvent(song.soundEvent().value().getLocation());
            return sounds != null && sounds.getWeight() > 0;
        }).toList();
    }

    private static ItemContainerContents contents(ItemStack stack) {
        if (!(stack.getItem() instanceof BoomboxItem) || BoomboxItem.isPaused(stack)) return ItemContainerContents.EMPTY;
        return stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
    }

    @Nullable
    public static InteractionHand playingHand(LivingEntity owner) {
        if (contents(owner.getMainHandItem()).getSlots() > 0) return InteractionHand.MAIN_HAND;
        if (contents(owner.getOffhandItem()).getSlots() > 0) return InteractionHand.OFF_HAND;
        return null;
    }

    private static ItemContainerContents selected(Minecraft game, Entity entity) {
        if (entity instanceof ItemEntity item) return contents(item.getItem());
        if (entity instanceof LivingEntity living) {
            var hand = playingHand(living);
            if (hand != null) return contents(living.getItemInHand(hand));
            if (entity == game.getCameraEntity() && entity instanceof Player player) {
                // In 4.3.1 the last occupied, unpaused boombox in inventory wins.
                var items = player.getInventory().items;
                for (int i = items.size() - 1; i >= 0; i--) {
                    var stored = contents(items.get(i));
                    if (stored.getSlots() > 0) return stored;
                }
            }
        }
        return ItemContainerContents.EMPTY;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.level == null || game.options.getSoundSourceVolume(SoundSource.RECORDS) == 0
                || game.options.getSoundSourceVolume(SoundSource.MASTER) == 0) {
            clear();
            return;
        }
        if (game.isPaused()) return;
        players.entrySet().removeIf(entry -> {
            var owner = entry.getKey();
            if (owner.isAlive() && game.level.getEntity(owner.getId()) == owner) return false;
            entry.getValue().stop(game);
            return true;
        });
        for (var owner : game.level.entitiesForRendering()) {
            if (!(owner instanceof LivingEntity || owner instanceof ItemEntity) || !owner.isAlive()) continue;
            var contents = selected(game, owner);
            var player = players.get(owner);
            if (player != null && !player.contents.equals(contents)) {
                player.stop(game);
                players.remove(owner);
                player = null;
            }
            if (contents.getSlots() == 0) continue;
            if (player == null) {
                player = new BoomboxPlayback(game, contents);
                players.put(owner, player);
                if (player.remote != null) player.openRemote(game, owner);
                else if (!player.songs.isEmpty()) player.play(game, owner);
            } else if (player.remote != null) {
                player.tickRemote(game, owner);
            } else if (player.current != null && !game.getSoundManager().isActive(player.current)) {
                player.track = (player.track + 1) % player.songs.size();
                player.play(game, owner);
            }
        }
    }

    private void play(Minecraft game, Entity owner) {
        var song = songs.get(track);
        var event = song.soundEvent().value();
        current = nativeDisc ? new EntityBoundSoundInstance(event, SoundSource.RECORDS, 4F, 1F, owner, owner.getRandom().nextLong())
                : new BoomboxRecordSound(event, owner);
        game.getSoundManager().play(current);
        if (!game.getSoundManager().isActive(current)) {
            current = null;
        } else if (game.player != null && game.player.distanceToSqr(owner) <= 4096) {
            game.gui.setNowPlaying(song.description());
        }
    }

    private void openRemote(Minecraft game, Entity owner) {
        load = RecordStreamLoader.getInstance().open(remote.url(), owner == game.player || Etched.FORCE_STEREO.get());
    }

    private void tickRemote(Minecraft game, Entity owner) {
        if (load == null) return;
        var ready = load.stream();
        if (!ready.isDone()) return;
        if (ready.isCompletedExceptionally()) {
            showFailure(game);
            stop(game);
            return;
        }

        // All selection and ownership changes are applied on this tick before handing audio to the engine.
        var audio = ready.join();
        if (current == null) {
            current = new BoomboxStreamSound(owner, load, audio);
            game.getSoundManager().play(current);
            if (!game.getSoundManager().isActive(current)) {
                stop(game);
            } else if (game.player != null && game.player.distanceToSqr(owner) <= 4096) {
                game.gui.setNowPlaying(remote.getDisplayName());
            }
        } else if (!game.getSoundManager().isActive(current)) {
            var end = audio.termination().toCompletableFuture().getNow(null);
            stop(game);
            if (end != null && end.state() == RadioAudioStream.TerminalState.EOF) openRemote(game, owner);
            if (end != null && end.state() == RadioAudioStream.TerminalState.FAILED) showFailure(game);
        }
    }

    private void showFailure(Minecraft game) {
        game.gui.setOverlayMessage(Component.translatable("record.etched.downloadFail", remote.getDisplayName()), true);
    }

    private void stop(Minecraft game) {
        if (load != null) {
            load.close();
            load = null;
        }
        if (current != null) {
            game.getSoundManager().stop(current);
            current = null;
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) clear();
    }

    public static void clear() {
        players.values().forEach(player -> player.stop(Minecraft.getInstance()));
        players.clear();
    }
}
