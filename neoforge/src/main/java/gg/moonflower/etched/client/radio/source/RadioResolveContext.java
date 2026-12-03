package gg.moonflower.etched.client.radio.source;

import gg.moonflower.etched.client.radio.RadioCancellation;
import gg.moonflower.etched.client.radio.net.DefaultRadioNetworkPolicy;
import gg.moonflower.etched.client.radio.net.RadioHttpTransport;
import gg.moonflower.etched.client.radio.net.RadioHttpTransportImpl;
import gg.moonflower.etched.client.radio.net.RadioNetworkPolicy;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.client.Minecraft;

import java.util.Objects;

public record RadioResolveContext(RadioHttpTransport transport, RadioNetworkPolicy networkPolicy,
                                  RadioCancellation cancellation, RadioResolveLimits limits,
                                  RadioResolutionBudget budget) {

    public RadioResolveContext(RadioHttpTransport transport, RadioNetworkPolicy networkPolicy,
                               RadioCancellation cancellation, RadioResolveLimits limits) {
        this(transport, networkPolicy, cancellation, limits, new RadioResolutionBudget(limits));
    }

    public RadioResolveContext {
        Objects.requireNonNull(transport, "transport");
        Objects.requireNonNull(networkPolicy, "networkPolicy");
        Objects.requireNonNull(cancellation, "cancellation");
        Objects.requireNonNull(limits, "limits");
        Objects.requireNonNull(budget, "budget");
    }

    public static RadioResolveContext createDefault(RadioCancellation cancellation) {
        RadioNetworkPolicy networkPolicy = new DefaultRadioNetworkPolicy(
                Etched.ALLOW_PRIVATE_NETWORK_STATIONS::get);
        RadioHttpTransport transport = new RadioHttpTransportImpl(
                Minecraft.getInstance().getProxy(), networkPolicy,
                RadioHttpTransportImpl.DEFAULT_CONNECT_TIMEOUT,
                RadioHttpTransportImpl.DEFAULT_READ_TIMEOUT,
                RadioHttpTransportImpl.DEFAULT_MAX_REDIRECTS);
        var defaults = RadioResolveLimits.DEFAULT;
        var directOnly = new RadioResolveLimits(defaults.sniffBytes(), defaults.maxPlaylistBytes(),
                defaults.maxPlaylistEntries(), defaults.maxLineLength(), 0, defaults.maxResolutionSteps());
        return new RadioResolveContext(transport, networkPolicy, cancellation, directOnly);
    }
}
