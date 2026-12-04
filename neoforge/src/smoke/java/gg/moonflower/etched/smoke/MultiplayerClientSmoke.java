package gg.moonflower.etched.smoke;

import gg.moonflower.etched.neoforge.Etched;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;

@EventBusSubscriber(modid = "etched_smoke", value = Dist.CLIENT)
public final class MultiplayerClientSmoke {
    private static final String role = MultiplayerSmoke.ROLE;
    private static int turn = role.equals("B2") ? 3 : 1;
    private static boolean joined, inserted, heard, ejected;
    private static volatile SoundInstance source;

    @SubscribeEvent
    public static void source(PlayStreamingSourceEvent event) {
        var sound = event.getSound();
        var pos = MultiplayerSmoke.POS;
        if (!role.isEmpty() && sound.getSource() == SoundSource.RECORDS && event.getChannel().playing()
                && sound.getX() == pos.getX() + 0.5 && sound.getY() == pos.getY() + 0.5 && sound.getZ() == pos.getZ() + 0.5) source = sound;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws IOException {
        if (role.isEmpty()) return;
        var game = Minecraft.getInstance();
        if (joined && (MultiplayerSmoke.has("finish") || role.equals("B") && MultiplayerSmoke.has("leave-B"))) {
            InstalledJarSmoke.pass("observed dedicated server playback and stop on client " + role);
            game.stop();
            return;
        }
        if (game.player == null || game.level == null || game.gameMode == null || game.getOverlay() != null) return;
        var pos = MultiplayerSmoke.POS;
        var state = game.level.getBlockState(pos);
        if (!state.is(Blocks.JUKEBOX) || game.player.distanceToSqr(pos.getCenter()) > 16) return;
        if (!joined) {
            MultiplayerSmoke.mark("joined-" + role);
            joined = true;
        }
        if (turn > 3) return;
        var hand = game.player.getMainHandItem();
        if (role.equals("A") && !inserted && MultiplayerSmoke.has("prepare-" + turn)
                && hand.is(Etched.ETCHED_MUSIC_DISC.get()) && Etched.ETCHED_MUSIC_DISC.get().getAlbum(hand)
                        .map(track -> ("Disc " + turn).equals(track.title().getString())).orElse(false)) {
            game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND, TableWorldSmoke.hit(pos));
            inserted = true;
        }
        var channel = source;
        if (!heard && state.getValue(JukeboxBlock.HAS_RECORD) && channel != null
                && game.getSoundManager().isActive(channel) && channel.getLocation().toString().equals(MultiplayerSmoke.song(turn))) {
            MultiplayerSmoke.mark("heard-" + turn + "-" + role);
            heard = true;
        }
        if (role.equals("A") && heard && !ejected && MultiplayerSmoke.has("eject-" + turn)) {
            game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND, TableWorldSmoke.hit(pos));
            ejected = true;
        }
        if (heard && !state.getValue(JukeboxBlock.HAS_RECORD) && channel != null && !game.getSoundManager().isActive(channel)) {
            MultiplayerSmoke.mark("stopped-" + turn + "-" + role);
            source = null;
            inserted = heard = ejected = false;
            turn++;
        }
    }
}
