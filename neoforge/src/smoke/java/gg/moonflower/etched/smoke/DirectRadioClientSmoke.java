package gg.moonflower.etched.smoke;

import gg.moonflower.etched.client.radio.RadioKey;
import gg.moonflower.etched.client.radio.RadioPlaybackManager;
import gg.moonflower.etched.client.radio.sound.RadioSoundInstance;
import gg.moonflower.etched.client.screen.RadioScreen;
import gg.moonflower.etched.common.block.RadioBlock;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;

@EventBusSubscriber(modid = "etched_smoke", value = Dist.CLIENT)
public enum DirectRadioClientSmoke {
    MP3("/live.mp3", "audio/mpeg"),
    VORBIS("/live.ogg", "audio/ogg"),
    M3U(MP3, new Playlist("/stations/radio.m3u", "audio/x-mpegurl",
            "#EXTM3U\nunavailable\n../live.mp3\n")),
    PLS(VORBIS, new Playlist("/stations/radio.pls", "audio/x-scpls",
            "[playlist]\nFile1=unavailable\nFile2=../live.ogg\nNumberOfEntries=2\nVersion=2\n")),
    ICY("/icy.mp3", "audio/mpeg");

    private record Playlist(String path, String contentType, String body) {}

    private final String path;
    private final String contentType;
    private final Playlist playlist;
    private static volatile DirectRadioClientSmoke active;
    private static final IcyTitleSmoke icyTitles = new IcyTitleSmoke();

    DirectRadioClientSmoke(String path, String contentType) {
        this.path = path;
        this.contentType = contentType;
        this.playlist = null;
    }

    DirectRadioClientSmoke(DirectRadioClientSmoke stream, Playlist playlist) {
        this.path = stream.path;
        this.contentType = stream.contentType;
        this.playlist = playlist;
    }

    private enum Step { SETUP, TUNE, UNPOWER, START, TITLES, STALL, POWERED, RESUMED, STOPPED, RESTORED }
    private Step step = Step.SETUP;
    private final AtomicInteger starts = new AtomicInteger();
    private final AtomicInteger closed = new AtomicInteger();
    private volatile RadioSoundInstance sound;
    private CompletableFuture<Void> worldChange;
    private CompletableFuture<Void> connections;
    private ServerSocket station;
    private String url;
    private long started, lastTick, maxTick, maxClick, stopRequested, stopNanos;
    private int warmupTicks;
    private long baselineGap;
    private Step lastStep;
    private int ticks, clicks;

    @SubscribeEvent
    public static void onStreamingSource(PlayStreamingSourceEvent event) {
        var test = active;
        if (test != null && event.getSound() instanceof RadioSoundInstance radio && radio.key().pos().equals(RadioWorldSmoke.POWERED)
                && event.getChannel().playing()) {
            test.sound = radio;
            test.starts.incrementAndGet();
        }
    }

    boolean tick(Minecraft game, RadioScreen screen) {
        if (step != lastStep) {
            com.mojang.logging.LogUtils.getLogger().info("Radio {} smoke: {}", name(), step);
            lastStep = step;
        }
        if (worldChange != null && !worldChange.isDone()) return false;
        if (worldChange != null) worldChange.join();
        if (connections != null && connections.isCompletedExceptionally()) connections.join();
        var pos = RadioWorldSmoke.POWERED;
        var radio = RadioWorldSmoke.radio(game.level, pos);
        var key = new RadioKey(game.level.dimension(), pos);
        var playback = RadioPlaybackManager.getInstance();
        var server = game.getSingleplayerServer();
        var level = server.overworld();
        switch (step) {
            case SETUP -> {
                // Compare render-thread gaps with the same world and screen before opening a stream.
                long now = System.nanoTime();
                if (warmupTicks > 0) baselineGap = Math.max(baselineGap, now - lastTick);
                lastTick = now;
                if (++warmupTicks < 40) return false;
                active = this;
                startStation(game);
                RadioClientSmoke.click(screen, "stop");
                step = Step.TUNE;
            }
            case TUNE -> {
                if (!RadioClientSmoke.button(screen, "play").active || radio.isManuallyEnabled()) return false;
                worldChange = server.submit(() -> { level.removeBlock(pos.east(), false); });
                step = Step.UNPOWER;
            }
            case UNPOWER -> {
                if (radio.getBlockState().getValue(RadioBlock.POWERED)) return false;
                RadioClientSmoke.field(screen).setValue(url);
                RadioClientSmoke.click(screen, "play");
                step = Step.START;
            }
            case START -> {
                if (!url.equals(radio.getUrl()) || starts.get() != 1 || !playback.isPlaying(key)) return false;
                if (!sound.streamTransferred() || sound.getX() != pos.getX() + 0.5
                        || sound.getY() != pos.getY() + 0.5 || sound.getZ() != pos.getZ() + 0.5) {
                    throw new AssertionError(name() + " channel did not belong to the placed radio");
                }
                if (this == ICY) {
                    NoteParticleSmoke.check(game.level, pos, 0.7D, true);
                    PartyParrotSmoke.block(game.level, pos);
                }
                started = lastTick = System.nanoTime();
                step = this == ICY ? Step.TITLES : Step.STALL;
            }
            case TITLES -> {
                if (starts.get() != 1 || !playback.isPlaying(key) || !game.getSoundManager().isActive(sound)) {
                    throw new AssertionError("ICY playback interrupted during a title change");
                }
                if (!icyTitles.checkTitle(game, playback.getSessionSnapshot(key).orElseThrow())) return false;
                started = lastTick = System.nanoTime();
                step = Step.STALL;
            }
            case STALL -> {
                long now = System.nanoTime();
                maxTick = Math.max(maxTick, now - lastTick);
                lastTick = now;
                if (++ticks % 4 == 0) clickSound(game);
                if (now - started < TimeUnit.SECONDS.toNanos(5)) return false;
                if (ticks < 40 || clicks < 5 || maxTick > allowedTickGap()
                        || maxClick > TimeUnit.MILLISECONDS.toNanos(250)) throw new AssertionError(name() + " stall blocked client: " + metrics());
                worldChange = server.submit(() -> { level.setBlockAndUpdate(pos.east(), Blocks.REDSTONE_BLOCK.defaultBlockState()); });
                step = Step.POWERED;
            }
            case POWERED -> {
                if (radio.isConfiguredAndEnabled() || playback.isPlaying(key) || closed.get() != 1
                        || game.getSoundManager().isActive(sound)) return false;
                if (this == ICY) NoteParticleSmoke.check(game.level, pos, 0.7D, false);
                if (!radio.isManuallyEnabled()) throw new AssertionError("Redstone erased manual start");
                worldChange = server.submit(() -> { level.removeBlock(pos.east(), false); });
                step = Step.RESUMED;
            }
            case RESUMED -> {
                if (starts.get() != 2 || !playback.isPlaying(key)) return false;
                stopRequested = System.nanoTime();
                RadioClientSmoke.click(screen, "stop");
                clickSound(game);
                step = Step.STOPPED;
            }
            case STOPPED -> {
                if (radio.isManuallyEnabled() || playback.isPlaying(key)) return false;
                if (stopNanos == 0) {
                    stopNanos = System.nanoTime() - stopRequested;
                    if (stopNanos > allowedTickGap() + TimeUnit.MILLISECONDS.toNanos(100)) throw new AssertionError("Slow manual stop: " + metrics());
                }
                if (closed.get() != 2 || game.getSoundManager().isActive(sound)) return false;
                if (!url.equals(radio.getUrl()) || starts.get() != 2) throw new AssertionError("Manual stop lost station");
                connections.join();
                com.mojang.logging.LogUtils.getLogger().info("Radio {} smoke passed: {}, two closed audio connections", name(), metrics());
                RadioClientSmoke.click(screen, "history.clear");
                worldChange = server.submit(() -> {
                    level.setBlockAndUpdate(pos.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                    RadioWorldSmoke.radio(level, pos).setUrl(RadioWorldSmoke.SECOND);
                });
                step = Step.RESTORED;
            }
            case RESTORED -> {
                if (!radio.isManuallyEnabled() || !RadioWorldSmoke.SECOND.equals(radio.getUrl())
                        || !RadioClientSmoke.button(screen, "stop").active) return false;
                active = null;
                return true;
            }
        }
        return false;
    }

    private void clickSound(Minecraft game) {
        long before = System.nanoTime();
        game.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        maxClick = Math.max(maxClick, System.nanoTime() - before);
        clicks++;
    }

    private long allowedTickGap() {
        return Math.clamp(baselineGap + TimeUnit.MILLISECONDS.toNanos(250),
                TimeUnit.SECONDS.toNanos(1), TimeUnit.SECONDS.toNanos(2));
    }

    private String metrics() {
        return "baselineGapMs=" + baselineGap / 1_000_000 + ", ticks=" + ticks + ", clicks=" + clicks + ", maxTickMs=" + maxTick / 1_000_000 + ", maxClickMs=" + maxClick / 1_000_000 + ", stopMs=" + stopNanos / 1_000_000;
    }

    private void startStation(Minecraft game) {
        try {
            station = new ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"));
            station.setSoTimeout(25_000);
            url = "http://127.0.0.1:" + station.getLocalPort() + (playlist == null ? path : playlist.path());
        } catch (IOException failure) {
            throw new AssertionError(failure);
        }
        connections = CompletableFuture.runAsync(() -> {
            try (var listener = station; var source = contentType.equals("audio/mpeg")
                    ? Objects.requireNonNull(DirectRadioClientSmoke.class.getResourceAsStream("/audio/stereo-long.mp3"))
                    : game.getResourceManager().open(ResourceLocation.withDefaultNamespace("sounds/records/cat.ogg"))) {
                int size = this == ICY ? IcyTitleSmoke.AUDIO_BYTES : 65_536;
                byte[] prefix = source.readNBytes(size);
                if (prefix.length != size) throw new AssertionError("Short " + name() + " fixture");
                for (int i = 0; i < 2; i++) {
                    if (playlist != null) {
                        serveResponse(listener, playlist.path(), "200 OK", playlist.contentType(), playlist.body().getBytes(StandardCharsets.UTF_8));
                        serveResponse(listener, "/stations/unavailable", "503 Service Unavailable", "text/plain", new byte[0]);
                    }
                    try (Socket client = listener.accept()) {
                        var input = readRequest(client, path, this == ICY);
                        var output = client.getOutputStream();
                        if (this == ICY) {
                            icyTitles.serve(output, prefix, i == 0);
                        } else {
                            output.write(("HTTP/1.1 200 OK\r\nContent-Type: " + contentType + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                            output.write(prefix);
                            output.flush();
                        }
                        // Hold the response open. Only the client can end this connection.
                        if (input.read() != -1) throw new AssertionError("Extra request on live connection");
                        closed.incrementAndGet();
                    }
                }
            } catch (IOException failure) {
                throw new AssertionError("Local " + name() + " station failed", failure);
            }
        });
    }

    static void serveResponse(ServerSocket listener, String path, String status, String type, byte[] bytes)
            throws IOException {
        try (Socket client = listener.accept()) {
            readRequest(client, path, false);
            var output = client.getOutputStream();
            output.write(("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: "
                    + bytes.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            output.write(bytes);
        }
    }

    private static BufferedReader readRequest(Socket client, String path, boolean expectIcy) throws IOException {
        client.setSoTimeout(22_000);
        var input = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.US_ASCII));
        String request = input.readLine();
        if (!("GET " + path + " HTTP/1.1").equals(request)) {
            throw new AssertionError("Expected request for " + path + ", got " + request);
        }
        boolean requestedMetadata = false;
        String header;
        do {
            header = input.readLine();
            if (header == null) throw new AssertionError("Incomplete station request");
            if ("Icy-MetaData: 1".equalsIgnoreCase(header)) requestedMetadata = true;
        } while (!header.isEmpty());
        if (expectIcy && !requestedMetadata) throw new AssertionError("Client did not request ICY metadata");
        return input;
    }
}
