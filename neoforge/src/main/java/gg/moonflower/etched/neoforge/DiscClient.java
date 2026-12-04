package gg.moonflower.etched.neoforge;

import gg.moonflower.etched.client.RemoteRecordPlayback;
import gg.moonflower.etched.common.network.play.PlayLocalRecordPacket;
import net.minecraft.client.Minecraft;
import gg.moonflower.etched.client.BoomboxPlayback;
import gg.moonflower.etched.client.LocalAlbumPlayback;
import gg.moonflower.etched.client.AlbumJukeboxPlayback;
import net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent;
import net.minecraft.core.Holder;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.client.screen.EtchingScreen;
import gg.moonflower.etched.client.screen.RadioScreen;
import gg.moonflower.etched.client.radio.RadioClientRuntime;
import gg.moonflower.etched.common.radio.RadioClientBridge;
import gg.moonflower.etched.client.screen.AlbumCoverScreen;
import gg.moonflower.etched.client.screen.BoomboxScreen;
import gg.moonflower.etched.client.screen.AlbumJukeboxScreen;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import gg.moonflower.etched.common.item.ComplexMusicLabelItem;
import gg.moonflower.etched.common.item.MusicLabelItem;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(modid = "etched", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class DiscClient {
    @SubscribeEvent
    public static void soundEngineReloaded(SoundEngineLoadEvent event) {
        var game = Minecraft.getInstance();
        if (game != null) game.execute(() -> {
            RemoteRecordPlayback.clear();
            BoomboxPlayback.clear();
            LocalAlbumPlayback.clear();
            AlbumJukeboxPlayback.soundReloaded();
        });
    }

    public static void playRecord(PlayLocalRecordPacket packet) {
        Minecraft.getInstance().levelRenderer.playJukeboxSong(Holder.direct(packet.song()), packet.pos());
    }

    @SubscribeEvent
    public static void registerEntityRenderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Etched.JUKEBOX_CART_TYPE.get(), context ->
                new net.minecraft.client.renderer.entity.MinecartRenderer<>(context, net.minecraft.client.model.geom.ModelLayers.MINECART));
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(Etched.RADIO_MENU.get(), RadioScreen::new);
        event.register(Etched.ALBUM_JUKEBOX_MENU.get(), AlbumJukeboxScreen::new);
        event.register(Etched.BOOMBOX_MENU.get(), BoomboxScreen::new);
        event.register(Etched.ALBUM_COVER_MENU.get(), AlbumCoverScreen::new);
        event.register(Etched.ETCHING_MENU.get(), EtchingScreen::new);
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            var radio = RadioClientRuntime.getInstance();
            radio.initialize();
            RadioClientBridge.install(radio);
            ItemProperties.register(Etched.ETCHED_MUSIC_DISC.get(), ResourceLocation.fromNamespaceAndPath("etched", "pattern"),
                    (stack, level, owner, seed) -> EtchedMusicDiscItem.getPattern(stack).ordinal() / 10F);
            ItemProperties.register(Etched.BOOMBOX.get(), ResourceLocation.fromNamespaceAndPath("etched", "playing"),
                    (stack, level, owner, seed) -> {
                        if (!(owner instanceof Player player) || !player.isAlive()) return 0F;
                        var hand = BoomboxPlayback.playingHand(player);
                        return hand != null && player.getItemInHand(hand) == stack ? 1F : 0F;
                    });
        });
    }

    @SubscribeEvent
    public static void registerColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, index) -> index == 0 || index == 1
                ? FastColor.ARGB32.opaque(MusicLabelItem.getLabelColor(stack)) : -1, Etched.MUSIC_LABEL.get());
        event.register((stack, index) -> switch (index) {
            case 0 -> FastColor.ARGB32.opaque(ComplexMusicLabelItem.getPrimaryColor(stack));
            case 1 -> FastColor.ARGB32.opaque(ComplexMusicLabelItem.getSecondaryColor(stack));
            default -> -1;
        }, Etched.COMPLEX_MUSIC_LABEL.get());
        event.register((stack, index) -> index == 0
                ? FastColor.ARGB32.opaque(Etched.BLANK_MUSIC_DISC.get().getColor(stack)) : -1,
                Etched.BLANK_MUSIC_DISC.get());
        event.register((stack, index) -> {
            if (index == 0) return FastColor.ARGB32.opaque(EtchedMusicDiscItem.getDiscColor(stack));
            if (!EtchedMusicDiscItem.getPattern(stack).isColorable()) return -1;
            return switch (index) {
                case 1 -> FastColor.ARGB32.opaque(EtchedMusicDiscItem.getLabelPrimaryColor(stack));
                case 2 -> FastColor.ARGB32.opaque(EtchedMusicDiscItem.getLabelSecondaryColor(stack));
                default -> -1;
            };
        }, Etched.ETCHED_MUSIC_DISC.get());
    }
}
