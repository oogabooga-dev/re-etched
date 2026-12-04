package gg.moonflower.etched.smoke;

import com.mojang.blaze3d.audio.Channel;
import gg.moonflower.etched.client.radio.stream.RadioAacAudioStream;
import gg.moonflower.etched.client.radio.stream.RadioAudioStream;
import gg.moonflower.etched.client.radio.stream.RadioMp3AudioStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.AudioFormat;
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
        if (!(event.getSound() instanceof SampleSound sample)) return;
        try {
            var channel = event.getChannel();
            if (!channel.playing()) throw new AssertionError("OpenAL did not play " + sample.file);
            if (sample.file.equals("underrun")) {
                awaitDrain(channel);
                channel.updateStream();
                if (!channel.playing()) throw new AssertionError("OpenAL discarded the radio with fresh PCM queued");
                awaitDrain(channel);
                channel.updateStream();
                if (!channel.stopped()) throw new AssertionError("Radio resumed after EOF");
            } else if (sample.file.equals("underrun-stop")) {
                channel.stop();
                channel.updateStream();
                if (!channel.stopped()) throw new AssertionError("A stopped radio resumed");
            }
            sample.check.complete(null);
        } catch (Throwable failure) {
            sample.check.completeExceptionally(failure);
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
        } else if (current.check.isDone()) {
            current.check.join();
            client.getSoundManager().stop(current);
            if (current.file.equals("mono.mp3")) {
                start(client, "tone.aac");
            } else if (current.file.equals("tone.aac")) {
                start(client, "underrun");
            } else if (current.file.equals("underrun")) {
                start(client, "underrun-stop");
            } else {
                InstalledJarSmoke.pass("album models before, during and after resource pack override; label editors, models and tints; blank and six disc models/tints; MP3 and AAC-LC on playing OpenAL channels; drained radio channel resumed its final PCM, respected EOF and explicit stop");
                finished = true;
                client.stop();
            }
        } else if (System.nanoTime() > deadline) {
            throw new IllegalStateException("SoundEngine did not play " + current.file);
        }
    }

    // The sound executor owns this channel. Withhold its tick until OpenAL has
    // consumed all queued buffers, then run the same update as ChannelAccess.
    private static void awaitDrain(Channel channel) throws InterruptedException {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!channel.stopped()) {
            if (System.nanoTime() > until) throw new AssertionError("OpenAL did not drain");
            Thread.sleep(5);
        }
    }

    private static final class ShortRadioStream implements RadioAudioStream {
        private final CompletableFuture<Termination> end = new CompletableFuture<>();
        private int reads;

        public AudioFormat getFormat() { return new AudioFormat(8000, 16, 1, true, false); }

        public ByteBuffer read(int size) {
            // Four initial 25 ms buffers, then a 350 ms tail in the first refill.
            if (++reads <= 4) return ByteBuffer.allocateDirect(400);
            if (reads == 5) return ByteBuffer.allocateDirect(5600);
            end.complete(new Termination(TerminalState.EOF, null));
            return ByteBuffer.allocateDirect(0);
        }

        public CompletableFuture<Termination> termination() { return end; }

        public void close() { end.complete(new Termination(TerminalState.CLOSED, null)); }
    }

    private static void start(Minecraft client, String file) {
        current = new SampleSound(file);
        deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        client.getSoundManager().play(current);
    }

    // The vanilla menu-music event requests a streaming channel. Supply our local sample.
    private static final class SampleSound extends AbstractSoundInstance {
        private final String file;
        private final CompletableFuture<Void> check = new CompletableFuture<>();

        SampleSound(String file) {
            super(SoundEvents.MUSIC_MENU.value(), SoundSource.MASTER, SoundInstance.createUnseededRandom());
            this.file = file;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
            if (file.startsWith("underrun")) return CompletableFuture.completedFuture(new ShortRadioStream());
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
