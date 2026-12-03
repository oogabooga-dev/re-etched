package gg.moonflower.etched.smoke;

import gg.moonflower.etched.api.record.TrackData;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem.LabelPattern;
import gg.moonflower.etched.neoforge.Etched;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.network.connection.ConnectionType;

final class DiscWorldSmoke {
    private static final BlockPos BARREL = new BlockPos(0, 100, 0);
    private static final TrackData ALBUM = track("https://example.invalid/album", "Сборник");
    private static final TrackData FIRST = track("minecraft:music_disc.13", "Первая");
    private static final TrackData SECOND = track("https://example.invalid/track.ogg", "Вторая");

    private static TrackData track(String url, String title) {
        return new TrackData(url, "Artist", Component.literal(title).withStyle(ChatFormatting.ITALIC));
    }

    static void run(ServerLevel level, boolean reopen) {
        check(BuiltInRegistries.ITEM.getKey(Etched.BLANK_MUSIC_DISC.get()).toString().equals("etched:blank_music_disc"), "blank ID");
        check(BuiltInRegistries.ITEM.getKey(Etched.ETCHED_MUSIC_DISC.get()).toString().equals("etched:etched_music_disc"), "recorded ID");
        var recipe = ResourceLocation.fromNamespaceAndPath("etched", "blank_music_disc");
        check(level.getRecipeManager().byKey(recipe).isPresent(), "blank smelting recipe");
        check(level.getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath("etched", "recipes/misc/blank_music_disc")) != null,
                "recipe unlock advancement");
        level.getChunkAt(BARREL);
        if (!reopen) {
            level.setBlockAndUpdate(BARREL, Blocks.BARREL.defaultBlockState());
        }
        check(level.getBlockEntity(BARREL) instanceof BarrelBlockEntity, "persisted barrel");
        BarrelBlockEntity barrel = (BarrelBlockEntity) level.getBlockEntity(BARREL);
        LabelWorldSmoke.run(level, barrel, reopen);
        if (!reopen) {
            ItemStack blank = Etched.BLANK_MUSIC_DISC.toStack(12);
            check(blank.getMaxStackSize() == 64 && blank.is(ItemTags.DYEABLE), "stackable dyeable blank");
            ItemStack dyed = DyedItemColor.applyDyes(blank, List.of((DyeItem) Items.RED_DYE));
            check(dyed.has(DataComponents.DYED_COLOR), "vanilla dye");
            barrel.setItem(0, blank);
            barrel.setItem(1, dyed);
            ItemStack single = Etched.ETCHED_MUSIC_DISC.toStack();
            EtchedMusicDiscItem.setMusic(single, SECOND);
            barrel.setItem(2, single);
            ItemStack album = single.copy();
            EtchedMusicDiscItem.setMusic(album, ALBUM, FIRST, TrackData.EMPTY, SECOND);
            EtchedMusicDiscItem.setColor(album, 0x123456, 0xABCDEF, 0xC0FFEE);
            EtchedMusicDiscItem.setPattern(album, LabelPattern.EYE);
            barrel.setItem(3, album);
            ItemStack cleared = album.copy();
            EtchedMusicDiscItem.setMusic(cleared);
            EtchedMusicDiscItem.setPattern(cleared, null);
            barrel.setItem(4, cleared);
            ItemStack untitled = Etched.ETCHED_MUSIC_DISC.toStack();
            EtchedMusicDiscItem.setMusic(untitled, new TrackData("custom_sound", null, null));
            barrel.setItem(5, untitled);
            barrel.setChanged();
        }
        var disc = Etched.ETCHED_MUSIC_DISC.get();
        var blank = Etched.BLANK_MUSIC_DISC.get();
        ItemStack single = barrel.getItem(2), album = barrel.getItem(3), cleared = barrel.getItem(4);
        check(barrel.getItem(0).is(blank) && barrel.getItem(0).getCount() == 12 && blank.getColor(barrel.getItem(0)) == 0x515151, "blank");
        check(barrel.getItem(1).is(blank) && blank.getColor(barrel.getItem(1)) == (((DyeItem) Items.RED_DYE).getDyeColor().getTextureDiffuseColor() & 0xFFFFFF),
                "dyed blank");
        check(single.is(disc) && single.getMaxStackSize() == 1 && single.is(Tags.Items.MUSIC_DISCS), "recorded disc");
        check(disc.getAlbum(single).orElseThrow().equals(SECOND) && Arrays.equals(disc.getMusic(single).orElseThrow(), new TrackData[]{SECOND}), "single");
        check(disc.getAlbum(album).orElseThrow().equals(ALBUM) && disc.getTrackCount(album) == 2, "album header");
        check(Arrays.equals(disc.getMusic(album).orElseThrow(), new TrackData[]{FIRST, SECOND}), "track order");
        check(EtchedMusicDiscItem.getPattern(album) == LabelPattern.EYE && EtchedMusicDiscItem.getDiscColor(album) == 0x123456
                && EtchedMusicDiscItem.getLabelPrimaryColor(album) == 0xABCDEF && EtchedMusicDiscItem.getLabelSecondaryColor(album) == 0xC0FFEE, "appearance");
        check(cleared.is(disc) && disc.getAlbum(cleared).isEmpty() && disc.getMusic(cleared).isEmpty()
                && EtchedMusicDiscItem.getPattern(cleared) == LabelPattern.FLAT && EtchedMusicDiscItem.getDiscColor(cleared) == 0x123456, "cleared disc");
        TrackData untitled = disc.getAlbum(barrel.getItem(5)).orElseThrow();
        check(untitled.url().equals("custom_sound") && untitled.artist().equals("Unknown")
                && untitled.title().equals(Component.literal("Custom Music")), "default metadata");
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess(), ConnectionType.NEOFORGE);
        try {
            ItemStack.STREAM_CODEC.encode(buf, album);
            check(ItemStack.matches(album, ItemStack.STREAM_CODEC.decode(buf)) && !buf.isReadable(), "inventory network codec");
        } finally {
            buf.release();
        }
        DiscCloningSmoke.run(level, barrel, reopen);
        AlbumCoverSmoke.run(level, barrel, reopen);
        GrindstoneSmoke.run(level, barrel, reopen);
        BoomboxWorldSmoke.run(level, barrel, reopen);
    }

    private static void check(boolean valid, String detail) {
        if (!valid) throw new AssertionError("Disc smoke: " + detail);
    }
}
