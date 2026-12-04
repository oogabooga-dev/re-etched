package gg.moonflower.etched.common.menu;

import gg.moonflower.etched.client.radio.RadioCancellation;
import gg.moonflower.etched.client.radio.net.DefaultRadioNetworkPolicy;
import gg.moonflower.etched.client.radio.net.RadioHttpRequest;
import gg.moonflower.etched.client.radio.net.RadioHttpTransportImpl;
import gg.moonflower.etched.neoforge.Etched;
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

/** Header-only validation before the server offers an engraved disc. */
final class DiscUrlCheck {
    private static final Set<String> RECORD_TYPES = Set.of("audio/mpeg", "audio/mp3", "audio/ogg", "application/ogg",
            "audio/wav", "audio/x-wav", "application/octet-stream", "application/binary");
    private static final ThreadPoolExecutor workers = new ThreadPoolExecutor(2, 4, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(16), Thread.ofPlatform().daemon().name("Etched disc URL check ", 0).factory());
    private static final RadioHttpTransportImpl transport = new RadioHttpTransportImpl(Proxy.NO_PROXY,
            new DefaultRadioNetworkPolicy(Etched.ALLOW_PRIVATE_ETCHING_HOSTS::get),
            RadioHttpTransportImpl.DEFAULT_CONNECT_TIMEOUT, RadioHttpTransportImpl.DEFAULT_READ_TIMEOUT,
            RadioHttpTransportImpl.DEFAULT_MAX_REDIRECTS);

    static CompletableFuture<Boolean> check(String url, RadioCancellation cancellation) {
        try {
            return CompletableFuture.supplyAsync(() -> {
                URI uri = URI.create(url);
                var purpose = "www.dropbox.com".equalsIgnoreCase(uri.getHost())
                        ? RadioHttpRequest.Purpose.RESOURCE : RadioHttpRequest.Purpose.METADATA;
                try (var response = transport.execute(new RadioHttpRequest(uri, purpose), cancellation)) {
                    return response.statusCode() == 200 && response.firstHeader("Content-Type")
                            .map(type -> type.split(";", 2)[0].trim().toLowerCase(Locale.ROOT))
                            .filter(RECORD_TYPES::contains).isPresent();
                } catch (IOException failure) {
                    return false;
                }
            }, workers);
        } catch (RejectedExecutionException full) {
            return CompletableFuture.completedFuture(false);
        }
    }
}
