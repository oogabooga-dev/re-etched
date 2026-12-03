package gg.moonflower.etched.smoke;

import gg.moonflower.etched.client.radio.RadioSession;
import gg.moonflower.etched.mixin.client.GuiAccessor;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** The local station sends each change only after the client observes the previous title. */
final class IcyTitleSmoke {
    private static final String[] TITLES = {"Artist - First track", "Artist - Second track", ""};
    private static final int INTERVAL = 4096;
    static final int AUDIO_BYTES = (16 + 2 * (TITLES.length - 1)) * INTERVAL;
    private final Semaphore observed = new Semaphore(0);
    private int nextTitle;

    void serve(OutputStream output, byte[] audio, boolean firstConnection) throws IOException {
        var mp3 = new ByteArrayInputStream(audio);
        output.write(("HTTP/1.1 200 OK\r\nContent-Type: audio/mpeg\r\nicy-metaint: " + INTERVAL
                + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        // Supply the 64 KiB startup buffer before waiting for a visible title.
        writeAudio(output, mp3, 16, TITLES[0]);
        if (firstConnection) {
            for (int i = 1; i < TITLES.length; i++) {
                try {
                    if (!observed.tryAcquire(12, TimeUnit.SECONDS)) {
                        throw new AssertionError("ICY title did not reach the HUD: " + TITLES[i - 1]);
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrupted while waiting for the ICY title", interrupted);
                }
                writeAudio(output, mp3, 2, TITLES[i]);
            }
        }
    }

    private static void writeAudio(OutputStream output, InputStream mp3, int intervals, String title)
            throws IOException {
        byte[] metadata = ("StreamTitle='" + title + "';").getBytes(StandardCharsets.US_ASCII);
        int blocks = (metadata.length + 15) / 16;
        for (int i = 0; i < intervals; i++) {
            byte[] audio = mp3.readNBytes(INTERVAL);
            output.write(audio);
            if (i == 0) {
                output.write(blocks);
                output.write(metadata);
                output.write(new byte[blocks * 16 - metadata.length]);
            } else {
                output.write(0);
            }
        }
        output.flush();
    }

    boolean checkTitle(Minecraft game, RadioSession.Snapshot snapshot) {
        String title = TITLES[nextTitle];
        var expected = title.isEmpty() ? Component.translatable("sound_source.etched.radio") : Component.literal(title);
        var overlay = ((GuiAccessor) game.gui).getOverlayMessageString();
        if (!expected.equals(overlay) || !Objects.equals(snapshot.streamTitle(), title.isEmpty() ? null : title)) {
            return false;
        }
        com.mojang.logging.LogUtils.getLogger().info("ICY playback HUD: {}", overlay.getString());
        if (++nextTitle == TITLES.length) return true;
        observed.release();
        return false;
    }
}
