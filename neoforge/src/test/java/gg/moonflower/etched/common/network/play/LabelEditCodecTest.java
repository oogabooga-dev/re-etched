package gg.moonflower.etched.common.network.play;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.EncoderException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LabelEditCodecTest {
    @Test
    void roundTripsOffhandAndBothFullLengthFields() {
        var packet = new ServerboundEditMusicLabelPacket(40, "Я".repeat(128), "曲".repeat(128));
        var buf = Unpooled.buffer();
        try {
            ServerboundEditMusicLabelPacket.CODEC.encode(buf, packet);
            assertEquals(packet, ServerboundEditMusicLabelPacket.CODEC.decode(buf));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }

    @Test
    void rejectsOverlongAuthorOrTitle() {
        String longText = "x".repeat(129);
        var buf = Unpooled.buffer();
        try {
            assertThrows(EncoderException.class, () -> ServerboundEditMusicLabelPacket.CODEC.encode(buf,
                    new ServerboundEditMusicLabelPacket(0, longText, "title")));
            buf.clear();
            assertThrows(EncoderException.class, () -> ServerboundEditMusicLabelPacket.CODEC.encode(buf,
                    new ServerboundEditMusicLabelPacket(0, "author", longText)));
        } finally {
            buf.release();
        }
    }
}
