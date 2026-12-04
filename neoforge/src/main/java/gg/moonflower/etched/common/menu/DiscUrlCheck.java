package gg.moonflower.etched.common.menu;

import gg.moonflower.etched.api.record.TrackData;
import gg.moonflower.etched.client.radio.RadioCancellation;
import gg.moonflower.etched.client.radio.net.DefaultRadioNetworkPolicy;
import gg.moonflower.etched.client.radio.net.RadioHttpRequest;
import gg.moonflower.etched.client.radio.net.RadioHttpTransportImpl;
import gg.moonflower.etched.client.radio.source.BandcampRadioSourceResolver;
import gg.moonflower.etched.client.radio.source.SoundCloudRadioSourceResolver;
import gg.moonflower.etched.client.radio.source.RadioResolveContext;
import gg.moonflower.etched.client.radio.source.RadioResolveLimits;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.io.IOException;
import java.net.Proxy;
import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Resolves the recording on the server before the etching table offers its output. */
final class DiscUrlCheck {
    private static final Set<String> RECORD_TYPES = Set.of("audio/mpeg", "audio/mp3", "audio/ogg", "application/ogg",
            "audio/wav", "audio/x-wav", "application/octet-stream", "application/binary");
    private static final ThreadPoolExecutor workers = new ThreadPoolExecutor(2, 4, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(16), Thread.ofPlatform().daemon().name("Etched disc URL check ", 0).factory());
    record Result(boolean accepted, List<TrackData> tracks) {
        static final Result REJECTED = new Result(false, List.of());
        static final Result DIRECT = new Result(true, List.of());
    }

    private static final BandcampRadioSourceResolver bandcamp = new BandcampRadioSourceResolver();
    private static final SoundCloudRadioSourceResolver soundCloud = new SoundCloudRadioSourceResolver();
    private static final DefaultRadioNetworkPolicy policy = new DefaultRadioNetworkPolicy(Etched.ALLOW_PRIVATE_ETCHING_HOSTS::get);
    private static final RadioHttpTransportImpl transport = new RadioHttpTransportImpl(Proxy.NO_PROXY,
            policy,
            RadioHttpTransportImpl.DEFAULT_CONNECT_TIMEOUT, RadioHttpTransportImpl.DEFAULT_READ_TIMEOUT,
            RadioHttpTransportImpl.DEFAULT_MAX_REDIRECTS);

    static CompletableFuture<Result> check(String url, RadioCancellation cancellation) {
        try {
            return CompletableFuture.supplyAsync(() -> {
                URI uri = URI.create(url);
                boolean isBandcamp = bandcamp.supports(uri);
                if (isBandcamp || soundCloud.supports(uri)) {
                    var context = new RadioResolveContext(transport, policy, cancellation, RadioResolveLimits.DEFAULT);
                    try {
                        var metadata = isBandcamp ? bandcamp.readDiscMetadata(uri, context) : soundCloud.readDiscMetadata(uri, context);
                        var tracks = metadata.stream().map(entry ->
                                new TrackData(entry.page().toString(), entry.artist(), Component.literal(entry.title()))).toList();
                        return new Result(true, tracks);
                    } catch (IOException failure) {
                        return Result.REJECTED;
                    }
                }
                var purpose = "www.dropbox.com".equalsIgnoreCase(uri.getHost())
                        ? RadioHttpRequest.Purpose.RESOURCE : RadioHttpRequest.Purpose.METADATA;
                try (var response = transport.execute(new RadioHttpRequest(uri, purpose), cancellation)) {
                    return response.statusCode() == 200 && response.firstHeader("Content-Type")
                            .map(type -> type.split(";", 2)[0].trim().toLowerCase(Locale.ROOT))
                            .filter(RECORD_TYPES::contains).isPresent() ? Result.DIRECT : Result.REJECTED;
                } catch (IOException failure) {
                    return Result.REJECTED;
                }
            }, workers);
        } catch (RejectedExecutionException full) {
            return CompletableFuture.completedFuture(Result.REJECTED);
        }
    }
}
