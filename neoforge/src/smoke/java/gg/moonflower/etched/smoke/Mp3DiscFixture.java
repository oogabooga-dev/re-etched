package gg.moonflower.etched.smoke;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

final class Mp3DiscFixture {
    static final String PATH = "/record.mp3?edition=1";
    static volatile boolean rejectedPageSent;
    static volatile boolean pendingOpen;
    static volatile boolean pendingClosed;
    private static volatile boolean jukeboxFinished;
    static volatile boolean coverPending;
    static volatile boolean coverPendingClosed;
    static volatile boolean coverPlayingClosed;
    static volatile boolean boomboxPending;
    static volatile boolean boomboxPendingClosed;
    private static CompletableFuture<Void> requests;
    static String base;

    static void start() throws IOException {
        var listener = new ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"));
        listener.setSoTimeout(180_000);
        base = "http://127.0.0.1:" + listener.getLocalPort();
        requests = CompletableFuture.runAsync(() -> {
            try (listener) {
                try (var html = listener.accept()) {
                    request(html, "HEAD /page.mp3");
                    headers(html, "text/html", true);
                }
                rejectedPageSent = true;
                try (var metadata = listener.accept()) {
                    request(metadata, "HEAD " + PATH);
                    headers(metadata, "audio/mpeg; charset=binary", true);
                }
                try (var pending = listener.accept()) {
                    var input = request(pending, "GET " + PATH);
                    headers(pending, "audio/mpeg", false);
                    pending.getOutputStream().write(new byte[]{'I','D','3'}); // Not enough bytes to identify the stream.
                    pendingOpen = true;
                    if (input.read() != -1) throw new AssertionError("Unexpected second request");
                }
                pendingClosed = true;
                playUntilClosed(listener);
                jukeboxFinished = true;

                playFinite(listener);
                try (var pending = listener.accept()) {
                    var input = request(pending, "GET " + PATH);
                    headers(pending, "audio/mpeg", false);
                    pending.getOutputStream().write(new byte[]{'I', 'D', '3'});
                    coverPending = true;
                    if (input.read() != -1) throw new AssertionError("Cover request was reused");
                }
                coverPendingClosed = true;
                playUntilClosed(listener);
                coverPlayingClosed = true;

                try (var pending = listener.accept()) {
                    var input = request(pending, "GET " + PATH);
                    headers(pending, "audio/mpeg", false);
                    pending.getOutputStream().write(new byte[]{'I', 'D', '3'});
                    boomboxPending = true;
                    if (input.read() != -1) throw new AssertionError("Boombox connection was reused");
                }
                boomboxPendingClosed = true;
                try (var failed = listener.accept()) {
                    request(failed, "GET " + PATH);
                    failed.getOutputStream().write("HTTP/1.1 503 Unavailable\r\nContent-Length: 0\r\n\r\n"
                            .getBytes(StandardCharsets.US_ASCII));
                }
                // A finite track should repeat once, then stay on the same connection across hands and inventory.
                playFinite(listener);
                playUntilClosed(listener); // Carried until dropped.
                playUntilClosed(listener); // Dropped until picked up.
                playUntilClosed(listener); // Picked up until paused.
                playUntilClosed(listener); // Resumed until world exit.
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        });
    }

    private static void playFinite(ServerSocket listener) throws IOException {
        try (var finite = listener.accept(); var mp3 = Objects.requireNonNull(
                Mp3DiscFixture.class.getResourceAsStream("/audio/mono.mp3"))) {
            request(finite, "GET " + PATH);
            headers(finite, "audio/mpeg", false);
            mp3.transferTo(finite.getOutputStream());
        }
    }

    private static void playUntilClosed(ServerSocket listener) throws IOException {
        try (var client = listener.accept(); var mp3 = Objects.requireNonNull(
                Mp3DiscFixture.class.getResourceAsStream("/audio/stereo-long.mp3"))) {
            var input = request(client, "GET " + PATH);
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
