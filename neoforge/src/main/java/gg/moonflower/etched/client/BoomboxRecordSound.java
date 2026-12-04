package gg.moonflower.etched.client;

import gg.moonflower.etched.api.sound.stream.MonoWrapper;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.entity.Entity;

final class BoomboxRecordSound extends EntityBoundSoundInstance {
    private final int attenuation;

    BoomboxRecordSound(SoundEvent event, Entity owner, int attenuation) {
        super(event, SoundSource.RECORDS, 4F, 1F, owner, owner.getRandom().nextLong());
        this.attenuation = attenuation;
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        var resolved = super.resolve(manager);
        if (resolved != null && sound != SoundManager.EMPTY_SOUND && sound != SoundManager.INTENTIONALLY_EMPTY_SOUND) {
            // Etched recordings use the pack's selected Ogg, streamed in mono with 4.x attenuation.
            sound = new Sound(sound.getLocation(), ConstantFloat.of(1F), ConstantFloat.of(1F), 1,
                    Sound.Type.FILE, true, false, attenuation);
        }
        return resolved;
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
        return buffers.getStream(sound.getPath(), looping).thenApply(MonoWrapper::new);
    }
}
