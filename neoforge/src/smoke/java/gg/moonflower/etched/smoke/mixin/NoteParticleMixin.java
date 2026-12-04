package gg.moonflower.etched.smoke.mixin;

import gg.moonflower.etched.smoke.NoteParticleSmoke;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class NoteParticleMixin {
    @Inject(method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V", at = @At("HEAD"))
    private void etched$observeNote(ParticleOptions type, double x, double y, double z, double pitch,
            double dy, double dz, CallbackInfo callback) {
        if (type == ParticleTypes.NOTE) NoteParticleSmoke.observe(x, y, z, pitch, dy, dz);
    }
}
