package gg.moonflower.etched.neoforge;

import com.google.common.collect.ImmutableSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.BasicItemListing;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Bard {
    private static final DeferredRegister<PoiType> SITES = DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, "etched");
    private static final DeferredRegister<VillagerProfession> PROFESSIONS = DeferredRegister.create(Registries.VILLAGER_PROFESSION, "etched");
    public static final DeferredHolder<PoiType, PoiType> SITE = SITES.register("bard", () ->
            new PoiType(ImmutableSet.copyOf(Blocks.NOTE_BLOCK.getStateDefinition().getPossibleStates()), 1, 1));
    public static final DeferredHolder<VillagerProfession, VillagerProfession> PROFESSION = PROFESSIONS.register("bard", () ->
            new VillagerProfession("etched:bard", site -> site.is(SITE.getKey()), site -> site.is(SITE.getKey()),
                    ImmutableSet.of(), ImmutableSet.of(), null));

    static void register(IEventBus bus) {
        SITES.register(bus);
        PROFESSIONS.register(bus);
        NeoForge.EVENT_BUS.addListener(Bard::trades);
        NeoForge.EVENT_BUS.addListener(BardHouses::addToVillages);
    }

    private static void trades(VillagerTradesEvent event) {
        if (event.getType() != PROFESSION.get()) return;
        offer(event, 1, Items.MUSIC_DISC_13, 8, 1, 4, 20, true);
        offer(event, 1, Items.MUSIC_DISC_11, 8, 1, 4, 20, true);
        offer(event, 1, Items.MUSIC_DISC_CAT, 8, 1, 4, 20, true);
        offer(event, 1, Items.MUSIC_DISC_OTHERSIDE, 8, 1, 4, 20, true);
        offer(event, 1, Items.NOTE_BLOCK, 1, 2, 16, 2, true);
        offer(event, 1, Etched.MUSIC_LABEL.get(), 4, 2, 16, 1, false);
        offer(event, 2, Etched.BLANK_MUSIC_DISC.get(), 28, 2, 12, 15, false);
        offer(event, 2, Etched.ETCHING_TABLE.get(), 32, 1, 8, 15, false);
        offer(event, 3, Blocks.CLAY, 6, 1, 16, 2, false);
        offer(event, 3, Blocks.HAY_BLOCK, 12, 1, 8, 2, false);
        offer(event, 3, Blocks.WHITE_WOOL, 8, 1, 32, 4, false);
        offer(event, 3, Blocks.BONE_BLOCK, 24, 1, 8, 4, false);
        offer(event, 3, Blocks.PACKED_ICE, 36, 1, 4, 8, false);
        offer(event, 3, Blocks.GOLD_BLOCK, 48, 1, 2, 10, false);
        offer(event, 3, Items.JUKEBOX, 26, 1, 4, 30, false);
        offer(event, 4, Etched.JUKEBOX_MINECART.get(), 28, 1, 4, 30, false);
        offer(event, 4, Etched.ALBUM_JUKEBOX.get(), 30, 1, 4, 30, false);
        offer(event, 5, Items.DIAMOND, 8, 1, 8, 40, true);
        offer(event, 5, Items.AMETHYST_SHARD, 1, 8, 10, 40, true);
        event.getRegistryAccess().registryOrThrow(Registries.ITEM).getTag(Tags.Items.MUSIC_DISCS)
                .ifPresent(discs -> discs.forEach(disc -> offer(event, 5, disc.value(), 10, 1, 4, 40, true)));
    }

    private static void offer(VillagerTradesEvent event, int tier, ItemLike item, int emeralds, int count,
            int uses, int experience, boolean buys) {
        var goods = new ItemStack(item, count);
        var payment = new ItemStack(Items.EMERALD, emeralds);
        event.getTrades().get(tier).add(new BasicItemListing(buys ? goods : payment, buys ? payment : goods,
                uses, experience, 0.05F));
    }
}
