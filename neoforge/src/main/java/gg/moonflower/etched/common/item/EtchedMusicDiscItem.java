package gg.moonflower.etched.common.item;

import gg.moonflower.etched.client.radio.source.BandcampRadioSourceResolver;
import gg.moonflower.etched.client.radio.source.SoundCloudRadioSourceResolver;
import java.net.URI;
import com.mojang.serialization.Codec;
import gg.moonflower.etched.api.record.TrackData;
import gg.moonflower.etched.neoforge.DiscAppearance;
import gg.moonflower.etched.neoforge.DiscRecording;
import gg.moonflower.etched.neoforge.Etched;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.Nullable;

public class EtchedMusicDiscItem extends Item {
    public EtchedMusicDiscItem(Properties properties) { super(properties); }

    public Optional<TrackData[]> getMusic(ItemStack stack) {
        return Optional.ofNullable(stack.get(Etched.RECORDING.get())).map(DiscRecording::tracks)
                .filter(tracks -> !tracks.isEmpty()).map(tracks -> tracks.toArray(TrackData[]::new));
    }

    public Optional<TrackData> getAlbum(ItemStack stack) {
        return Optional.ofNullable(stack.get(Etched.RECORDING.get())).flatMap(DiscRecording::album);
    }

    public int getTrackCount(ItemStack stack) {
        DiscRecording recording = stack.get(Etched.RECORDING.get());
        return recording == null ? 0 : recording.tracks().size();
    }

    public Optional<TrackData> singleLocalTrack(ItemStack stack) {
        var recording = stack.get(Etched.RECORDING.get());
        if (recording == null || recording.hasAlbumHeader()) return Optional.empty();
        return recording.localTracks().findFirst();
    }

    public Optional<TrackData> singleRemoteTrack(ItemStack stack) {
        var recording = stack.get(Etched.RECORDING.get());
        if (recording == null || recording.entries().size() != 1) return Optional.empty();
        return recording.album().filter(track -> TrackData.remoteUrl(track.url()) != null);
    }

    public Stream<TrackData> localTracks(ItemStack stack) {
        var recording = stack.get(Etched.RECORDING.get());
        return recording == null ? Stream.empty() : recording.localTracks();
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return LocalRecordPlayback.insert(context);
    }

    public static void setMusic(ItemStack stack, TrackData... tracks) {
        if (tracks.length == 0) stack.remove(Etched.RECORDING.get());
        else stack.set(Etched.RECORDING.get(), new DiscRecording(List.of(tracks)));
    }

    private static DiscAppearance appearance(ItemStack stack) {
        return stack.getOrDefault(Etched.DISC_APPEARANCE.get(), DiscAppearance.DEFAULT);
    }

    public static int getDiscColor(ItemStack stack) { return appearance(stack).disc(); }
    public static int getLabelPrimaryColor(ItemStack stack) { return appearance(stack).primary(); }
    public static int getLabelSecondaryColor(ItemStack stack) { return appearance(stack).secondary(); }
    public static LabelPattern getPattern(ItemStack stack) { return appearance(stack).pattern(); }

    public static void setColor(ItemStack stack, int disc, int primary, int secondary) {
        stack.set(Etched.DISC_APPEARANCE.get(), new DiscAppearance(disc, primary, secondary, getPattern(stack)));
    }

    public static void setPattern(ItemStack stack, @Nullable LabelPattern pattern) {
        DiscAppearance old = appearance(stack);
        stack.set(Etched.DISC_APPEARANCE.get(), new DiscAppearance(old.disc(), old.primary(), old.secondary(),
                pattern == null ? LabelPattern.FLAT : pattern));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        getAlbum(stack).ifPresent(track -> {
            lines.add(track.getDisplayName().copy().withStyle(ChatFormatting.GRAY));
            var brand = providerName(track.url());
            var album = Component.translatable("item.etched.etched_music_disc.album").withStyle(ChatFormatting.DARK_GRAY);
            if (brand != null) {
                var source = Component.literal("  ").append(brand);
                if (getTrackCount(stack) > 1) source.append(" ").append(album);
                lines.add(source);
            } else if (getTrackCount(stack) > 1) {
                lines.add(album);
            }
        });
    }

    @Nullable
    private static Component providerName(String url) {
        var remote = TrackData.remoteUrl(url);
        if (remote == null) return null;
        var page = URI.create(remote);
        if (BandcampRadioSourceResolver.supportsPage(page))
            return Component.translatable("sound_source.etched.bandcamp").withStyle(style -> style.withColor(0x477987));
        if (SoundCloudRadioSourceResolver.supportsPage(page))
            return Component.translatable("sound_source.etched.sound_cloud").withStyle(style -> style.withColor(0xFF5500));
        return null;
    }

    public enum LabelPattern implements StringRepresentable {

        FLAT, CROSS, EYE, PARALLEL, STAR, GOLD(true);

        public static final Codec<LabelPattern> CODEC = StringRepresentable.fromEnum(LabelPattern::values).orElse(FLAT);

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

        private final boolean simple;
        private final Pair<ResourceLocation, ResourceLocation> textures;

        LabelPattern() {
            this(false);
        }

        LabelPattern(boolean simple) {
            this.simple = simple;

            String name = this.name().toLowerCase(Locale.ROOT);
            this.textures = Pair.of(
                    ResourceLocation.fromNamespaceAndPath("etched", "textures/item/" + name + "_label" + (simple ? "" : "_top") + ".png"),
                    ResourceLocation.fromNamespaceAndPath("etched", "textures/item/" + name + "_label" + (simple ? "" : "_bottom") + ".png")
            );
        }

        /**
         * @return A pair of {@link ResourceLocation} for a top and bottom texture. If the pattern is simple, both locations are the same.
         */
        public Pair<ResourceLocation, ResourceLocation> getTextures() {
            return this.textures;
        }

        /**
         * @return Whether the label pattern supports two colors.
         */
        public boolean isSimple() {
            return this.simple;
        }

        /**
         * @return Whether this label can be colored
         */
        public boolean isColorable() {
            return this != GOLD;
        }
    }
}
