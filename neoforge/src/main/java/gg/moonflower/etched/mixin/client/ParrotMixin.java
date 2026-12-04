package gg.moonflower.etched.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.moonflower.etched.client.BoomboxPlayback;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Parrot.class)
public abstract class ParrotMixin {
    @Unique
    private static final TagKey<Block> etched$audioProviders = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("etched", "audio_providers"));

    @Shadow
    private boolean partyParrot;

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"))
    private boolean etched$recognizeAudioProviders(BlockState state, Block block, Operation<Boolean> original) {
        return original.call(state, block) || block == Blocks.JUKEBOX && state.is(etched$audioProviders);
    }

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void etched$danceToMovingRecords(CallbackInfo callback) {
        var parrot = (Parrot) (Object) this;
        if (parrot.level().isClientSide && BoomboxPlayback.isPlayingNear(parrot)) partyParrot = true;
    }
}
