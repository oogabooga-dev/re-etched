package gg.moonflower.etched.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.audio.Channel;
import gg.moonflower.etched.client.radio.stream.RadioAudioStream;
import java.nio.ByteBuffer;
import net.minecraft.client.sounds.AudioStream;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Channel.class)
public abstract class RadioChannelMixin {
    @Shadow private AudioStream stream;
    @Shadow public abstract boolean stopped();
    @Shadow public abstract void play();

    @Unique private boolean etched$explicitStop;
    @Unique private boolean etched$paused;
    @Unique private boolean etched$drained;
    @Unique private boolean etched$refilled;

    @Inject(method = "stop", at = @At("HEAD"))
    private void etched$recordStop(CallbackInfo ci) {
        this.etched$explicitStop = true;
    }

    @Inject(method = "pause", at = @At("HEAD"))
    private void etched$recordPause(CallbackInfo ci) {
        this.etched$paused = true;
    }

    @Inject(method = "unpause", at = @At("HEAD"))
    private void etched$recordUnpause(CallbackInfo ci) {
        this.etched$paused = false;
    }

    @Inject(method = "updateStream", at = @At("HEAD"))
    private void etched$beforeRefill(CallbackInfo ci) {
        this.etched$drained = this.stream instanceof RadioAudioStream
                && !this.etched$explicitStop && !this.etched$paused && this.stopped();
        this.etched$refilled = false;
    }

    @ModifyExpressionValue(method = "pumpBuffers", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/sounds/AudioStream;read(I)Ljava/nio/ByteBuffer;"))
    private ByteBuffer etched$observeRefill(ByteBuffer pcm) {
        if (this.etched$drained && pcm != null && pcm.hasRemaining()) this.etched$refilled = true;
        return pcm;
    }

    @Inject(method = "updateStream", at = @At("RETURN"))
    private void etched$resumeDrainedChannel(CallbackInfo ci) {
        // OpenAL stays STOPPED after queuing fresh buffers. ChannelAccess would
        // release the source here, including a final buffer followed by EOF.
        if (this.etched$refilled) this.play();
    }
}
