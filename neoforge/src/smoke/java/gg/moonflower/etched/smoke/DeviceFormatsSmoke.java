package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.blockentity.AlbumJukeboxBlockEntity;
import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.common.item.BoomboxItem;
import gg.moonflower.etched.neoforge.Etched;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;

@EventBusSubscriber(modid = "etched_smoke", value = Dist.CLIENT)
public final class DeviceFormatsSmoke {
    private static final BlockPos POS = TableWorldSmoke.TABLE.east(4);
    private static final List<SoundInstance> starts = new CopyOnWriteArrayList<>();
    private enum Step { PLACE, ALBUM, CARRIED, STOP }
    private static volatile Step step = Step.PLACE;
    private static CompletableFuture<Void> change;
    private static ItemStack originalHand;
    private static int ticks;

    @SubscribeEvent
    public static void onStart(PlayStreamingSourceEvent event) {
        var sound = event.getSound();
        if (sound.getSource() != SoundSource.RECORDS || !event.getChannel().playing()) return;
        if (step == Step.ALBUM && BlockPos.containing(sound.getX(), sound.getY(), sound.getZ()).equals(POS)
                || step == Step.CARRIED && sound instanceof EntityBoundSoundInstance) starts.add(sound);
    }

    static boolean tick(Minecraft game) {
        DiscHttpFixture.checkRequests();
        if (++ticks > 1200) throw new AssertionError("Timed out playing device formats at " + step + ": " + starts);
        if (change != null && !change.isDone()) return false;
        if (change != null) change.join();
        var server = game.getSingleplayerServer();
        var level = server.overworld();
        var id = game.player.getUUID();
        switch (step) {
            case PLACE -> {
                step = Step.ALBUM;
                change = server.submit(() -> {
                    level.setBlockAndUpdate(POS, Etched.ALBUM_JUKEBOX.get().defaultBlockState());
                    ((AlbumJukeboxBlockEntity) level.getBlockEntity(POS)).setItem(0, sleeve(level));
                });
            }
            case ALBUM -> {
                if (!playedSleeve()) return false;
                step = Step.CARRIED;
                starts.clear();
                change = server.submit(() -> {
                    level.removeBlock(POS, false);
                    var owner = server.getPlayerList().getPlayer(id);
                    originalHand = owner.getMainHandItem().copy();
                    var box = Etched.BOOMBOX.toStack();
                    BoomboxItem.setRecord(box, sleeve(level));
                    owner.setItemInHand(InteractionHand.MAIN_HAND, box);
                    owner.inventoryMenu.broadcastChanges();
                });
            }
            case CARRIED -> {
                if (!playedSleeve()) return false;
                step = Step.STOP;
                change = server.submit(() -> {
                    var owner = server.getPlayerList().getPlayer(id);
                    owner.setItemInHand(InteractionHand.MAIN_HAND, originalHand);
                    owner.inventoryMenu.broadcastChanges();
                });
            }
            case STOP -> {
                return starts.stream().noneMatch(game.getSoundManager()::isActive);
            }
        }
        ticks = 0;
        return false;
    }

    private static boolean playedSleeve() {
        var tracks = starts.stream().map(sound -> sound.getLocation().toString()).toList();
        if (tracks.isEmpty() || !tracks.contains("minecraft:music_disc.cat")) return false;
        if (!tracks.equals(List.of("etched:record_stream", "etched:record_stream", "etched:record_stream",
                "etched:record_stream", "etched:record_stream", "minecraft:music_disc.cat"))) {
            throw new AssertionError("Wrong remote track sequence at " + step + ": " + tracks);
        }
        return true;
    }

    private static ItemStack sleeve(ServerLevel level) {
        var records = new ArrayList<ItemStack>();
        for (var entry : List.of(TableWorldSmoke.Recording.VORBIS, TableWorldSmoke.Recording.WAV,
                TableWorldSmoke.Recording.BANDCAMP, TableWorldSmoke.Recording.SOUNDCLOUD_SET)) {
            records.add(entry.storage(level).getItem(entry.slot).copy());
        }
        records.add(Items.MUSIC_DISC_CAT.getDefaultInstance());
        var cover = Etched.ALBUM_COVER.toStack();
        AlbumCoverItem.setRecords(cover, records);
        return cover;
    }
}
