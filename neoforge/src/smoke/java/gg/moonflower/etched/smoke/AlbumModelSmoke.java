package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.neoforge.Etched;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class AlbumModelSmoke {
    private static final String PACK = "file/etched-cover-smoke";
    private static final String VANILLA = "etched:item/vanilla_album_cover";
    private static final String DEFAULT = "etched:item/default_album_cover";
    private enum Phase { BASE, PACK_ENABLED, PACK_REMOVED }
    private static Phase phase = Phase.BASE;
    private static CompletableFuture<Void> reload;
    private static final ItemStack COVER = Etched.ALBUM_COVER.toStack();

    static boolean checkPackReloads(Minecraft client) {
        if (reload != null) {
            if (!reload.isDone()) return false;
            reload.join();
        }
        var packs = client.getResourcePackRepository();
        boolean enabled = phase == Phase.PACK_ENABLED;
        if (packs.getSelectedIds().contains(PACK) != enabled) throw new AssertionError("Unexpected active packs: " + packs.getSelectedIds());

        // The first stored disc differs from the artwork, which survives emptying the cover.
        AlbumCoverItem.setRecords(COVER, List.of(Items.MUSIC_DISC_13.getDefaultInstance()));
        check(client, Items.MUSIC_DISC_CAT.getDefaultInstance(), enabled ? "minecraft:item/emerald" : VANILLA);
        COVER.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(1));
        DiscModelSmoke.checkLayers(client, COVER, Map.of(0, enabled ? "minecraft:item/paper" : VANILLA));
        COVER.remove(DataComponents.CUSTOM_MODEL_DATA);
        AlbumCoverItem.setRecords(COVER, List.of());
        check(client, InstalledJarSmoke.SAMPLE_DISC.toStack(), enabled ? "minecraft:item/diamond" : DEFAULT);
        check(client, Items.MUSIC_DISC_13.getDefaultInstance(), VANILLA);
        check(client, Items.MUSIC_DISC_CREATOR.getDefaultInstance(), DEFAULT);
        check(client, ItemStack.EMPTY, DEFAULT);

        if (phase == Phase.PACK_REMOVED) return true;
        if (enabled) {
            if (!packs.removePack(PACK)) throw new AssertionError("Could not disable " + PACK);
            phase = Phase.PACK_REMOVED;
        } else {
            if (!packs.addPack(PACK)) throw new AssertionError("Could not enable " + PACK);
            phase = Phase.PACK_ENABLED;
        }
        reload = client.reloadResourcePacks();
        return false;
    }

    private static void check(Minecraft client, ItemStack artwork, String sprite) {
        AlbumCoverItem.setCover(COVER, artwork);
        DiscModelSmoke.checkLayers(client, COVER, Map.of(0, sprite));
    }
}
