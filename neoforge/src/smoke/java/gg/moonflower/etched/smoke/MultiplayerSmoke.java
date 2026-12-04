package gg.moonflower.etched.smoke;

import gg.moonflower.etched.api.record.TrackData;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.neoforge.Etched;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "etched_smoke")
public final class MultiplayerSmoke {
    static final BlockPos POS = new BlockPos(0, 100, 0);
    static final String ROLE = System.getProperty("etched.smoke.peer", "");
    private static final Path folder = Path.of(System.getProperty("etched.smoke.peerDirectory", "."));
    private static int prepared;

    static boolean has(String marker) { return Files.isRegularFile(folder.resolve(marker)); }
    static void mark(String marker) throws IOException { Files.writeString(folder.resolve(marker), ROLE); }

    static String song(int turn) { return turn == 2 ? "minecraft:music_disc.blocks" : "minecraft:music_disc.13"; }

    @SubscribeEvent
    public static void onStart(net.neoforged.neoforge.event.server.ServerStartedEvent event) throws IOException {
        if (ROLE.equals("server")) mark("ready-server");
    }

    @SubscribeEvent
    public static void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!ROLE.equals("server") || !(event.getEntity() instanceof ServerPlayer player)) return;
        var level = player.serverLevel();
        for (var p : BlockPos.betweenClosed(POS.offset(-2, -1, -3), POS.offset(2, -1, 3))) level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        if (!level.getBlockState(POS).is(Blocks.JUKEBOX)) level.setBlockAndUpdate(POS, Blocks.JUKEBOX.defaultBlockState());
        player.teleportTo(level, 0.5, 100, player.getGameProfile().getName().equals("EtchedA") ? 2.5 : -1.5, 180, 30);
    }

    @SubscribeEvent
    public static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) throws IOException {
        if (ROLE.equals("server") && event.getEntity().getGameProfile().getName().equals("EtchedB")) mark("disconnected-B");
    }

    @SubscribeEvent
    public static void serverTick(ServerTickEvent.Post event) throws IOException {
        if (!ROLE.equals("server")) return;
        var server = event.getServer();
        if (has("finish")) {
            InstalledJarSmoke.pass("two-client session completed");
            server.halt(false);
            return;
        }
        int turn = prepared + 1;
        if (turn > 3 || !has("prepare-" + turn)) return;
        var actor = server.getPlayerList().getPlayerByName("EtchedA");
        if (actor == null || server.getPlayerCount() != 2) return;
        var disc = Etched.ETCHED_MUSIC_DISC.toStack();
        EtchedMusicDiscItem.setMusic(disc, new TrackData(song(turn), "Test", Component.literal("Disc " + turn)));
        actor.setItemInHand(InteractionHand.MAIN_HAND, disc);
        actor.inventoryMenu.broadcastChanges();
        prepared = turn;
    }
}
