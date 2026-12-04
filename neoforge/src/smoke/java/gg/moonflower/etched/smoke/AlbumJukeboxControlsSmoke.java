package gg.moonflower.etched.smoke;

import gg.moonflower.etched.client.screen.AlbumJukeboxScreen;
import gg.moonflower.etched.common.block.AlbumJukeboxBlock;
import gg.moonflower.etched.common.blockentity.AlbumJukeboxBlockEntity;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.common.item.LocalRecordPlayback;
import gg.moonflower.etched.common.menu.AlbumJukeboxMenu;
import gg.moonflower.etched.common.network.play.SelectAlbumTrackPacket;
import gg.moonflower.etched.neoforge.Etched;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

@EventBusSubscriber(modid = "etched_smoke", value = Dist.CLIENT)
public final class AlbumJukeboxControlsSmoke {
    private static final BlockPos POS = AlbumJukeboxWorldSmoke.POS.north(3);
    private record Expected(String sound, int slot, String tooltipEnd, String action) {}
    private static final String MP3 = "etched:record_stream";
    private static final String CAT = "minecraft:music_disc.cat";
    private static final String THIRTEEN = "minecraft:music_disc.13";
    private static final String BLOCKS = "minecraft:music_disc.blocks";
    private static final List<Expected> sequence = List.of(
            new Expected(CAT, 1, "First (1/2)", "Next"),
            new Expected(THIRTEEN, 1, "Second (2/2)", "Next"),
            new Expected(MP3, 2, null, "finish"),
            new Expected(BLOCKS, 6, "blocks (1/1)", "Next"),
            new Expected(CAT, 1, "First (1/2)", "Last"),
            new Expected(BLOCKS, 6, "blocks (1/1)", "pendingLast"),
            new Expected(THIRTEEN, 1, "Second (2/2)", "Last"),
            new Expected(CAT, 1, "First (1/2)", "relay"),
            new Expected(THIRTEEN, 1, "Second (2/2)", "remoteRelay"),
            new Expected(MP3, 2, "Название A (1/1)", "power"));
    private static final List<SoundInstance> starts = new CopyOnWriteArrayList<>();
    private enum Step { PLACE, OPEN, PLAY, SKIP_PENDING, CHECK_IGNORED, CHECK_REMOTE_RELAY, POWERED, UNPOWER, RESUMED, FINISH }
    private static Step step = Step.PLACE;
    private static int index;
    private static int ticks;
    private static CompletableFuture<?> pending;

    @SubscribeEvent
    public static void onStreamingSource(PlayStreamingSourceEvent event) {
        var sound = event.getSound();
        if (sound.getSource() == SoundSource.RECORDS && POS.equals(BlockPos.containing(sound.getX(), sound.getY(), sound.getZ()))
                && event.getChannel().playing()) starts.add(sound);
    }

    static boolean tick(Minecraft game) {
        DiscHttpFixture.checkRequests();
        if (++ticks > 400) throw new AssertionError("Album controls timeout at " + step + ", selection " + index + ", starts " + starts);
        if (pending != null) {
            if (!pending.isDone()) return false;
            pending.join();
            pending = null;
        }
        var server = game.getSingleplayerServer();
        var id = game.player.getUUID();
        switch (step) {
            case PLACE -> {
                pending = server.submit(() -> prepare(server.getPlayerList().getPlayer(id)));
                step = Step.OPEN;
            }
            case OPEN -> {
                if (game.player.distanceToSqr(POS.getCenter()) > 10 || !game.level.getBlockState(POS).is(Etched.ALBUM_JUKEBOX.get())) return false;
                game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND, TableWorldSmoke.hit(POS));
                step = Step.PLAY;
            }
            case PLAY -> {
                if (!(game.screen instanceof AlbumJukeboxScreen screen) || !screen.getMenu().getSlot(6).hasItem()
                        || starts.size() <= index) return false;
                var entry = sequence.get(index);
                if (!starts.get(index).getLocation().toString().equals(entry.sound())
                        || !screen.getMenu().pos().equals(POS)) throw new AssertionError("Wrong selection at " + index + ": " + starts);
                if (entry.action().equals("finish")) {
                    index++;
                    return false; // The short MP3 must advance to the next slot without a click.
                }
                if (starts.size() != index + 1) throw new AssertionError("Unexpected extra sound at " + index);
                if (starts.stream().filter(game.getSoundManager()::isActive).count() != 1) return false;
                checkDisplay(game, screen, entry.slot(), entry.slot(), entry.tooltipEnd());
                checkDisplay(game, screen, entry.slot(), entry.slot() == 1 ? 6 : 1, null);
                switch (entry.action()) {
                    case "relay" -> {
                        pending = server.submit(() -> relayFromViewer(server.overworld(), false));
                        step = Step.CHECK_IGNORED;
                    }
                    case "pendingLast" -> {
                        click(screen, "Last");
                        step = Step.SKIP_PENDING;
                    }
                    case "remoteRelay" -> {
                        pending = server.submit(() -> relayRemote(server.overworld(), false));
                        step = Step.CHECK_REMOTE_RELAY;
                    }
                    case "power" -> {
                        pending = server.submit(() -> server.overworld().setBlockAndUpdate(POS.east(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
                        step = Step.POWERED;
                    }
                    default -> click(screen, entry.action());
                }
                index++;
            }
            case SKIP_PENDING -> {
                if (!DiscHttpFixture.albumPending) return false;
                var screen = (AlbumJukeboxScreen) game.screen;
                checkDisplay(game, screen, 2, 2, "Название A (1/1)");
                click(screen, "Last");
                step = Step.PLAY;
            }
            case CHECK_REMOTE_RELAY -> {
                if (ticks < 25 || !DiscHttpFixture.albumPendingClosed) return false;
                if (starts.size() != index) throw new AssertionError("A stale URL selected the replacement track");
                pending = server.submit(() -> relayRemote(server.overworld(), true));
                step = Step.PLAY;
            }
            case CHECK_IGNORED -> {
                if (ticks < 25) return false;
                if (starts.size() != index) throw new AssertionError("A stale or neighboring menu switched this jukebox");
                pending = server.submit(() -> relayFromViewer(server.overworld(), true));
                step = Step.PLAY;
            }
            case POWERED -> {
                if (!game.level.getBlockState(POS).getValue(AlbumJukeboxBlock.POWERED)
                        || starts.stream().anyMatch(game.getSoundManager()::isActive)) return false;
                var screen = (AlbumJukeboxScreen) game.screen;
                checkDisplay(game, screen, -1, 1, null);
                click(screen, "Next");
                step = Step.UNPOWER;
            }
            case UNPOWER -> {
                if (ticks < 25) return false;
                if (starts.size() != sequence.size()) throw new AssertionError("Powered jukebox restarted");
                if (!DiscHttpFixture.albumPlayingClosed) return false;
                pending = server.submit(() -> server.overworld().removeBlock(POS.east(), false));
                step = Step.RESUMED;
            }
            case RESUMED -> {
                if (starts.size() <= index) return false;
                if (starts.size() != index + 1 || !starts.get(index).getLocation().toString().equals(CAT)) {
                    throw new AssertionError("Removing redstone did not restart from the first slot: " + starts);
                }
                game.player.closeContainer();
                pending = server.submit(() -> {
                    var level = server.overworld();
                    for (var pos : List.of(POS, POS.north())) {
                        ((AlbumJukeboxBlockEntity) level.getBlockEntity(pos)).clearContent();
                        level.removeBlock(pos, false);
                    }
                    level.removeBlock(POS.east(), false);
                });
                step = Step.FINISH;
            }
            case FINISH -> { return true; }
        }
        ticks = 0;
        return false;
    }

    private static void prepare(ServerPlayer owner) {
        var level = owner.serverLevel();
        level.setBlockAndUpdate(POS, Etched.ALBUM_JUKEBOX.get().defaultBlockState());
        level.setBlockAndUpdate(POS.south().below(), Blocks.STONE.defaultBlockState());
        var box = (AlbumJukeboxBlockEntity) level.getBlockEntity(POS);
        var disc = TableWorldSmoke.multiTrackDisc(level, false);
        var header = Etched.ETCHED_MUSIC_DISC.get().getAlbum(disc).orElseThrow();
        EtchedMusicDiscItem.setMusic(disc, header, header.withUrl("etched_smoke:missing_sound"),
                header.withUrl(CAT).withTitle("First"), header.withUrl(THIRTEEN).withTitle("Second"));
        box.setItem(1, disc);
        box.setItem(2, TableWorldSmoke.barrel(level).getItem(TableWorldSmoke.Recording.MP3.slot).copy());
        box.setItem(6, Items.MUSIC_DISC_BLOCKS.getDefaultInstance());
        owner.teleportTo(level, POS.getX() + 0.5, POS.getY(), POS.getZ() + 1.5, 180, 0);
        owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private static void relayRemote(ServerLevel level, boolean valid) {
        var viewer = FakePlayerFactory.getMinecraft(level);
        var oldMenu = viewer.containerMenu;
        var box = (AlbumJukeboxBlockEntity) level.getBlockEntity(POS);
        viewer.setPos(POS.getCenter());
        try {
            viewer.containerMenu = new AlbumJukeboxMenu(73, viewer.getInventory(), box);
            var disc = box.getItem(2).copy();
            if (!valid) {
                var old = Etched.ETCHED_MUSIC_DISC.get().singleRemoteTrack(disc).orElseThrow();
                EtchedMusicDiscItem.setMusic(disc, old.withUrl(old.url() + "-old"));
            }
            var selection = LocalRecordPlayback.tracksInSlot(disc, level.registryAccess()).findFirst().orElseThrow();
            new SelectAlbumTrackPacket(73, 2, 0, selection.selectionId()).apply(viewer);
        } finally {
            viewer.containerMenu.removed(viewer);
            viewer.containerMenu = oldMenu;
        }
    }

    private static void relayFromViewer(ServerLevel level, boolean valid) {
        var viewer = FakePlayerFactory.getMinecraft(level);
        var oldMenu = viewer.containerMenu;
        var box = (AlbumJukeboxBlockEntity) level.getBlockEntity(POS);
        viewer.setPos(POS.getCenter());
        try {
            viewer.containerMenu = new AlbumJukeboxMenu(73, viewer.getInventory(), box);
            var target = ResourceLocation.parse(THIRTEEN);
            if (!valid) {
                new SelectAlbumTrackPacket(72, 1, 2, target).apply(viewer);
                new SelectAlbumTrackPacket(73, 1, 1, target).apply(viewer);
                // Same track at the same slot and index in another nearby album jukebox.
                var neighbor = POS.north();
                level.setBlockAndUpdate(neighbor, Etched.ALBUM_JUKEBOX.get().defaultBlockState());
                var otherBox = (AlbumJukeboxBlockEntity) level.getBlockEntity(neighbor);
                otherBox.setItem(1, box.getItem(1).copy());
                viewer.containerMenu.removed(viewer);
                viewer.containerMenu = new AlbumJukeboxMenu(73, viewer.getInventory(), otherBox);
            }
            new SelectAlbumTrackPacket(73, 1, 2, target).apply(viewer);
        } finally {
            viewer.containerMenu.removed(viewer);
            viewer.containerMenu = oldMenu;
        }
    }

    private static void click(AlbumJukeboxScreen screen, String action) {
        int x = screen.getGuiLeft() + (action.equals("Next") ? 142 : 34);
        int y = screen.getGuiTop() + 42;
        if (!screen.mouseClicked(x, y, 0)) throw new AssertionError("Button did not handle " + action);
        screen.mouseReleased(x, y, 0);
    }

    private static void checkDisplay(Minecraft game, AlbumJukeboxScreen screen, int activeSlot, int hoverSlot, String tooltipEnd) {
        var hover = screen.getMenu().getSlot(hoverSlot);
        class Probe extends GuiGraphics {
            int highlights;
            boolean tooltip;
            Probe() { super(game, game.renderBuffers().bufferSource()); }

            @Override
            public void fill(int x, int y, int right, int bottom, int color) {
                if (color == 0x3CF6FF00) {
                    if (activeSlot < 0) throw new AssertionError("Stopped jukebox has active highlight");
                    var slot = screen.getMenu().getSlot(activeSlot);
                    if (x != screen.getGuiLeft() + slot.x || y != screen.getGuiTop() + slot.y
                            || right != x + 16 || bottom != y + 16) throw new AssertionError("Misplaced playing highlight");
                    highlights++;
                }
                super.fill(x, y, right, bottom, color);
            }

            @Override
            public void renderTooltip(Font font, List<Component> lines, Optional<TooltipComponent> image, ItemStack stack, int x, int y) {
                var prefix = Component.translatable("screen.etched.album_jukebox.now_playing").getString();
                var playing = lines.stream().map(Component::getString).filter(line -> line.startsWith(prefix)).toList();
                if (tooltipEnd == null ? !playing.isEmpty() : playing.size() != 1 || !playing.getFirst().endsWith(tooltipEnd)) {
                    throw new AssertionError("Wrong track tooltip: " + lines);
                }
                tooltip = true;
                super.renderTooltip(font, lines, image, stack, x, y);
            }
        }
        var probe = new Probe();
        screen.render(probe, screen.getGuiLeft() + hover.x + 7, screen.getGuiTop() + hover.y + 7, 0);
        probe.flush();
        if (probe.highlights != (activeSlot < 0 ? 0 : 1) || !probe.tooltip) throw new AssertionError("Missing highlight or tooltip");
    }
}
