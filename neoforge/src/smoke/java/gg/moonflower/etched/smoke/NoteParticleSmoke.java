package gg.moonflower.etched.smoke;

import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;

public final class NoteParticleSmoke {
    private static BlockPos expected;
    private static double height;
    private static int count;

    public static void observe(double x, double y, double z, double pitch, double dy, double dz) {
        if (expected == null) return;
        if (x != expected.getX() + 0.5 || y != expected.getY() + height || z != expected.getZ() + 0.5
                || pitch < 0 || pitch > 1 || dy != 0 || dz != 0) throw new AssertionError("Invalid note particle");
        count++;
    }

    static void check(ClientLevel level, BlockPos pos, double offset, boolean playing) {
        var above = level.getBlockState(pos.above());
        if (!above.isAir() || !Etched.SHOW_NOTES.get()) throw new AssertionError("Invalid note fixture");
        expected = pos;
        height = offset;
        try {
            sample(level, playing ? 1 : 0);
            if (playing) {
                Etched.SHOW_NOTES.set(false);
                sample(level, 0);
                Etched.SHOW_NOTES.set(true);
                level.setBlock(pos.above(), Blocks.STONE.defaultBlockState(), 2);
                sample(level, 0);
            }
        } finally {
            level.setBlock(pos.above(), above, 2);
            Etched.SHOW_NOTES.set(true);
            expected = null;
        }
    }

    private static void sample(ClientLevel level, int wanted) {
        count = 0;
        var state = level.getBlockState(expected);
        state.getBlock().animateTick(state, level, expected, RandomSource.create(12));
        if (count != wanted) throw new AssertionError("Expected " + wanted + " notes at " + expected + ", got " + count);
    }
}
