package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.entity.MinecartJukebox;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;

@EventBusSubscriber(modid = "etched_smoke", value = Dist.CLIENT)
public final class MinecartClientSmoke {
    private static final BlockPos POS = TableWorldSmoke.TABLE.south(5);
    private static final List<SoundInstance> starts = new CopyOnWriteArrayList<>();
    private enum Step { PLACE, INSERT, END, REPLAY, MOVE, EJECT, STOPPED }
    private static Step step = Step.PLACE;
    private static CompletableFuture<?> change;
    private static int id = -1;
    private static int ticks;
    private static int silentTicks;

    @SubscribeEvent
    public static void onStart(PlayStreamingSourceEvent event) {
        if (id >= 0 && event.getSound() instanceof EntityBoundSoundInstance sound && event.getChannel().playing()
                && Math.abs(sound.getX() - (POS.getX() + 0.5)) < 0.5
                && Math.abs(sound.getZ() - (POS.getZ() + 0.5)) < 0.5) starts.add(sound);
    }

    static boolean tick(Minecraft game) {
        if (++ticks > 650) throw new AssertionError("Minecart playback timed out at " + step + ", starts " + starts);
        if (change != null && !change.isDone()) return false;
        if (change != null) change.join();
        var server = game.getSingleplayerServer();
        var level = server.overworld();
        switch (step) {
            case PLACE -> {
                change = server.submit(() -> {
                    level.setBlockAndUpdate(POS.below(), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(POS, Blocks.RAIL.defaultBlockState());
                    var cart = new MinecartJukebox(level, POS.getX() + 0.5, POS.getY() + 0.1, POS.getZ() + 0.5);
                    level.addFreshEntity(cart);
                    id = cart.getId();
                });
                step = Step.INSERT;
            }
            case INSERT -> {
                if (!(game.level.getEntity(id) instanceof MinecartJukebox)) return false;
                change = server.submit(() -> cart(level).setItem(0, TableWorldSmoke.multiTrackDisc(level, false)));
                step = Step.END;
            }
            case END -> {
                if (starts.size() < 2 || game.getSoundManager().isActive(starts.get(1))) return false;
                if (++silentTicks < 25) return false;
                if (!starts.stream().map(sound -> sound.getLocation().toString()).toList()
                        .equals(List.of(TableWorldSmoke.INTRO, TableWorldSmoke.OUTRO))) throw new AssertionError("Minecart did not finish in order");
                change = server.submit(() -> cart(level).activateMinecart(POS.getX(), POS.getY(), POS.getZ(), false));
                step = Step.REPLAY;
            }
            case REPLAY -> {
                if (starts.size() < 3) return false;
                if (!starts.get(2).getLocation().toString().equals(TableWorldSmoke.INTRO)) throw new AssertionError("Activator replay");
                change = server.submit(() -> cart(level).setItem(0, Items.MUSIC_DISC_CAT.getDefaultInstance()));
                step = Step.MOVE;
            }
            case MOVE -> {
                if (!lastIsCat()) return false;
                change = server.submit(() -> {
                    var cart = cart(level);
                    cart.activateMinecart(POS.getX(), POS.getY(), POS.getZ(), true);
                    level.setBlockAndUpdate(POS.east(3).below(), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(POS.east(3), Blocks.RAIL.defaultBlockState());
                    cart.teleportTo(POS.getX() + 3.5, POS.getY() + 0.1, POS.getZ() + 0.5);
                });
                step = Step.EJECT;
            }
            case EJECT -> {
                var sound = starts.getLast();
                if (!game.getSoundManager().isActive(sound) || Math.abs(sound.getX() - (POS.getX() + 3.5)) > 0.1) return false;
                PartyParrotSmoke.minecart(game.level, sound.getX(), sound.getY(), sound.getZ(), true);
                if (starts.stream().filter(s -> s.getLocation().getPath().equals("music_disc.cat")).count() != 1)
                    throw new AssertionError("Activator interrupted an active track");
                change = server.submit(() -> cart(level).clearContent());
                step = Step.STOPPED;
            }
            case STOPPED -> {
                if (starts.stream().anyMatch(game.getSoundManager()::isActive)) return false;
                PartyParrotSmoke.minecart(game.level, POS.getX() + 3.5, POS.getY(), POS.getZ() + 0.5, false);
                server.execute(() -> cart(level).discard());
                return true;
            }
        }
        return false;
    }

    private static boolean lastIsCat() {
        return !starts.isEmpty() && starts.getLast().getLocation().getPath().equals("music_disc.cat");
    }

    private static MinecartJukebox cart(ServerLevel level) {
        return (MinecartJukebox) level.getEntity(id);
    }
}
