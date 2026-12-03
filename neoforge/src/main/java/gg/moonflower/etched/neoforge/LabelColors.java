package gg.moonflower.etched.neoforge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record LabelColors(int primary, int secondary) {
    public static final LabelColors WHITE = new LabelColors(-1, -1);
    public static final Codec<LabelColors> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("primary").forGetter(LabelColors::primary),
            Codec.INT.fieldOf("secondary").forGetter(LabelColors::secondary)
    ).apply(instance, LabelColors::new));
}
