package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.common.item.BoomboxItem;
import gg.moonflower.etched.mixin.client.GuiAccessor;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;

@EventBusSubscriber(modid = "etched_smoke", value = Dist.CLIENT)
public final class BoomboxPlaybackSmoke {
    private static final String CAT = "minecraft:music_disc.cat";
    private static final String THIRTEEN = "minecraft:music_disc.13";
    private static final String MP3 = "etched:record_stream";
    private static final List<String> expected = List.of(CAT, THIRTEEN, TableWorldSmoke.INTRO, TableWorldSmoke.OUTRO,
            TableWorldSmoke.INTRO, CAT, CAT, CAT, CAT, MP3, MP3, MP3, MP3, MP3,
            MP3, TableWorldSmoke.INTRO, TableWorldSmoke.OUTRO, MP3, MP3);
    // After the standalone-disc scenarios, the mixed cover plays MP3, Intro, Outro, then loops to MP3.
    private static final int MIXED_REPEAT = expected.size() - 2;
    private static final List<SoundInstance> starts = new CopyOnWriteArrayList<>();
    private enum Step { PREPARE, HAND, MOVED, OFF_HAND, ALBUM_LOOP, REPLACED, BAG, DROP, MOVING_DROP, PICKUP, PAUSED, RESUMED, REMOTE_PENDING, CANCELLED,
        FAILED, RETRY_PAUSED, FINITE, REMOTE_OFF_HAND, REMOTE_MOVED, MIXED_LOOP, MIXED_OFF_HAND, MIXED_BAG,
        MIXED_HAND, MIXED_PAUSED, MIXED_PENDING_PAUSE, MIXED_CANCELLED, MIXED_PENDING_REPLACE, REPLACEMENT }
    private static Step step = Step.PREPARE;
    private static CompletableFuture<Void> pending;
    private static volatile boolean observing;
    private static int ticks;
    // The following starts correspond to carrying, dropping, picking up, then resuming this disc.
    private static int carriedStart = 5;
    private static int dropId;
    private static UUID dropUuid;
    private static double movedX;

    @SubscribeEvent
    public static void onStreamingSource(PlayStreamingSourceEvent event) {
        var sound = event.getSound();
        if (observing && sound instanceof EntityBoundSoundInstance && sound.getSource() == SoundSource.RECORDS
                && event.getChannel().playing()) starts.add(sound);
    }

    static boolean tick(Minecraft game) {
        DiscHttpFixture.checkRequests();
        if (++ticks > 400) {
            var owner = game.player;
            var last = starts.isEmpty() ? null : starts.getLast();
            throw new AssertionError("Boombox playback timed out at " + step + " with " + starts
                    + ", main=" + owner.getMainHandItem() + ", off=" + owner.getOffhandItem()
                    + ", bag=" + owner.getInventory().getItem(30) + ", active=" + (last != null && game.getSoundManager().isActive(last))
                    + ", owner=" + owner.position() + ", sound=" + (last == null ? null : new Vec3(last.getX(), last.getY(), last.getZ())));
        }
        if (pending != null) {
            if (!pending.isDone()) return false;
            pending.join();
            pending = null;
        }
        var observed = starts.stream().map(sound -> sound.getLocation().toString()).toList();
        if (observed.size() > expected.size() || !observed.equals(expected.subList(0, observed.size()))) {
            throw new AssertionError("Wrong boombox tracks at " + step + ": " + observed);
        }
        switch (step) {
            case PREPARE -> {
                observing = true;
                mutate(game, owner -> {
                    var inv = owner.getInventory();
                    inv.clearContent();
                    owner.setItemInHand(InteractionHand.MAIN_HAND, box(Items.MUSIC_DISC_CAT.getDefaultInstance()));
                    owner.setItemInHand(InteractionHand.OFF_HAND, box(Items.MUSIC_DISC_13.getDefaultInstance()));
                    inv.setItem(12, box(Items.MUSIC_DISC_13.getDefaultInstance()));
                    var cover = Etched.ALBUM_COVER.toStack();
                    AlbumCoverItem.setRecords(cover, List.of(TableWorldSmoke.multiTrackDisc(owner.serverLevel(), false)));
                    inv.setItem(22, box(cover));
                });
                step = Step.HAND;
            }
            case HAND -> {
                if (!at(game, 0, game.player)) return false;
                BoomboxPoseSmoke.check(game, InteractionHand.MAIN_HAND);
                movePlayer(game);
                step = Step.MOVED;
            }
            case MOVED -> {
                if (Math.abs(game.player.getX() - movedX) > 0.01 || !at(game, 0, game.player)) return false;
                mutate(game, BoomboxPlaybackSmoke::toggleMain);
                step = Step.OFF_HAND;
            }
            case OFF_HAND -> {
                if (!at(game, 1, game.player)) return false;
                BoomboxPoseSmoke.check(game, InteractionHand.OFF_HAND);
                mutate(game, owner -> owner.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY));
                step = Step.ALBUM_LOOP;
            }
            case ALBUM_LOOP -> {
                if (observed.size() < 5) return false;
                mutate(game, owner -> {
                    var inv = owner.getInventory();
                    inv.setItem(12, ItemStack.EMPTY);
                    var box = inv.removeItemNoUpdate(22);
                    BoomboxItem.setRecord(box, Items.MUSIC_DISC_CAT.getDefaultInstance());
                    owner.setItemInHand(InteractionHand.MAIN_HAND, box);
                });
                step = Step.REPLACED;
            }
            case REPLACED -> {
                if (!at(game, carriedStart, game.player)) return false;
                mutate(game, owner -> {
                    var inv = owner.getInventory();
                    inv.setItem(30, inv.removeItemNoUpdate(inv.selected));
                });
                step = Step.BAG;
            }
            case BAG -> {
                if (!game.player.getMainHandItem().isEmpty() || ticks < 25 || !at(game, carriedStart, game.player)) return false;
                BoomboxPoseSmoke.check(game, null);
                mutate(game, owner -> {
                    var item = owner.drop(owner.getInventory().removeItemNoUpdate(30), false);
                    if (item == null) throw new AssertionError("Drop failed");
                    item.setNeverPickUp();
                    item.setNoGravity(true);
                    item.setDeltaMovement(Vec3.ZERO);
                    item.teleportTo(owner.getX() + 2, owner.getY() + 1, owner.getZ());
                    dropId = item.getId();
                    dropUuid = item.getUUID();
                });
                step = Step.DROP;
            }
            case DROP -> {
                var item = game.level.getEntity(dropId);
                if (!at(game, carriedStart + 1, item) || game.getSoundManager().isActive(starts.get(carriedStart))) return false;
                mutate(game, owner -> {
                    var dropped = dropped(owner);
                    movedX = dropped.getX() + 3;
                    dropped.teleportTo(movedX, dropped.getY(), dropped.getZ());
                });
                step = Step.MOVING_DROP;
            }
            case MOVING_DROP -> {
                var item = game.level.getEntity(dropId);
                if (item == null || Math.abs(item.getX() - movedX) > 0.02 || !at(game, carriedStart + 1, item)) return false;
                mutate(game, owner -> {
                    var dropped = dropped(owner);
                    dropped.setNoPickUpDelay();
                    dropped.playerTouch(owner);
                    if (!dropped.isRemoved()) throw new AssertionError("Pickup failed");
                });
                step = Step.PICKUP;
            }
            case PICKUP -> {
                if (!at(game, carriedStart + 2, game.player) || game.level.getEntity(dropId) != null || game.getSoundManager().isActive(starts.get(carriedStart + 1))) return false;
                mutate(game, owner -> {
                    var inv = owner.getInventory();
                    var record = carriedStart == 5 ? Items.MUSIC_DISC_CAT.getDefaultInstance() : remoteDisc(owner);
                    int slot = inv.findSlotMatchingItem(box(record));
                    if (slot < 0) throw new AssertionError("Picked-up boombox missing");
                    owner.setItemInHand(InteractionHand.MAIN_HAND, inv.removeItemNoUpdate(slot));
                    toggleMain(owner);
                });
                step = Step.PAUSED;
            }
            case PAUSED -> {
                if (!BoomboxItem.isPaused(game.player.getMainHandItem()) || ticks < 30
                        || starts.stream().anyMatch(game.getSoundManager()::isActive)) return false;
                BoomboxPoseSmoke.check(game, null);
                mutate(game, BoomboxPlaybackSmoke::toggleMain);
                step = Step.RESUMED;
            }
            case RESUMED -> {
                if (!at(game, carriedStart + 3, game.player)) return false;
                if (carriedStart == 5) {
                    mutate(game, owner -> owner.setItemInHand(InteractionHand.MAIN_HAND, box(remoteDisc(owner))));
                    step = Step.REMOTE_PENDING;
                    break;
                }
                mutate(game, owner -> {
                    var cover = Etched.ALBUM_COVER.toStack();
                    AlbumCoverItem.setRecords(cover, List.of(remoteDisc(owner), TableWorldSmoke.multiTrackDisc(owner.serverLevel(), false)));
                    BoomboxItem.setRecord(owner.getMainHandItem(), cover);
                });
                step = Step.MIXED_LOOP;
            }
            case MIXED_LOOP -> {
                if (!at(game, MIXED_REPEAT, game.player)) return false;
                mutate(game, owner -> {
                    var inv = owner.getInventory();
                    owner.setItemInHand(InteractionHand.OFF_HAND, inv.removeItemNoUpdate(inv.selected));
                });
                step = Step.MIXED_OFF_HAND;
            }
            case MIXED_OFF_HAND -> {
                if (!game.player.getMainHandItem().isEmpty() || !at(game, MIXED_REPEAT, game.player)) return false;
                mutate(game, owner -> {
                    owner.getInventory().setItem(30, owner.getOffhandItem());
                    owner.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                });
                step = Step.MIXED_BAG;
            }
            case MIXED_BAG -> {
                if (!game.player.getOffhandItem().isEmpty() || ticks < 25 || !at(game, MIXED_REPEAT, game.player)) return false;
                mutate(game, owner -> owner.setItemInHand(InteractionHand.MAIN_HAND, owner.getInventory().removeItemNoUpdate(30)));
                step = Step.MIXED_HAND;
            }
            case MIXED_HAND -> {
                if (game.player.getMainHandItem().isEmpty() || !at(game, MIXED_REPEAT, game.player)) return false;
                mutate(game, BoomboxPlaybackSmoke::toggleMain);
                step = Step.MIXED_PAUSED;
            }
            case MIXED_PAUSED -> {
                if (!DiscHttpFixture.mixedBoxPlayingClosed || !BoomboxItem.isPaused(game.player.getMainHandItem())
                        || game.getSoundManager().isActive(starts.get(MIXED_REPEAT))) return false;
                mutate(game, BoomboxPlaybackSmoke::toggleMain);
                step = Step.MIXED_PENDING_PAUSE;
            }
            case MIXED_PENDING_PAUSE -> {
                if (!DiscHttpFixture.mixedBoxPendingPause) return false;
                mutate(game, BoomboxPlaybackSmoke::toggleMain);
                step = Step.MIXED_CANCELLED;
            }
            case MIXED_CANCELLED -> {
                if (!DiscHttpFixture.mixedBoxPauseClosed || !BoomboxItem.isPaused(game.player.getMainHandItem())) return false;
                mutate(game, BoomboxPlaybackSmoke::toggleMain);
                step = Step.MIXED_PENDING_REPLACE;
            }
            case MIXED_PENDING_REPLACE -> {
                if (!DiscHttpFixture.mixedBoxPendingReplace) return false;
                mutate(game, owner -> BoomboxItem.setRecord(owner.getMainHandItem(), remoteDisc(owner)));
                step = Step.REPLACEMENT;
            }
            case REPLACEMENT -> {
                if (!DiscHttpFixture.mixedBoxReplaceClosed || !at(game, MIXED_REPEAT + 1, game.player)) return false;
                observing = false;
                game.level.disconnect();
                game.disconnect();
                if (game.level != null || starts.stream().anyMatch(game.getSoundManager()::isActive)) {
                    throw new AssertionError("Boombox sound survived leaving world");
                }
                return true;
            }
            case REMOTE_PENDING -> {
                if (!DiscHttpFixture.boomboxPending) return false;
                mutate(game, BoomboxPlaybackSmoke::toggleMain);
                step = Step.CANCELLED;
            }
            case CANCELLED -> {
                if (!DiscHttpFixture.boomboxPendingClosed || !BoomboxItem.isPaused(game.player.getMainHandItem())) return false;
                mutate(game, BoomboxPlaybackSmoke::toggleMain);
                step = Step.FAILED;
            }
            case FAILED -> {
                var record = BoomboxItem.getRecord(game.player.getMainHandItem());
                var track = Etched.ETCHED_MUSIC_DISC.get().singleRemoteTrack(record).orElseThrow();
                var error = Component.translatable("record.etched.downloadFail", track.getDisplayName());
                if (ticks < 25 || !error.equals(((GuiAccessor) game.gui).getOverlayMessageString())) return false;
                if (starts.size() != 9) throw new AssertionError("A failed or cancelled MP3 started playing");
                mutate(game, BoomboxPlaybackSmoke::toggleMain);
                step = Step.RETRY_PAUSED;
            }
            case RETRY_PAUSED -> {
                if (!BoomboxItem.isPaused(game.player.getMainHandItem())) return false;
                mutate(game, BoomboxPlaybackSmoke::toggleMain);
                step = Step.FINITE;
            }
            case FINITE -> {
                // Both starts are from the same boombox: only normal end-of-track may reopen the URL.
                if (!at(game, 10, game.player)) return false;
                carriedStart = 10;
                mutate(game, owner -> {
                    var inv = owner.getInventory();
                    owner.setItemInHand(InteractionHand.OFF_HAND, inv.removeItemNoUpdate(inv.selected));
                });
                step = Step.REMOTE_OFF_HAND;
            }
            case REMOTE_OFF_HAND -> {
                if (!game.player.getMainHandItem().isEmpty() || !at(game, carriedStart, game.player)) return false;
                BoomboxPoseSmoke.check(game, InteractionHand.OFF_HAND);
                movePlayer(game);
                step = Step.REMOTE_MOVED;
            }
            case REMOTE_MOVED -> {
                if (Math.abs(game.player.getX() - movedX) > 0.01 || !at(game, carriedStart, game.player)) return false;
                mutate(game, owner -> {
                    owner.getInventory().setItem(30, owner.getOffhandItem());
                    owner.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                });
                step = Step.BAG;
            }
        }
        ticks = 0;
        return false;
    }

    private static ItemStack remoteDisc(ServerPlayer owner) {
        return TableWorldSmoke.barrel(owner.serverLevel()).getItem(TableWorldSmoke.Recording.MP3.slot).copy();
    }

    private static void movePlayer(Minecraft game) {
        mutate(game, owner -> {
            var pos = owner.blockPosition().east(3);
            owner.serverLevel().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            movedX = pos.getX() + 0.5;
            owner.teleportTo(owner.serverLevel(), movedX, pos.getY(), pos.getZ() + 0.5, 0, 0);
        });
    }

    private static boolean at(Minecraft game, int index, Entity entity) {
        if (entity == null || starts.size() <= index) return false;
        var sound = starts.get(index);
        return game.getSoundManager().isActive(sound)
                && entity.distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) < 0.001;
    }

    private static void mutate(Minecraft game, Consumer<ServerPlayer> action) {
        var server = game.getSingleplayerServer();
        var id = game.player.getUUID();
        pending = server.submit(() -> {
            var owner = server.getPlayerList().getPlayer(id);
            action.accept(owner);
            owner.inventoryMenu.broadcastChanges();
        });
    }

    private static ItemStack box(ItemStack record) {
        var box = Etched.BOOMBOX.toStack();
        BoomboxItem.setRecord(box, record);
        return box;
    }

    private static void toggleMain(ServerPlayer owner) {
        owner.setShiftKeyDown(true);
        try {
            owner.getMainHandItem().use(owner.level(), owner, InteractionHand.MAIN_HAND);
        } finally {
            owner.setShiftKeyDown(false);
        }
    }

    private static ItemEntity dropped(ServerPlayer owner) {
        return (ItemEntity)owner.serverLevel().getEntity(dropUuid);
    }
}
