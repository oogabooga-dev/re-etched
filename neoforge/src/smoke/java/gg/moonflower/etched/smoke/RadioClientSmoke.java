package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.block.RadioBlock;
import gg.moonflower.etched.common.blockentity.RadioBlockEntity;
import gg.moonflower.etched.client.screen.RadioScreen;
import gg.moonflower.etched.client.radio.RadioClientRuntime;
import gg.moonflower.etched.common.network.play.SetRadioStationPacket;
import gg.moonflower.etched.neoforge.Etched;
import java.util.Map;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.util.RandomSource;

final class RadioClientSmoke {
    private enum Step { LOAD, CLEAR, OPEN, EDIT, STOP, OTHER, OTHER_STOPPED, OTHER_ENABLED, HISTORY_REMOVE, HISTORY_SELECT, REOPEN, REOPEN_OTHER, RETURN, PLAYBACK, DONE }
    private static Step step = Step.LOAD;
    private static CompletableFuture<Void> update;
    private static int ticks;
    private static int firstMenuId;
    private static final DirectRadioClientSmoke[] stations = DirectRadioClientSmoke.values();
    private static int stationIndex;

    static boolean tick(Minecraft game) {
        if (++ticks > 1200) throw new AssertionError("Radio synchronization timed out at " + step);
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
                    String texture = state.getValue(RadioBlock.PORTAL) ? "etched:block/portal_radio" : "etched:block/radio";
                    if (quads.isEmpty() || quads.stream().anyMatch(q -> !q.getSprite().contents().name().toString().equals(texture))) {
                        throw new AssertionError("Radio model missing for rotation " + state.getValue(RadioBlock.ROTATION));
                    }
                }
                DiscModelSmoke.checkLayers(game, Etched.PORTAL_RADIO_ITEM.toStack(), Map.of(0, "etched:item/portal_radio"));
                DiscModelSmoke.checkLayers(game, Etched.RADIO_ITEM.toStack(), Map.of(0, "etched:item/radio"));
                update = server.submit(() -> RadioWorldSmoke.radio(server.overworld(), pos).clearContent());
                step = Step.CLEAR;
            }
            case CLEAR -> {
                if (radio.getUrl() != null) return false;
                var ownerId = game.player.getUUID();
                update = server.submit(() -> {
                    var owner = server.getPlayerList().getPlayer(ownerId);
                    var standing = pos.east(2).south();
                    server.overworld().setBlockAndUpdate(standing.below(), Blocks.STONE.defaultBlockState());
                    owner.teleportTo(server.overworld(), standing.getX() + 0.5, standing.getY(), standing.getZ() + 0.5, 180, 0);
                    var block = RadioWorldSmoke.radio(server.overworld(), pos);
                    block.setUrl(RadioWorldSmoke.FIRST);
                    block.setUrl("");
                });
                step = Step.OPEN;
            }
            case OPEN -> {
                if (game.screen != null || game.player.distanceToSqr(pos.east(2).south().getCenter()) > 2
                        || !RadioWorldSmoke.FIRST.equals(radio.getUrl())) return false;
                open(game, pos);
                step = Step.EDIT;
            }
            case EDIT -> {
                if (!(game.screen instanceof RadioScreen screen)) return false;
                // The isolated client profile can outlive a previously interrupted smoke run.
                if (button(screen, "history.clear").active) click(screen, "history.clear");
                firstMenuId = screen.getMenu().containerId;
                var field = field(screen);
                check(RadioWorldSmoke.FIRST.equals(field.getValue()), "wrong initial station");
                field.setValue("invalid");
                check(!button(screen, "play").active && !button(screen, "stop").active, "invalid URL enables a command");
                field.setValue("  " + RadioWorldSmoke.SECOND + "  ");
                check(button(screen, "play").active, "valid URL rejected");
                click(screen, "play");
                check(history().isEmpty(), "history recorded Play before the server update");
                step = Step.STOP;
            }
            case STOP -> {
                var screen = (RadioScreen) game.screen;
                if (!button(screen, "stop").active || !radio.isManuallyEnabled()) return false;
                RadioWorldSmoke.checkState(game.level, pos, RadioWorldSmoke.SECOND, true, false);
                check(history().equals(List.of(RadioWorldSmoke.SECOND)), "missing confirmed station");
                click(screen, "stop");
                step = Step.OTHER;
            }
            case OTHER -> {
                var screen = (RadioScreen) game.screen;
                if (!button(screen, "play").active || radio.isManuallyEnabled()) return false;
                RadioWorldSmoke.checkState(game.level, pos, RadioWorldSmoke.SECOND, false, false);
                click(screen, "close");
                open(game, RadioWorldSmoke.POWERED);
                step = Step.OTHER_STOPPED;
            }
            case OTHER_STOPPED -> {
                if (!(game.screen instanceof RadioScreen screen)) return false;
                check(screen.getMenu().containerId != firstMenuId && RadioWorldSmoke.SECOND.equals(field(screen).getValue()),
                        "wrong powered radio menu");
                check(button(screen, "stop").active && !button(screen, "play").active, "redstone changed manual controls");
                // Stop retains the address, so it also acts as a barrier for the two preceding commands.
                PacketDistributor.sendToServer(new SetRadioStationPacket(firstMenuId, RadioWorldSmoke.FIRST));
                PacketDistributor.sendToServer(new SetRadioStationPacket(screen.getMenu().containerId, "invalid"));
                click(screen, "stop");
                step = Step.OTHER_ENABLED;
            }
            case OTHER_ENABLED -> {
                var screen = (RadioScreen) game.screen;
                if (!button(screen, "play").active || RadioWorldSmoke.radio(game.level, RadioWorldSmoke.POWERED).isManuallyEnabled()) return false;
                RadioWorldSmoke.checkState(game.level, RadioWorldSmoke.POWERED, RadioWorldSmoke.SECOND, false, true);
                field(screen).setValue(RadioWorldSmoke.FIRST);
                click(screen, "play");
                step = Step.HISTORY_REMOVE;
            }
            case HISTORY_REMOVE -> {
                var screen = (RadioScreen) game.screen;
                if (!button(screen, "stop").active || !button(screen, "history.clear").active) return false;
                check(history().equals(List.of(RadioWorldSmoke.FIRST, RadioWorldSmoke.SECOND)), "powered confirmation or order");
                historyClick(screen, 0, 1);
                check(history().equals(List.of(RadioWorldSmoke.SECOND)), "right click did not remove one station");
                RadioWorldSmoke.checkState(game.level, RadioWorldSmoke.POWERED, RadioWorldSmoke.FIRST, true, true);
                click(screen, "stop");
                step = Step.HISTORY_SELECT;
            }
            case HISTORY_SELECT -> {
                var screen = (RadioScreen) game.screen;
                if (!button(screen, "play").active) return false;
                historyClick(screen, 0, 0);
                check(field(screen).getValue().equals(RadioWorldSmoke.SECOND), "selection did not fill URL");
                check(!RadioWorldSmoke.radio(game.level, RadioWorldSmoke.POWERED).isManuallyEnabled(), "selection started radio");
                click(screen, "play");
                step = Step.REOPEN;
            }
            case REOPEN -> {
                var screen = (RadioScreen) game.screen;
                if (!button(screen, "stop").active || !RadioWorldSmoke.radio(game.level, RadioWorldSmoke.POWERED).isManuallyEnabled()) return false;
                RadioWorldSmoke.checkState(game.level, RadioWorldSmoke.POWERED, RadioWorldSmoke.SECOND, true, true);
                click(screen, "close");
                open(game, pos);
                step = Step.REOPEN_OTHER;
            }
            case REOPEN_OTHER -> {
                if (!(game.screen instanceof RadioScreen screen)) return false;
                check(RadioWorldSmoke.SECOND.equals(field(screen).getValue()) && button(screen, "play").active,
                        "stopped radio did not reopen with the submitted URL");
                click(screen, "close");
                open(game, RadioWorldSmoke.POWERED);
                step = Step.RETURN;
            }
            case RETURN -> {
                if (!(game.screen instanceof RadioScreen screen)) return false;
                check(RadioWorldSmoke.SECOND.equals(field(screen).getValue()) && button(screen, "stop").active,
                        "powered radio did not reopen enabled");
                check(button(screen, "history.clear").active && history().equals(List.of(RadioWorldSmoke.SECOND)),
                        "history lost after reopening radio");
                click(screen, "history.clear");
                check(!button(screen, "history.clear").active && history().isEmpty(), "clear did not empty history");
                RadioWorldSmoke.checkState(game.level, RadioWorldSmoke.POWERED, RadioWorldSmoke.SECOND, true, true);
                step = Step.PLAYBACK;
            }
            case PLAYBACK -> {
                if (!stations[stationIndex].tick(game, (RadioScreen) game.screen)) return false;
                ticks = 0;
                if (++stationIndex < stations.length) return false;
                var ownerId = game.player.getUUID();
                // Walking away must close the screen on both sides.
                update = server.submit(() -> {
                    RadioWorldSmoke.checkSaved(server.overworld(), RadioWorldSmoke.SECOND);
                    var owner = server.getPlayerList().getPlayer(ownerId);
                    owner.teleportTo(server.overworld(), 2.5, 100, 1.5, 180, 30);
                });
                step = Step.DONE;
            }
            case DONE -> {
                return game.screen == null && game.player.distanceToSqr(2.5, 100, 1.5) < 2;
            }
        }
        ticks = 0;
        return false;
    }

    private static List<String> history() {
        return RadioClientRuntime.getInstance().currentEntries();
    }

    private static void historyClick(RadioScreen screen, int row, int button) {
        check(screen.mouseClicked(screen.getGuiLeft() + 30, screen.getGuiTop() + 80 + row * 14, button),
                "history row click failed");
    }

    private static void open(Minecraft game, BlockPos pos) {
        game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND, TableWorldSmoke.hit(pos));
    }

    static EditBox field(RadioScreen screen) {
        return screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
    }

    static Button button(RadioScreen screen, String action) {
        var title = Component.translatable("screen.etched.radio." + action);
        return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getMessage().equals(title)).findFirst().orElseThrow();
    }

    static void click(RadioScreen screen, String action) {
        var button = button(screen, action);
        check(button.mouseClicked(button.getX() + 2, button.getY() + 2, 0), "button refused " + action);
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
}
