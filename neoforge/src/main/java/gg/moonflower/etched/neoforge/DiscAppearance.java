package gg.moonflower.etched.neoforge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem.LabelPattern;

public record DiscAppearance(int disc, int primary, int secondary, LabelPattern pattern) {
    public static final DiscAppearance DEFAULT = new DiscAppearance(0x515151, 0xFFFFFF, 0xFFFFFF, LabelPattern.FLAT);
    public static final Codec<DiscAppearance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("disc", DEFAULT.disc).forGetter(DiscAppearance::disc),
            Codec.INT.optionalFieldOf("primary", DEFAULT.primary).forGetter(DiscAppearance::primary),
            Codec.INT.optionalFieldOf("secondary", DEFAULT.secondary).forGetter(DiscAppearance::secondary),
            LabelPattern.CODEC.optionalFieldOf("pattern", DEFAULT.pattern).forGetter(DiscAppearance::pattern)
    ).apply(instance, DiscAppearance::new));
}
