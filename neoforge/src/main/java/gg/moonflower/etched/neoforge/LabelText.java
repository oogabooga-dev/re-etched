package gg.moonflower.etched.neoforge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record LabelText(String author, String title) {
    public static final LabelText EMPTY = new LabelText("", "");
    public static final Codec<LabelText> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("author", "").forGetter(LabelText::author),
            Codec.STRING.optionalFieldOf("title", "").forGetter(LabelText::title)
    ).apply(instance, LabelText::new));
}
