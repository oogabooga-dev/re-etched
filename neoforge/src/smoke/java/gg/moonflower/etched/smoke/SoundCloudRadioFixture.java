package gg.moonflower.etched.smoke;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/** Loopback discovery, API and audio responses for one finite two-track SoundCloud set. */
public final class SoundCloudRadioFixture {
    static final String COVER_PATH = "/cover.jpg?fixture=" + java.util.UUID.randomUUID();
    static final String SET_URL = "https://soundcloud.com/etched-smoke/sets/formats";
    static final String SINGLE_URL = "https://soundcloud.com/etched-smoke/single";
    static final String GUEST_URL = "https://soundcloud.com/guest/encore";
    private static final ServerSocket listener = listen();

    private static ServerSocket listen() {
        try {
            var socket = new ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"));
            socket.setSoTimeout(45_000);
            return socket;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public static String localUrl(String path) {
        return "http://127.0.0.1:" + listener.getLocalPort() + path;
    }

    static void serveSet() {
        String clientId = "client_id=fixture";
        String resolve = resolvePath(SET_URL);
        String mp3 = rendition("/progressive", "mp3", "progressive", "audio/mpeg");
        String aac96 = rendition("/aac96", "aac_96k", "hls", "audio/mp4");
        String aac160 = rendition("/aac160", "aac_160k", "hls", "audio/mp4");
        try {
            discovery();
            text(resolve, "application/json", """
                    {"kind":"playlist","tracks":[{"id":1,"title":"Progressive MP3"},{"id":2,"title":"Segmented AAC"}]}
                    """);
            track("/tracks/1?" + clientId, aac160, mp3);
            mediaUrl("/progressive?" + clientId, "/sample.mp3");
            file("/sample.mp3", "audio/mpeg", "/audio/stereo-long.mp3");
            track("/tracks/2?" + clientId, aac96, aac160);
            mediaUrl("/aac160?" + clientId, "/aac/playlist.m3u8");
            serveAac();
        } catch (IOException failure) {
            throw new UncheckedIOException("Local SoundCloud station failed", failure);
        }
    }

    static void discMetadata() throws IOException {
        discovery();
        text(resolvePath(SINGLE_URL), "application/json",
                """
                {"kind":"track","user":{"username":"Solo"},"title":"Needle"}
                """);
        text(resolvePath(SET_URL), "application/json", """
                {"kind":"playlist","title":"Pair","user":{"username":"Solo"},"tracks":[
                  {"permalink_url":"%s","title":"Needle"},{"id":3},{"id":4,"policy":"BLOCK"}]}
                """.formatted(SINGLE_URL));
        text("/tracks/3?client_id=fixture", "application/json", """
                {"kind":"track","permalink_url":"%s","title":"Encore","user":{"username":"Guest"}}
                """.formatted(GUEST_URL));
    }

    static void playDiscSet() throws IOException {
        discovery();
        playKnownDiscSet();
    }

    static void playKnownDiscSet() throws IOException {
        String mp3 = rendition("/progressive", "mp3", "progressive", "audio/mpeg");
        String aac = rendition("/aac160", "aac_160k", "hls", "audio/mp4");
        discTrack(SINGLE_URL, mp3);
        mediaUrl("/progressive?client_id=fixture", "/sample.mp3");
        file("/sample.mp3", "audio/mpeg", "/audio/stereo-long.mp3");
        discTrack(GUEST_URL, aac);
        mediaUrl("/aac160?client_id=fixture", "/aac/playlist.m3u8");
        serveAac();
    }

    static void serveArtwork() {
        try (listener) {
            discovery();
            text(resolvePath(SET_URL), "application/json", "{\"artwork_url\":\"" + localUrl(COVER_PATH) + "\"}");
            var image = new java.awt.image.BufferedImage(32, 32, java.awt.image.BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) image.setRGB(x, y, 0xD00000);
            var encoded = new java.io.ByteArrayOutputStream();
            if (!javax.imageio.ImageIO.write(image, "JPEG", encoded)) throw new IOException("Missing JPEG fixture writer");
            DirectRadioClientSmoke.serveResponse(listener, COVER_PATH, "200 OK", "image/jpeg", encoded.toByteArray());
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static void discTrack(String page, String transcoding) throws IOException {
        String body = """
                {"kind":"track","streamable":true,"media":{"transcodings":[%s]}}
                """.formatted(transcoding);
        // The resolver refreshes the permanent page before opening its selected stream.
        text(resolvePath(page), "application/json", body);
        text(resolvePath(page), "application/json", body);
    }

    private static String resolvePath(String page) {
        return "/resolve?url=" + URLEncoder.encode(page, StandardCharsets.UTF_8) + "&client_id=fixture";
    }

    private static void discovery() throws IOException {
        text("/", "text/html", "<script src='/app.js'></script>");
        text("/app.js", "text/javascript", "var app={client_id:'fixture'}");
    }

    private static void serveAac() throws IOException {
        file("/aac/playlist.m3u8", "application/vnd.apple.mpegurl", "/audio/aac/playlist.m3u8");
        for (String file : List.of("init.mp4", "segment0.m4s", "segment1.m4s", "segment2.m4s")) {
            file("/aac/" + file, "audio/mp4", "/audio/aac/" + file);
        }
    }

    private static String rendition(String path, String preset, String protocol, String mime) {
        return """
                {"url":"%s","preset":"%s","format":{"protocol":"%s","mime_type":"%s"}}
                """.formatted(localUrl(path), preset, protocol, mime);
    }

    private static void track(String path, String first, String second) throws IOException {
        text(path, "application/json", """
                {"kind":"track","streamable":true,"media":{"transcodings":[%s,%s]}}
                """.formatted(first, second));
    }

    private static void mediaUrl(String path, String media) throws IOException {
        text(path, "application/json", "{\"url\":\"" + localUrl(media) + "\"}");
    }

    private static void text(String path, String type, String body) throws IOException {
        DirectRadioClientSmoke.serveResponse(listener, path, "200 OK", type, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void file(String path, String type, String resource) throws IOException {
        try (var input = Objects.requireNonNull(SoundCloudRadioFixture.class.getResourceAsStream(resource), resource)) {
            DirectRadioClientSmoke.serveResponse(listener, path, "200 OK", type, input.readAllBytes());
        }
    }
}
