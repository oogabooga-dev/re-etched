package gg.moonflower.etched.client.radio.stream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Objects;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VorbisReadBoundsTest {
    @Test
    void shortReadsKeepAllPcmBetweenVorbisPackets() throws IOException {
        byte[] reference = decode(64 * 1024);
        assertTrue(reference.length > 10_000);
        assertArrayEquals(reference, decode(99));
    }

    @Test
    void oversizedVorbisCommentStopsAtTheHeaderLimit() throws IOException {
        // A copy of the synthetic stereo.ogg with a 300,000-character TITLE tag, remuxed by FFmpeg.
        try (var fixture = new GZIPInputStream(Objects.requireNonNull(VorbisReadBoundsTest.class.getResourceAsStream(
                "/gg/moonflower/etched/client/radio/audio/long-comment.ogg.gz")))) {
            byte[] encoded = fixture.readAllBytes();
            var input = new ByteArrayInputStream(encoded);
            assertThrows(IOException.class, () -> new RadioOggAudioStream(input));
            assertEquals(256 * 1024, encoded.length - input.available());
        }
    }

    private static byte[] decode(int request) throws IOException {
        var input = Objects.requireNonNull(VorbisReadBoundsTest.class.getResourceAsStream(
                "/gg/moonflower/etched/client/radio/audio/stereo.ogg"));
        try (var decoder = new RadioOggAudioStream(input)) {
            var pcm = new ByteArrayOutputStream();
            int frame = decoder.getFormat().getFrameSize();
            while (true) {
                var chunk = decoder.read(request);
                if (!chunk.hasRemaining()) return pcm.toByteArray();
                assertTrue(chunk.remaining() <= request);
                assertEquals(0, chunk.remaining() % frame);
                byte[] block = new byte[chunk.remaining()];
                chunk.get(block);
                pcm.writeBytes(block);
            }
        }
    }
}
