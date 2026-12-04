package gg.moonflower.etched.client;

import gg.moonflower.etched.client.radio.RecordStreamLoader;
import gg.moonflower.etched.client.radio.stream.RadioAudioStream;
import gg.moonflower.etched.common.item.LocalRecordPlayback;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.entity.Entity;

final class BoomboxStreamSound extends EntityBoundSoundInstance {
    private final RecordStreamLoader.Load load;
    private final RadioAudioStream audio;

    private final int attenuation;

    BoomboxStreamSound(Entity owner, RecordStreamLoader.Load load, RadioAudioStream audio, int attenuation) {
        super(LocalRecordPlayback.REMOTE_SOUND, SoundSource.RECORDS, 4F, 1F, owner, owner.getRandom().nextLong());
        this.attenuation = attenuation;
        this.load = load;
        this.audio = audio;
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        var event = new WeighedSoundEvents(getLocation(), null);
        sound = new Sound(getLocation(), ConstantFloat.of(1F), ConstantFloat.of(1F), 1,
                Sound.Type.FILE, true, false, attenuation);
        event.addSound(sound);
        return event;
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
        return load.transfer(audio) ? CompletableFuture.completedFuture(audio)
                : CompletableFuture.failedFuture(new IllegalStateException("Boombox stream is no longer available"));
    }
}
