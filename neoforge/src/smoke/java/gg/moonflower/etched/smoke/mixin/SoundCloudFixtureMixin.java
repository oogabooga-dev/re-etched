package gg.moonflower.etched.smoke.mixin;

import gg.moonflower.etched.client.radio.source.SoundCloudRadioSourceResolver;
import gg.moonflower.etched.smoke.SoundCloudRadioFixture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Only the smoke mod substitutes the two remote endpoints used for discovery and API requests. */
@Mixin(value = SoundCloudRadioSourceResolver.class, remap = false)
abstract class SoundCloudFixtureMixin {
    @ModifyConstant(method = "<clinit>", constant = @Constant(stringValue = "https://soundcloud.com/"))
    private static String localHomepage(String original) {
        return Boolean.getBoolean("etched.smoke.tableClient") ? SoundCloudRadioFixture.localUrl("/") : original;
    }

    @ModifyConstant(method = "<clinit>", constant = @Constant(stringValue = "https://api-v2.soundcloud.com/resolve"))
    private static String localResolveEndpoint(String original) {
        return Boolean.getBoolean("etched.smoke.tableClient") ? SoundCloudRadioFixture.localUrl("/resolve") : original;
    }
}
