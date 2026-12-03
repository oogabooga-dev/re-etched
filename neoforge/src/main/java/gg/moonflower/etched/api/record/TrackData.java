package gg.moonflower.etched.api.record;

import gg.moonflower.etched.common.radio.RadioUrlValidator;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Information about track metadata for discs
 *
 * @param url The URL for the track
 * @param artist The name of the artist
 * @param title The title of the track
 * @author Ocelot
 * @since 2.0.0
 */
public record TrackData(String url, String artist, Component title) {

    public static final TrackData EMPTY = new TrackData(null, "Unknown", Component.literal("Custom Music"));
    public static final Codec<TrackData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("Url").forGetter(track -> Optional.ofNullable(track.url())),
            Codec.STRING.optionalFieldOf("Author", EMPTY.artist()).forGetter(TrackData::artist),
            ComponentSerialization.CODEC.optionalFieldOf("Title", EMPTY.title()).forGetter(TrackData::title)
    ).apply(instance, (url, artist, title) -> new TrackData(url.orElse(null), artist, title)));

    private static final Pattern RESOURCE_LOCATION_PATTERN = Pattern.compile("[a-z0-9_.-]+");

    public TrackData {
        // 4.x omitted absent metadata on save and supplied these defaults on read.
        if (artist == null) artist = "Unknown";
        if (title == null) title = Component.literal("Custom Music");
    }

    public static boolean isValid(CompoundTag nbt) {
        return nbt.contains("Url", Tag.TAG_STRING) && isValidURL(nbt.getString("Url"));
    }

    /**
     * Checks to see if the specified string is a valid music URL.
     *
     * @param url The text to check
     * @return Whether the data is valid
     */
    public static boolean isValidURL(@Nullable String url) {
        if (url == null) {
            return false;
        }
        if (isLocalSound(url)) {
            return true;
        }
        try {
            String scheme = new URI(url).getScheme();
            return "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
        } catch (URISyntaxException e) {
            return false;
        }
    }

    /**
     * Checks to see if the specified URL is a resource location sound.
     *
     * @param url The url to check
     * @return Whether that sound can be played as a local sound event
     */
    public static boolean isLocalSound(@Nullable String url) {
        if (url == null) {
            return false;
        }
        String[] parts = url.split(":");
        if (parts.length > 2) {
            return false;
        }
        for (String part : parts) {
            if (!RESOURCE_LOCATION_PATTERN.matcher(part).matches()) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    public static ResourceLocation localSoundId(@Nullable String value) {
        if (!isLocalSound(value)) return null;
        ResourceLocation id = ResourceLocation.tryParse(value);
        return id == null || id.getPath().isEmpty() ? null : id;
    }

    @Nullable
    public static String remoteUrl(@Nullable String value) {
        var result = RadioUrlValidator.validate(value);
        return result.valid() && !result.normalized().isEmpty() ? result.normalized() : null;
    }

    public CompoundTag save(CompoundTag nbt) {
        if (this.url != null) {
            nbt.putString("Url", this.url);
        }
        if (this.title != null) {
            nbt.put("Title", ComponentSerialization.CODEC.encodeStart(NbtOps.INSTANCE, this.title).getOrThrow());
        }
        if (this.artist != null) {
            nbt.putString("Author", this.artist);
        }
        return nbt;
    }

    public TrackData withUrl(String url) {
        return new TrackData(url, this.artist, this.title);
    }

    public TrackData withArtist(String artist) {
        return new TrackData(this.url, artist, this.title);
    }

    public TrackData withTitle(String title) {
        return new TrackData(this.url, this.artist, Component.literal(title));
    }

    public TrackData withTitle(Component title) {
        return new TrackData(this.url, this.artist, title);
    }

    /**
     * @return The name to show as the record title
     */
    public Component getDisplayName() {
        return Component.translatable("sound_source.etched.info", this.artist, this.title);
    }
}
