package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.item.ComplexMusicLabelItem;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem.LabelPattern;
import gg.moonflower.etched.neoforge.Etched;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

final class TableWorldSmoke {
    static final BlockPos TABLE = new BlockPos(2, 100, 0);
    private static final BlockPos BARREL = new BlockPos(0, 100, 0);

    static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }

    static void craftAndPlace(ServerLevel level, boolean reopen) {
        if (!reopen) {
            level.setBlockAndUpdate(BARREL.below(3), Blocks.BARREL.defaultBlockState());
            ItemStack plank = Items.OAK_PLANKS.getDefaultInstance();
            CraftingInput input = CraftingInput.of(3, 2, List.of(ItemStack.EMPTY, Items.DIAMOND.getDefaultInstance(),
                    Items.IRON_INGOT.getDefaultInstance(), plank, plank, plank));
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
            ItemStack table = recipe.value().assemble(input, level.registryAccess());
            check(table.is(Etched.ETCHING_TABLE_ITEM.get()), "crafting table recipe");
            level.setBlockAndUpdate(TABLE.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(TABLE, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(TABLE.south().below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(TABLE.south(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(TABLE.south().above(), Blocks.AIR.defaultBlockState());
            var player = FakePlayerFactory.getMinecraft(level);
            var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, table, hit(TABLE.below()));
            check(Etched.ETCHING_TABLE_ITEM.get().place(context).consumesAction(), "place crafted table");
        }
        check(level.getBlockState(TABLE).is(Etched.ETCHING_TABLE.get()), "placed table");
    }

    static void preparePlayer(PlayerEvent.PlayerLoggedInEvent event) {
        if (!Boolean.getBoolean("etched.smoke.tableClient") || !(event.getEntity() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        var barrel = barrel(level);
        player.teleportTo(level, 2.5, 100, 1.5, 180, 30);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.getInventory().setItem(1, barrel.getItem(1).copyWithCount(1));
        player.getInventory().setItem(2, barrel.getItem(7).copyWithCount(1));
        player.getInventory().setItem(4, barrel.getItem(GrindstoneSmoke.TOP_RESULT).copy());
        player.getInventory().setItem(5, barrel.getItem(BoomboxWorldSmoke.BARREL_SLOT).copy());
    }

    enum Recording {
        LOCAL(8, ""), MP3(19, DiscHttpFixture.MP3_PATH), VORBIS(21, DiscHttpFixture.VORBIS_PATH),
        WAV(23, DiscHttpFixture.WAV_PATH), BANDCAMP(25, DiscHttpFixture.BANDCAMP_PATH), BANDCAMP_ALBUM(0, DiscHttpFixture.ALBUM_PATH),
        SOUNDCLOUD(2, SoundCloudRadioFixture.SINGLE_URL), SOUNDCLOUD_SET(4, SoundCloudRadioFixture.SET_URL);

        final int slot;
        final String path;

        Recording(int slot, String path) {
            this.slot = slot;
            this.path = path;
        }

        BarrelBlockEntity storage(ServerLevel level) {
            return slot < 8 ? (BarrelBlockEntity) level.getBlockEntity(BARREL.below(3)) : barrel(level);
        }

        String url() {
            if (this == SOUNDCLOUD || this == SOUNDCLOUD_SET) return path;
            return (this == BANDCAMP || this == BANDCAMP_ALBUM ? DiscHttpFixture.bandcampBase : DiscHttpFixture.base) + path;
        }
    }

    static void storeResult(ServerPlayer player, Recording recording) {
        check(player.containerMenu.getSlot(0).getItem().isEmpty() && player.containerMenu.getSlot(1).getItem().isEmpty()
                && player.containerMenu.getSlot(2).getItem().isEmpty(), "inputs consumed and output cleared");
        var barrel = recording.storage(player.serverLevel());
        var inv = player.getInventory();
        int slot = 0;
        while (slot < inv.items.size() && !inv.getItem(slot).is(Etched.ETCHED_MUSIC_DISC.get())) slot++;
        check(slot < inv.items.size(), "disc in server inventory");
        var result = inv.removeItemNoUpdate(slot);
        barrel.setItem(recording.slot, result);
        if (recording != Recording.LOCAL) {
            var url = recording.url();
            check(Etched.ETCHED_MUSIC_DISC.get().getAlbum(result).orElseThrow().url().equals(url), "saved URL");
            var reference = Items.PAPER.getDefaultInstance();
            reference.set(DataComponents.CUSTOM_NAME, Component.literal(url));
            barrel.setItem(recording.slot + 1, reference);
            checkRemoteDisc(player.serverLevel(), recording);
        }
        barrel.setChanged();
        checkSavedRecording(player.serverLevel());
    }

    static void checkSavedRecording(ServerLevel level) {
        craftAndPlace(level, true);
        var barrel = barrel(level);
        ItemStack result = barrel.getItem(8), label = barrel.getItem(7);
        check(result.is(Etched.ETCHED_MUSIC_DISC.get()) && result.getCount() == 1, "recorded disc");
        var disc = Etched.ETCHED_MUSIC_DISC.get();
        var track = disc.getAlbum(result).orElseThrow();
        check(disc.getTrackCount(result) == 1 && track.url().equals("minecraft:music_disc.13")
                && track.artist().equals("Автор A") && track.title().getString().equals("Название A"), "recording and inscription");
        check(EtchedMusicDiscItem.getPattern(result) == LabelPattern.EYE
                && EtchedMusicDiscItem.getDiscColor(result) == Etched.BLANK_MUSIC_DISC.get().getColor(barrel.getItem(1))
                && EtchedMusicDiscItem.getLabelPrimaryColor(result) == ComplexMusicLabelItem.getPrimaryColor(label)
                && EtchedMusicDiscItem.getLabelSecondaryColor(result) == ComplexMusicLabelItem.getSecondaryColor(label), "disc appearance");
    }

    static void checkRemoteDisc(ServerLevel level, Recording recording) {
        var barrel = recording.storage(level);
        var reference = barrel.getItem(recording.slot + 1).get(DataComponents.CUSTOM_NAME);
        var disc = barrel.getItem(recording.slot);
        if (recording == Recording.BANDCAMP_ALBUM || recording == Recording.SOUNDCLOUD_SET) {
            var tooltip = new java.util.ArrayList<net.minecraft.network.chat.Component>();
            disc.getItem().appendHoverText(disc, net.minecraft.world.item.Item.TooltipContext.of(level), tooltip,
                    net.minecraft.world.item.TooltipFlag.Default.NORMAL);
            var brand = recording == Recording.SOUNDCLOUD_SET ? "sound_source.etched.sound_cloud" : "sound_source.etched.bandcamp";
            var album = net.minecraft.network.chat.Component.translatable("item.etched.etched_music_disc.album");
            check(tooltip.size() == 2 && tooltip.get(1).getString().equals("  " +
                    net.minecraft.network.chat.Component.translatable(brand).getString() + " " + album.getString()), "provider and album tooltip");
        }
        if (recording == Recording.SOUNDCLOUD_SET) {
            var entries = disc.get(Etched.RECORDING.get()).entries();
            check(reference.getString().equals(recording.path)
                    && entries.stream().map(t -> t.url()).toList().equals(List.of(recording.path,
                            SoundCloudRadioFixture.SINGLE_URL, SoundCloudRadioFixture.GUEST_URL))
                    && entries.stream().map(t -> t.artist()).toList().equals(List.of("Solo", "Solo", "Guest"))
                    && entries.stream().map(t -> t.title().getString()).toList().equals(List.of("Pair", "Needle", "Encore")),
                    "restored SoundCloud set pages and credits");
            return;
        }
        if (recording == Recording.BANDCAMP_ALBUM) {
            var entries = disc.get(Etched.RECORDING.get()).entries();
            String url = reference.getString();
            var page = java.net.URI.create(url);
            check(entries.size() == 3 && url.endsWith(recording.path)
                    && entries.stream().map(t -> t.url()).toList().equals(List.of(url,
                            page.resolve("/track/first").toString(), page.resolve("/track/second").toString()))
                    && entries.stream().map(t -> t.artist()).toList().equals(List.of("A", "A", "B"))
                    && entries.stream().map(t -> t.title().getString()).toList().equals(List.of("Pair", "First", "Second")),
                    "restored album header, track pages, artists and order");
            return;
        }
        var track = Etched.ETCHED_MUSIC_DISC.get().singleRemoteTrack(disc).orElseThrow();
        check(reference != null && reference.getString().equals(track.url()) && track.url().endsWith(recording.path)
                && track.artist().equals(switch (recording) { case BANDCAMP -> "A & B"; case SOUNDCLOUD -> "Solo"; default -> "Автор A"; })
                && track.title().getString().equals(switch (recording) { case BANDCAMP -> "Needle & Thread"; case SOUNDCLOUD -> "Needle"; default -> "Название A"; }),
                "restored " + recording + " recording");
    }

    static final int EJECTED_MULTI_DISC_SLOT = 17;
    static final String INTRO = "etched_smoke:album_intro";
    static final String OUTRO = "etched_smoke:album_outro";

    static ItemStack multiTrackDisc(ServerLevel level, boolean ejectDuringPlayback) {
        var stack = barrel(level).getItem(8).copy();
        var header = Etched.ETCHED_MUSIC_DISC.get().getAlbum(stack).orElseThrow().withTitle("Album heading");
        var first = header.withUrl(INTRO).withTitle("First track");
        var last = header.withUrl(OUTRO).withTitle("Last track");
        if (ejectDuringPlayback) {
            EtchedMusicDiscItem.setMusic(stack, header, first, header.withUrl("minecraft:music_disc.cat").withTitle("Middle track"), last);
        } else {
            EtchedMusicDiscItem.setMusic(stack, header, first, last);
        }
        return stack;
    }

    static void checkSavedMultiTrackDisc(ServerLevel level) {
        check(ItemStack.matches(multiTrackDisc(level, true), barrel(level).getItem(EJECTED_MULTI_DISC_SLOT)),
                "ejected multi-track disc and its unplayed final track after world reopen");
    }

    static BarrelBlockEntity barrel(ServerLevel level) {
        level.getChunkAt(BARREL);
        return (BarrelBlockEntity) level.getBlockEntity(BARREL);
    }

    private static void check(boolean value, String detail) {
        if (!value) throw new AssertionError("Etching table: " + detail);
    }
}
