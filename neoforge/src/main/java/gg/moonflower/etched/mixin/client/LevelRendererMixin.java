package gg.moonflower.etched.mixin.client;

import gg.moonflower.etched.client.RemoteRecordPlayback;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    // Ejection and replacement can arrive before an HTTP request has produced a SoundInstance.
    @Inject(method = "stopJukeboxSong", at = @At("HEAD"))
    private void etched$cancelRemoteRecord(BlockPos pos, CallbackInfo ci) {
        RemoteRecordPlayback.stop(pos);
    }
}
