package gg.moonflower.etched.smoke;

import gg.moonflower.etched.client.radio.stream.RadioAacAudioStream;
import gg.moonflower.etched.client.radio.stream.RadioMp3AudioStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;

@EventBusSubscriber(modid = "etched_smoke", value = Dist.CLIENT)
public final class ClientAudioSmoke {
    private static SampleSound current;
    private static boolean finished;
    private static long deadline;

    @SubscribeEvent
    public static void onStreamingSource(PlayStreamingSourceEvent event) {
        if (event.getSound() instanceof SampleSound sample) {
            sample.playing = event.getChannel().playing();
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws IOException {
        Minecraft client = Minecraft.getInstance();
        if (!MultiplayerSmoke.ROLE.isEmpty() || Boolean.getBoolean("etched.smoke.tableClient") || finished || !(client.screen instanceof TitleScreen) || client.getOverlay() != null) return;
        if (current == null) {
            if (!AlbumModelSmoke.checkPackReloads(client)) return;
            DiscModelSmoke.run(client);
            start(client, "mono.mp3");
        } else if (current.playing) {
            client.getSoundManager().stop(current);
            if (current.file.equals("mono.mp3")) {
                start(client, "tone.aac");
            } else {
                InstalledJarSmoke.pass("album models before, during and after resource pack override; label editors, models and tints; blank and six disc models/tints; MP3 and AAC-LC on playing OpenAL channels");
                finished = true;
                client.stop();
            }
        } else if (System.nanoTime() > deadline) {
            throw new IllegalStateException("SoundEngine did not play " + current.file);
        }
    }

    private static void start(Minecraft client, String file) {
        current = new SampleSound(file);
        deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        client.getSoundManager().play(current);
    }

    // The vanilla menu-music event requests a streaming channel. Supply our local sample.
    private static final class SampleSound extends AbstractSoundInstance {
        private final String file;
        private volatile boolean playing;

        SampleSound(String file) {
            super(SoundEvents.MUSIC_MENU.value(), SoundSource.MASTER, SoundInstance.createUnseededRandom());
            this.file = file;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
            InputStream input = Objects.requireNonNull(ClientAudioSmoke.class.getResourceAsStream("/audio/" + file));
            try {
                return CompletableFuture.completedFuture(file.endsWith(".mp3")
                        ? new RadioMp3AudioStream(input) : new RadioAacAudioStream(input));
            } catch (IOException e) {
                return CompletableFuture.failedFuture(e);
            }
        }
    }
}
