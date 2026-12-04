package gg.moonflower.etched.smoke;

import gg.moonflower.etched.api.record.TrackData;
import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.neoforge.Etched;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

final class ProviderCoverSmoke {
    private static ItemStack sleeve;
    private static CompletableFuture<Void> requests;
    private static int ticks;

    static boolean tick(Minecraft game) {
        if (requests == null) {
            requests = CompletableFuture.runAsync(SoundCloudRadioFixture::serveArtwork);
            var disc = Etched.ETCHED_MUSIC_DISC.toStack();
            EtchedMusicDiscItem.setMusic(disc, new TrackData(SoundCloudRadioFixture.SET_URL, "Artist", Component.literal("Cover")));
            sleeve = Etched.ALBUM_COVER.toStack();
            AlbumCoverItem.setCover(sleeve, disc);
        }
        if (requests.isCompletedExceptionally()) requests.join();
        if (++ticks > 500) throw new AssertionError("JPEG artwork did not become an item model");
        var model = game.getItemRenderer().getModel(sleeve, game.level, game.player, 0);
        var quads = model.getQuads(null, null, RandomSource.create(0));
        if (quads.isEmpty()) return false;
        var id = quads.getFirst().getSprite().contents().name();
        if (!(game.getTextureManager().getTexture(id, null) instanceof DynamicTexture texture)) return false;
        var pixels = texture.getPixels();
        int center = pixels.getPixelRGBA(pixels.getWidth() / 2, pixels.getHeight() / 2);
        if (pixels.getWidth() != 16 || pixels.getHeight() != 16 || FastColor.ABGR32.red(center) < 80
                || FastColor.ABGR32.blue(center) > 20 || FastColor.ABGR32.green(center) > 20
                || FastColor.ABGR32.alpha(pixels.getPixelRGBA(0, 0)) != 0
                || model.getRenderPasses(sleeve, false).getFirst() != model) throw new AssertionError("Wrong rendered provider cover");
        if (game.getItemRenderer().getModel(sleeve, game.level, game.player, 0) != model) throw new AssertionError("Cover was not cached");
        requests.join();
        var filename = org.apache.commons.codec.digest.DigestUtils.sha256Hex(SoundCloudRadioFixture.localUrl(SoundCloudRadioFixture.COVER_PATH)) + ".img";
        var file = game.gameDirectory.toPath().resolve("etched-cache/album-art").resolve(filename);
        if (!java.nio.file.Files.isRegularFile(file)) throw new AssertionError("Missing reusable artwork file");
        return true;
    }
}
