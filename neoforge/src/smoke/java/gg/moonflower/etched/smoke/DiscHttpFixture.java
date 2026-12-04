package gg.moonflower.etched.smoke;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

final class DiscHttpFixture {
    static final String MP3_PATH = "/record.mp3?edition=1";
    static final String VORBIS_PATH = "/recording?edition=vorbis";
    static final String VORBIS_PREVIEW = "/preview.ogg";
    static final String WAV_PATH = "/recording?edition=wav";
    static final String WAV_PREVIEW = "/preview.wav";
    static final String BANDCAMP_PATH = "/track/needle?edition=1";
    static final String ALBUM_PATH = "/album/pair";
    static volatile boolean albumDiscClosed;
    static String bandcampBase;
    static volatile boolean bandcampClosed;
    static volatile boolean wavClosed;
    static volatile boolean vorbisClosed;
    static volatile boolean rejectedPageSent;
    static volatile boolean pendingOpen;
    static volatile boolean pendingClosed;
    private static volatile boolean jukeboxFinished;
    static volatile boolean coverPending;
    static volatile boolean coverPendingClosed;
    static volatile boolean coverPlayingClosed;
    static volatile boolean albumPending;
    static volatile boolean albumPendingClosed;
    static volatile boolean albumPlayingClosed;
    static volatile boolean boomboxPending;
    static volatile boolean boomboxPendingClosed;
    static volatile boolean mixedBoxPlayingClosed;
    static volatile boolean mixedBoxPendingPause;
    static volatile boolean mixedBoxPauseClosed;
    static volatile boolean mixedBoxPendingReplace;
    static volatile boolean mixedBoxReplaceClosed;
    private static CompletableFuture<Void> requests;
    static String base;

    static void start(byte[] vorbisPrefix) throws IOException {
        var listener = new ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"));
        listener.setSoTimeout(180_000);
        base = "http://127.0.0.1:" + listener.getLocalPort();
        bandcampBase = "http://etched-smoke.bandcamp.com:" + listener.getLocalPort();
        requests = CompletableFuture.runAsync(() -> {
            try (listener) {
                try (var html = listener.accept()) {
                    request(html, "HEAD /page.mp3");
                    headers(html, "text/html", true);
                }
                rejectedPageSent = true;
                metadata(listener, MP3_PATH, "audio/mpeg; charset=binary");
                metadata(listener, VORBIS_PREVIEW, "audio/ogg");
                metadata(listener, VORBIS_PATH, "Application/Ogg; codecs=vorbis");
                metadata(listener, WAV_PREVIEW, "audio/wav");
                metadata(listener, WAV_PATH, "audio/x-wav");
                bandcampPage(listener, BANDCAMP_PATH, "/old.mp3");
                ProviderRadioSmoke.serveTralbum(listener, ALBUM_PATH, """
                        {"artist":"A","current":{"type":"album","title":"Pair"},"trackinfo":[
                          {"title":"First","title_link":"/track/first"},{"artist":"B","title":"Second","title_link":"/track/second"}]}
                        """);
                SoundCloudRadioFixture.discMetadata();
                stallUntilClosed(listener, () -> pendingOpen = true);
                pendingClosed = true;
                playUntilClosed(listener);
                jukeboxFinished = true;
                prefixUntilClosed(listener, VORBIS_PATH, "audio/ogg", vorbisPrefix);
                vorbisClosed = true;
                prefixUntilClosed(listener, WAV_PATH, "audio/wav", Arrays.copyOf(wav(128_000), 65_536));
                wavClosed = true;
                bandcampPage(listener, BANDCAMP_PATH, "/current.mp3");
                playUntilClosed(listener, "/current.mp3");
                bandcampClosed = true;
                bandcampPage(listener, "/track/first", "/first.mp3");
                playFinite(listener, "/first.mp3");
                bandcampPage(listener, "/track/second", "/second.mp3");
                playUntilClosed(listener, "/second.mp3");
                albumDiscClosed = true;
                SoundCloudRadioFixture.playDiscSet();

                playFinite(listener);
                stallUntilClosed(listener, () -> coverPending = true);
                coverPendingClosed = true;
                playUntilClosed(listener);
                coverPlayingClosed = true;

                playFinite(listener);
                stallUntilClosed(listener, () -> albumPending = true);
                albumPendingClosed = true;
                playUntilClosed(listener);
                albumPlayingClosed = true;

                // Both devices receive the same sleeve made from the table's finished recordings.
                for (int device = 0; device < 2; device++) {
                    try (var ogg = Objects.requireNonNull(DiscHttpFixture.class.getResourceAsStream("/audio/stereo.ogg"))) {
                        DirectRadioClientSmoke.serveResponse(listener, VORBIS_PATH, "200 OK", "audio/ogg", ogg.readAllBytes());
                    }
                    DirectRadioClientSmoke.serveResponse(listener, WAV_PATH, "200 OK", "audio/wav", wav(8_000));
                    bandcampPage(listener, BANDCAMP_PATH, "/device.mp3");
                    playFinite(listener, "/device.mp3");
                    SoundCloudRadioFixture.playKnownDiscSet();
                }

                stallUntilClosed(listener, () -> boomboxPending = true);
                boomboxPendingClosed = true;
                try (var failed = listener.accept()) {
                    request(failed, "GET " + MP3_PATH);
                    failed.getOutputStream().write("HTTP/1.1 503 Unavailable\r\nContent-Length: 0\r\n\r\n"
                            .getBytes(StandardCharsets.US_ASCII));
                }
                // A finite track should repeat once, then stay on the same connection across hands and inventory.
                playFinite(listener);
                playUntilClosed(listener); // Carried until dropped.
                playUntilClosed(listener); // Dropped until picked up.
                playUntilClosed(listener); // Picked up until paused.
                playUntilClosed(listener); // Resumed until the mixed cover replaces the disc.

                playFinite(listener); // MP3 followed by both local tracks inside the cover.
                playUntilClosed(listener); // Second lap, carried through both hands and inventory.
                mixedBoxPlayingClosed = true;
                stallUntilClosed(listener, () -> mixedBoxPendingPause = true);
                mixedBoxPauseClosed = true;
                stallUntilClosed(listener, () -> mixedBoxPendingReplace = true);
                mixedBoxReplaceClosed = true;
                playUntilClosed(listener); // Replacement disc until world exit.
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        });
    }

    private static void bandcampPage(ServerSocket listener, String path, String media) throws IOException {
        String json = """
                {"artist":"A &amp; B","current":{"type":"track","title":"Needle &amp; Thread"},
                 "trackinfo":[{"title":"Playback entry","file":{"mp3-128":"%s%s"}}]}
                """.formatted(base, media);
        ProviderRadioSmoke.serveTralbum(listener, path, json);
    }

    private static void metadata(ServerSocket listener, String path, String type) throws IOException {
        try (var client = listener.accept()) {
            request(client, "HEAD " + path);
            headers(client, type, true);
        }
    }

    private static void prefixUntilClosed(ServerSocket listener, String path, String type, byte[] prefix) throws IOException {
        try (var client = listener.accept()) {
            var input = request(client, "GET " + path);
            headers(client, type, false);
            client.getOutputStream().write(prefix);
            if (input.read() != -1) throw new AssertionError("Unexpected second request for " + path);
        }
    }

    private static byte[] wav(int frames) throws IOException {
        int sampleRate = 8_000;
        byte[] samples = new byte[frames];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = (byte) (128 + 32 * Math.sin(2 * Math.PI * 440 * i / sampleRate));
        }
        var format = new AudioFormat(sampleRate, 8, 1, false, false);
        var out = new ByteArrayOutputStream();
        try (var audio = new AudioInputStream(new ByteArrayInputStream(samples), format, samples.length)) {
            AudioSystem.write(audio, AudioFileFormat.Type.WAVE, out);
        }
        return out.toByteArray();
    }

    private static void stallUntilClosed(ServerSocket listener, Runnable opened) throws IOException {
        try (var client = listener.accept()) {
            var input = request(client, "GET " + MP3_PATH);
            headers(client, "audio/mpeg", false);
            client.getOutputStream().write(new byte[]{'I', 'D', '3'});
            opened.run();
            if (input.read() != -1) throw new AssertionError("Pending MP3 connection was reused");
        }
    }

    private static void playFinite(ServerSocket listener) throws IOException {
        playFinite(listener, MP3_PATH);
    }

    private static void playFinite(ServerSocket listener, String path) throws IOException {
        try (var finite = listener.accept(); var mp3 = Objects.requireNonNull(
                DiscHttpFixture.class.getResourceAsStream("/audio/mono.mp3"))) {
            request(finite, "GET " + path);
            headers(finite, "audio/mpeg", false);
            mp3.transferTo(finite.getOutputStream());
        }
    }

    private static void playUntilClosed(ServerSocket listener) throws IOException {
        playUntilClosed(listener, MP3_PATH);
    }

    private static void playUntilClosed(ServerSocket listener, String path) throws IOException {
        try (var client = listener.accept(); var mp3 = Objects.requireNonNull(
                DiscHttpFixture.class.getResourceAsStream("/audio/stereo-long.mp3"))) {
            var input = request(client, "GET " + path);
            headers(client, "audio/mpeg", false);
            var output = client.getOutputStream();
            byte[] sample = mp3.readAllBytes();
            int offset = 65_536;
            output.write(sample, 0, offset);
            // After startup, supply the fixture's 128 kbit/s MP3 at playback speed until the client closes it.
            client.setSoTimeout(250);
            for (int interval = 0; interval < 120; interval++) {
                try {
                    if (input.read() != -1) throw new AssertionError("MP3 connection was reused");
                    return;
                } catch (SocketTimeoutException stillPlaying) {
                    int length = Math.min(4096, sample.length - offset);
                    output.write(sample, offset, length);
                    offset += length;
                    if (offset == sample.length) offset = 0;
                }
            }
            throw new AssertionError("Playing MP3 connection never closed");
        }
    }

    private static BufferedReader request(Socket client, String expected) throws IOException {
        client.setSoTimeout(30_000);
        var input = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.US_ASCII));
        String request = input.readLine();
        if (!(expected + " HTTP/1.1").equals(request)) throw new AssertionError("Expected " + expected + ", got " + request);
        String line;
        while ((line = input.readLine()) != null) {
            if (line.isEmpty()) return input;
        }
        throw new EOFException("Incomplete request headers");
    }

    private static void headers(Socket client, String type, boolean head) throws IOException {
        String length = head ? "Content-Length: 65536\r\n" : "";
        client.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: " + type + "\r\n" + length
                + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
    }

    static boolean jukeboxFinished() {
        checkRequests();
        return jukeboxFinished;
    }

    static boolean checkRequests() {
        if (requests.isCompletedExceptionally()) requests.join();
        return requests.isDone();
    }
}
