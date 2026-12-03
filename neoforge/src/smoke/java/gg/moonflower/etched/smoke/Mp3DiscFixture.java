package gg.moonflower.etched.smoke;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

final class Mp3DiscFixture {
    static final String PATH = "/record.mp3?edition=1";
    static volatile boolean rejectedPageSent;
    static volatile boolean pendingOpen;
    static volatile boolean pendingClosed;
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
                try (var playing = listener.accept(); var mp3 = Objects.requireNonNull(
                        Mp3DiscFixture.class.getResourceAsStream("/audio/stereo-long.mp3"))) {
                    var input = request(playing, "GET " + PATH);
                    headers(playing, "audio/mpeg", false);
                    playing.getOutputStream().write(mp3.readNBytes(65_536));
                    if (input.read() != -1) throw new AssertionError("MP3 connection was reused");
                }
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        });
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

    static boolean finished() {
        if (requests.isCompletedExceptionally()) requests.join();
        return requests.isDone();
    }
}
