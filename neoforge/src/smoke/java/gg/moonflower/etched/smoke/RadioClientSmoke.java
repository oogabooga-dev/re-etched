package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.block.RadioBlock;
import gg.moonflower.etched.common.blockentity.RadioBlockEntity;
import gg.moonflower.etched.neoforge.Etched;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;

final class RadioClientSmoke {
    private enum Step { LOAD, CLEAR, CHANGE }
    private static Step step = Step.LOAD;
    private static CompletableFuture<Void> update;
    private static int ticks;

    static boolean tick(Minecraft game) {
        if (++ticks > 400) throw new AssertionError("Radio synchronization timed out at " + step);
        if (update != null && !update.isDone()) return false;
        if (update != null) update.join();
        var pos = RadioWorldSmoke.STOPPED;
        if (!(game.level.getBlockEntity(pos) instanceof RadioBlockEntity radio)) return false;
        var server = game.getSingleplayerServer();
        switch (step) {
            case LOAD -> {
                if (radio.getUrl() == null || !(game.level.getBlockEntity(RadioWorldSmoke.POWERED) instanceof RadioBlockEntity other)
                        || other.getUrl() == null) return false;
                RadioWorldSmoke.checkState(game.level, pos, RadioWorldSmoke.FIRST, false, false);
                RadioWorldSmoke.checkState(game.level, RadioWorldSmoke.POWERED, RadioWorldSmoke.SECOND, true, true);
                for (var state : Etched.RADIO.get().getStateDefinition().getPossibleStates()) {
                    var model = game.getBlockRenderer().getBlockModel(state);
                    var quads = model.getQuads(state, null, RandomSource.create(0));
                    if (quads.isEmpty() || quads.stream().anyMatch(q -> !q.getSprite().contents().name().toString().equals("etched:block/radio"))) {
                        throw new AssertionError("Radio model missing for rotation " + state.getValue(RadioBlock.ROTATION));
                    }
                }
                DiscModelSmoke.checkLayers(game, Etched.RADIO_ITEM.toStack(), Map.of(0, "etched:item/radio"));
                update = server.submit(() -> RadioWorldSmoke.radio(server.overworld(), pos).clearContent());
                step = Step.CLEAR;
            }
            case CLEAR -> {
                if (radio.getUrl() != null) return false;
                update = server.submit(() -> {
                    var block = RadioWorldSmoke.radio(server.overworld(), pos);
                    block.setUrl(RadioWorldSmoke.SECOND);
                    block.setUrl("");
                });
                step = Step.CHANGE;
            }
            case CHANGE -> {
                if (!RadioWorldSmoke.SECOND.equals(radio.getUrl())) return false;
                RadioWorldSmoke.checkState(game.level, pos, RadioWorldSmoke.SECOND, false, false);
                return true;
            }
        }
        return false;
    }
}
