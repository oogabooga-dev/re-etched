package gg.moonflower.etched.client;

import gg.moonflower.etched.common.item.BoomboxItem;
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
    private EntityBoundSoundInstance current;
    private int track;

    private BoomboxPlayback(Minecraft game, ItemContainerContents contents) {
        this.contents = contents;
        var record = contents.copyOne();
        nativeDisc = record.has(DataComponents.JUKEBOX_PLAYABLE);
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
                if (!player.songs.isEmpty()) player.play(game, owner);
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

    private void stop(Minecraft game) {
        if (current != null) game.getSoundManager().stop(current);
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
