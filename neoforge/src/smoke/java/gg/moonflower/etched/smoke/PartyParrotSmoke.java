package gg.moonflower.etched.smoke;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;

final class PartyParrotSmoke {
    static void block(ClientLevel level, BlockPos source) {
        var parrot = EntityType.PARROT.create(level);
        parrot.setPos(source.getX() + 1, source.getY(), source.getZ());
        parrot.setRecordPlayingNearby(source, true);
        parrot.aiStep();
        if (!parrot.isPartyParrot()) throw new AssertionError("Parrot ignored " + level.getBlockState(source));
        parrot.setPos(source.getX() + 8, source.getY(), source.getZ());
        parrot.aiStep();
        if (parrot.isPartyParrot()) throw new AssertionError("Parrot danced outside the block range");
    }

    static void minecart(ClientLevel level, double x, double y, double z, boolean playing) {
        var parrot = EntityType.PARROT.create(level);
        parrot.setPos(x, y, z);
        parrot.aiStep();
        if (parrot.isPartyParrot() != playing) throw new AssertionError("Wrong parrot response to minecart");
    }
}
