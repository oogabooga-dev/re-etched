package gg.moonflower.etched.client;

import gg.moonflower.etched.client.radio.RadioStatusMessages;
import gg.moonflower.etched.client.radio.RecordStreamLoader;
import gg.moonflower.etched.client.radio.stream.RadioAudioStream;
import gg.moonflower.etched.common.item.BoomboxItem;
import gg.moonflower.etched.common.entity.MinecartJukebox;
import net.minecraft.core.particles.ParticleTypes;
import gg.moonflower.etched.common.item.LocalRecordPlayback;
import gg.moonflower.etched.common.item.LocalRecordPlayback.AlbumTrack;
import gg.moonflower.etched.neoforge.Etched;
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
    private final List<AlbumTrack> tracks;
    private final boolean nativeDisc;
    private RecordStreamLoader.Load load;
    private EntityBoundSoundInstance current;
    private int track;

    private BoomboxPlayback(Minecraft game, ItemContainerContents contents) {
        this.contents = contents;
        var record = contents.copyOne();
        nativeDisc = record.has(DataComponents.JUKEBOX_PLAYABLE);
        tracks = LocalRecordPlayback.tracksInSlot(record, game.level.registryAccess()).filter(candidate -> {
            if (candidate.remoteUrl().isPresent()) return true;
            var sounds = game.getSoundManager().getSoundEvent(candidate.song().soundEvent().value().getLocation());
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

    public static boolean isPlayingNear(Entity listener) {
        var bounds = listener.getBoundingBox().inflate(3.45);
        var game = Minecraft.getInstance();
        for (var entry : players.entrySet()) {
            var owner = entry.getKey();
            var sound = entry.getValue().current;
            if (owner == listener || owner.level() != listener.level() || !owner.isAlive() || owner.isSpectator()
                    || sound == null || !owner.getBoundingBox().intersects(bounds)) continue;
            if (owner == game.player && playingHand(game.player) == null) continue;
            if (game.getSoundManager().isActive(sound)) return true;
        }
        return false;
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
            if (owner instanceof MinecartJukebox cart) {
                tickMinecart(game, cart);
                continue;
            }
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
                if (!player.tracks.isEmpty()) player.play(game, owner);
            } else {
                player.tickTrack(game, owner);
            }
        }
    }

    private static void tickMinecart(Minecraft game, MinecartJukebox cart) {
        var player = players.get(cart);
        boolean replace = cart.takeReplacement();
        if (player != null && (replace || cart.isEmpty())) {
            player.stop(game);
            players.remove(cart);
            player = null;
        }
        boolean requested = cart.takePlaybackRequest();
        if (player != null) {
            player.tickTrack(game, cart);
            if (player.current == null && player.load == null) {
                players.remove(cart);
                player = null;
            }
        }
        if (player == null && requested) {
            player = new BoomboxPlayback(game, ItemContainerContents.fromItems(List.of(cart.getItem(0))));
            if (!player.tracks.isEmpty()) {
                players.put(cart, player);
                player.play(game, cart);
            }
        }
        if (player != null && player.current != null && Etched.SHOW_NOTES.get()
                && cart.getRandom().nextInt(6) == 0 && game.getSoundManager().isActive(player.current)) {
            game.level.addParticle(ParticleTypes.NOTE, cart.getX(), cart.getY() + 1.2, cart.getZ(),
                    cart.getRandom().nextInt(25) / 24D, 0, 0);
        }
    }

    private void tickTrack(Minecraft game, Entity owner) {
        if (load != null) tickRemote(game, owner);
        else if (current != null && !game.getSoundManager().isActive(current)) advance(game, owner);
    }

    private void advance(Minecraft game, Entity owner) {
        current = null;
        if (owner instanceof MinecartJukebox && track + 1 == tracks.size()) return;
        track = (track + 1) % tracks.size();
        play(game, owner);
    }

    private static int attenuation(Entity owner) {
        return owner instanceof MinecartJukebox ? 16 : 8;
    }

    private void play(Minecraft game, Entity owner) {
        var entry = tracks.get(track);
        if (entry.remoteUrl().isPresent()) {
            load = RecordStreamLoader.getInstance().open(entry.remoteUrl().get(), owner == game.player || Etched.FORCE_STEREO.get());
            return;
        }
        var song = entry.song();
        var event = song.soundEvent().value();
        current = nativeDisc ? new EntityBoundSoundInstance(event, SoundSource.RECORDS, 4F, 1F, owner, owner.getRandom().nextLong())
                : new BoomboxRecordSound(event, owner, attenuation(owner));
        game.getSoundManager().play(current);
        if (!game.getSoundManager().isActive(current)) {
            current = null;
        } else if (game.player != null && game.player.distanceToSqr(owner) <= 4096) {
            game.gui.setNowPlaying(song.description());
        }
    }

    private void tickRemote(Minecraft game, Entity owner) {
        var ready = load.stream();
        if (!ready.isDone()) return;
        if (ready.isCompletedExceptionally()) {
            showFailure(game, ready.isCancelled() ? null : ready.exceptionNow());
            stop(game);
            return;
        }

        // All selection and ownership changes are applied on this tick before handing audio to the engine.
        var audio = ready.join();
        if (current == null) {
            current = new BoomboxStreamSound(owner, load, audio, attenuation(owner));
            game.getSoundManager().play(current);
            if (!game.getSoundManager().isActive(current)) {
                stop(game);
            } else if (game.player != null && game.player.distanceToSqr(owner) <= 4096) {
                game.gui.setNowPlaying(tracks.get(track).song().description());
            }
        } else if (!game.getSoundManager().isActive(current)) {
            var end = audio.termination().toCompletableFuture().getNow(null);
            stop(game);
            if (end != null && end.state() == RadioAudioStream.TerminalState.EOF) advance(game, owner);
            if (end != null && end.state() == RadioAudioStream.TerminalState.FAILED) showFailure(game, end.failure());
        }
    }

    private void showFailure(Minecraft game, @Nullable Throwable failure) {
        game.gui.setOverlayMessage(RadioStatusMessages.forRecordFailure(tracks.get(track).song().description(), failure), true);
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
