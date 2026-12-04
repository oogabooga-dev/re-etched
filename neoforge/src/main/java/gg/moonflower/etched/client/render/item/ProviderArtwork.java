package gg.moonflower.etched.client.render.item;

import com.mojang.blaze3d.platform.NativeImage;
import gg.moonflower.etched.client.radio.RadioCancellation;
import gg.moonflower.etched.client.radio.net.RadioHttpRequest;
import gg.moonflower.etched.client.radio.source.BandcampRadioSourceResolver;
import gg.moonflower.etched.client.radio.source.RadioResolveContext;
import gg.moonflower.etched.client.radio.source.SoundCloudRadioSourceResolver;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

@EventBusSubscriber(modid = "etched", value = Dist.CLIENT)
public final class ProviderArtwork {
    private static final ResourceLocation OVERLAY = ResourceLocation.fromNamespaceAndPath("etched", "textures/item/album_cover_overlay.png");
    private static final BandcampRadioSourceResolver BANDCAMP = new BandcampRadioSourceResolver();
    private static final SoundCloudRadioSourceResolver SOUNDCLOUD = new SoundCloudRadioSourceResolver();
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final ThreadPoolExecutor workers = new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(32), Thread.ofPlatform().daemon().name("Etched album art ", 0).factory());
    // Render-thread owned. The network workers hand completed images back to that thread.
    private static final LinkedHashMap<URI, Entry> covers = new LinkedHashMap<>(16, 0.75F, true);

    private static final class Entry {
        final RadioCancellation cancel = new RadioCancellation();
        ProviderCoverModel model;
        long retryAt = Long.MAX_VALUE;

        void release() {
            cancel.cancel();
            if (model != null) model.close();
        }
    }

    static BakedModel resolve(String url, BakedModel fallback) {
        URI page;
        try {
            page = URI.create(url);
        } catch (IllegalArgumentException invalid) {
            return fallback;
        }
        boolean bandcamp = BANDCAMP.supports(page);
        if (!bandcamp && !SOUNDCLOUD.supports(page)) return fallback;
        var existing = covers.get(page);
        if (existing != null && System.nanoTime() < existing.retryAt) return existing.model == null ? fallback : existing.model;
        if (existing == null && covers.size() >= 128) covers.pollFirstEntry().getValue().release();
        var entry = new Entry();
        covers.put(page, entry);
        Minecraft game = Minecraft.getInstance();
        var context = RadioResolveContext.createDefault(entry.cancel);
        var resources = game.getResourceManager();
        Path directory = game.gameDirectory.toPath().resolve("etched-cache").resolve("album-art");
        try {
            workers.execute(() -> {
                NativeImage result = null;
                try {
                    context.cancellation().throwIfCancelled();
                    Optional<URI> art = bandcamp ? BANDCAMP.discArtwork(page, context) : SOUNDCLOUD.discArtwork(page, context);
                    if (art.isPresent()) result = download(art.get(), context, resources, directory);
                } catch (IOException | RuntimeException failure) {
                    if (!entry.cancel.isCancelled()) com.mojang.logging.LogUtils.getLogger().debug("Could not load {} album art", page.getHost(), failure);
                }
                var image = result;
                game.execute(() -> {
                    if (entry.cancel.isCancelled()) {
                        if (image != null) image.close();
                    } else if (image != null) {
                        try {
                            entry.model = ProviderCoverModel.create(image, fallback);
                        } catch (RuntimeException failure) {
                            image.close();
                            entry.retryAt = System.nanoTime() + TimeUnit.MINUTES.toNanos(5);
                            com.mojang.logging.LogUtils.getLogger().warn("Could not build album cover", failure);
                        }
                    } else {
                        entry.retryAt = System.nanoTime() + TimeUnit.MINUTES.toNanos(5);
                    }
                });
            });
        } catch (RejectedExecutionException full) {
            entry.retryAt = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
        }
        return fallback;
    }

    private static NativeImage download(URI url, RadioResolveContext context, ResourceManager resources, Path directory) throws IOException {
        var file = ArtworkFileCache.path(directory, url);
        var cached = ArtworkFileCache.read(file, MAX_BYTES);
        if (cached != null) {
            try {
                return decode(cached, context.cancellation(), resources);
            } catch (IOException corrupt) {
                // Replace a torn or unreadable cache entry using the verified provider response.
            }
        }
        byte[] bytes;
        try (var response = context.transport().execute(RadioHttpRequest.resource(url), context.cancellation())) {
            if (response.statusCode() != 200 || response.contentLength().orElse(0) > MAX_BYTES) throw new IOException("Invalid artwork response");
            bytes = response.body().readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IOException("Oversized artwork");
        }
        var image = decode(bytes, context.cancellation(), resources);
        ArtworkFileCache.store(file, bytes);
        return image;
    }

    private static NativeImage decode(byte[] bytes, RadioCancellation cancel, ResourceManager resources) throws IOException {
        cancel.throwIfCancelled();
        try (var in = resources.open(OVERLAY); var overlay = NativeImage.read(in);
             var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IOException("Unsupported artwork");
            var reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 1 || height < 1 || (long) width * height > 16_777_216L) throw new IOException("Invalid artwork dimensions");
                BufferedImage source = reader.read(0);
                cancel.throwIfCancelled();
                int w = Math.multiplyExact(overlay.getWidth(), 2), h = Math.multiplyExact(overlay.getHeight(), 2);
                // The original processor samples these four source pixels for each cover pixel.
                try (var samples = new NativeImage(w, h, false)) {
                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < w; x++) {
                            int argb = source.getRGB((int)((float)width / w * x), (int)((float)height / h * y));
                            samples.setPixelRGBA(x, y, net.minecraft.util.FastColor.ABGR32.fromArgb32(argb));
                        }
                    }
                    return AlbumImageProcessor.apply(samples, overlay);
                }
            } finally {
                reader.dispose();
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    static void clear() {
        covers.values().forEach(Entry::release);
        covers.clear();
    }
}
