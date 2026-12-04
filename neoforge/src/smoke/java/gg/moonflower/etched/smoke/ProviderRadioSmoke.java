package gg.moonflower.etched.smoke;

import gg.moonflower.etched.client.radio.RadioKey;
import gg.moonflower.etched.client.radio.RadioPlaybackManager;
import gg.moonflower.etched.client.radio.RadioPlaybackState;
import gg.moonflower.etched.mixin.client.GuiAccessor;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;

/** Exercises the installed providers through the placed radio with loopback-only Bandcamp and SoundCloud responses. */
final class ProviderRadioSmoke {
    private record Program(String url, List<String> titles) {}

    private static final String TRACK = "/track/only";
    private static final String ALBUM = "/album/pair";
    private static final List<String> observedTitles = new ArrayList<>();
    private static List<Program> programs;
    private static int programIndex;
    private static CompletableFuture<Void> responses;
    private static CompletableFuture<Void> worldChange;
    private static int ticks;

    static boolean tick(Minecraft game) throws IOException {
        if (++ticks > 1200) throw new AssertionError("Provider radio timed out at program " + programIndex + ", titles " + observedTitles);
        if (responses == null) {
            var listener = new ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"));
            listener.setSoTimeout(45_000);
            String base = "http://etched-smoke.bandcamp.com:" + listener.getLocalPort();
            programs = List.of(new Program(base + TRACK, List.of("Only")),
                    new Program(base + ALBUM, List.of("First & One", "Second")),
                    new Program(SoundCloudRadioFixture.SET_URL, List.of("Progressive MP3", "Segmented AAC")));
            responses = CompletableFuture.runAsync(() -> {
                serveBandcamp(listener);
                SoundCloudRadioFixture.serveSet();
            });
            tune(game);
            return false;
        }
        if (responses.isCompletedExceptionally()) responses.join();
        if (!worldChange.isDone()) return false;
        worldChange.join();
        var pos = RadioWorldSmoke.STOPPED;
        if (programIndex == programs.size()) {
            var radio = RadioWorldSmoke.radio(game.level, pos);
            return RadioWorldSmoke.SECOND.equals(radio.getUrl()) && !radio.isManuallyEnabled();
        }
        var program = programs.get(programIndex);
        var playback = RadioPlaybackManager.getInstance();
        var snapshot = playback.getSessionSnapshot(new RadioKey(game.level.dimension(), pos)).orElse(null);
        if (snapshot == null || !program.url().equals(snapshot.source())) return false;
        if (snapshot.failure() != null) throw new AssertionError("Provider playback failed: " + snapshot.failure());
        if (snapshot.state() == RadioPlaybackState.PLAYING && snapshot.streamTitle() != null) {
            var overlay = ((GuiAccessor) game.gui).getOverlayMessageString();
            String title = snapshot.streamTitle();
            if (overlay != null && title.equals(overlay.getString())
                    && (observedTitles.isEmpty() || !title.equals(observedTitles.getLast()))) {
                observedTitles.add(title);
            }
        }
        if (snapshot.state() != RadioPlaybackState.STOPPED) return false;
        if (!program.titles().equals(observedTitles)) {
            throw new AssertionError(program.url() + " played " + observedTitles);
        }
        com.mojang.logging.LogUtils.getLogger().info("Radio completed {} with HUD titles {}", program.url(), observedTitles);
        if (++programIndex < programs.size()) {
            tune(game);
        } else {
            responses.join();
            var server = game.getSingleplayerServer();
            worldChange = server.submit(() -> {
                var radio = RadioWorldSmoke.radio(server.overworld(), pos);
                radio.setUrl(RadioWorldSmoke.SECOND);
                radio.setUrl("");
            });
        }
        return false;
    }

    private static void tune(Minecraft game) {
        String url = programs.get(programIndex).url();
        observedTitles.clear();
        var server = game.getSingleplayerServer();
        worldChange = server.submit(() -> RadioWorldSmoke.radio(server.overworld(), RadioWorldSmoke.STOPPED)
                .setUrl(url));
    }

    private static void serveBandcamp(ServerSocket listener) {
        try (listener; var input = Objects.requireNonNull(ProviderRadioSmoke.class.getResourceAsStream("/audio/stereo-long.mp3"))) {
            byte[] mp3 = input.readAllBytes();
            String media = "http://127.0.0.1:" + listener.getLocalPort();
            String only = track("Only", "/track/only", media + "/only.mp3");
            String first = track("First & One", "/track/first", media + "/first.mp3");
            String second = track("Second", "/track/second", media + "/second.mp3");
            servePage(listener, TRACK, "track", only);
            DirectRadioClientSmoke.serveResponse(listener, "/only.mp3", "200 OK", "audio/mpeg", mp3);
            servePage(listener, ALBUM, "album", first + "," + second);
            DirectRadioClientSmoke.serveResponse(listener, "/first.mp3", "200 OK", "audio/mpeg", mp3);
            DirectRadioClientSmoke.serveResponse(listener, "/second.mp3", "200 OK", "audio/mpeg", mp3);
        } catch (IOException failure) {
            throw new AssertionError("Local Bandcamp responses failed", failure);
        }
    }

    private static String track(String title, String path, String media) {
        return """
                {"title":"%s","title_link":"%s","file":{"mp3-128":"%s"}}
                """.formatted(title, path, media);
    }

    private static void servePage(ServerSocket listener, String path, String type, String tracks) throws IOException {
        String json = """
                {"current":{"type":"%s"},"trackinfo":[%s]}
                """.formatted(type, tracks);
        serveTralbum(listener, path, json);
    }

    static void serveTralbum(ServerSocket listener, String path, String json) throws IOException {
        String html = "<script data-tralbum=\"" + json.replace("&", "&amp;").replace("\"", "&quot;") + "\"></script>";
        DirectRadioClientSmoke.serveResponse(listener, path, "200 OK", "text/html", html.getBytes(StandardCharsets.UTF_8));
    }
}
