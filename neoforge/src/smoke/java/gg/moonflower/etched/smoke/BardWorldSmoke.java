package gg.moonflower.etched.smoke;

import gg.moonflower.etched.neoforge.Bard;
import gg.moonflower.etched.neoforge.Etched;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.Tags;

final class BardWorldSmoke {
    static void run(ServerLevel level) {
        var profession = Bard.PROFESSION.get();
        var note = Blocks.NOTE_BLOCK.defaultBlockState();
        for (var state : note.getBlock().getStateDefinition().getPossibleStates()) {
            var poi = PoiTypes.forState(state).orElseThrow();
            if (!poi.is(PoiTypeTags.ACQUIRABLE_JOB_SITE) || !profession.acquirableJobSite().test(poi)
                    || !profession.heldJobSite().test(poi)) throw new AssertionError("Bard cannot claim this note block");
        }
        var pos = new BlockPos(25, 100, 8);
        level.setBlockAndUpdate(pos, note);
        if (!level.getPoiManager().getType(pos).orElseThrow().is(Bard.SITE.getKey())) throw new AssertionError("Missing world POI");
        var villager = EntityType.VILLAGER.create(level);
        villager.setVillagerData(villager.getVillagerData().setProfession(profession));
        villager.refreshBrain(level);
        var trades = VillagerTrades.TRADES.get(profession);
        var discs = level.registryAccess().registryOrThrow(Registries.ITEM).getTagOrEmpty(Tags.Items.MUSIC_DISCS);
        int discCount = 0;
        for (var ignored : discs) discCount++;
        if (trades == null || trades.get(1).length != 6 || trades.get(2).length != 2 || trades.get(3).length != 7
                || trades.get(4).length != 2 || trades.get(5).length != discCount + 2) throw new AssertionError("Bard trade tiers");
        var cart = Arrays.stream(trades.get(4)).map(entry -> entry.getOffer(villager, level.random))
                .filter(offer -> offer.getResult().is(Etched.JUKEBOX_MINECART.get())).findFirst().orElseThrow();
        if (!cart.getBaseCostA().is(Items.EMERALD) || cart.getBaseCostA().getCount() != 28
                || cart.getMaxUses() != 4 || cart.getXp() != 30) throw new AssertionError("Bard minecart price");
        var disc = Arrays.stream(trades.get(5)).map(entry -> entry.getOffer(villager, level.random))
                .filter(offer -> offer.getBaseCostA().is(Etched.ETCHED_MUSIC_DISC.get())).findFirst().orElseThrow();
        if (!disc.getResult().is(Items.EMERALD) || disc.getResult().getCount() != 10) throw new AssertionError("Master disc trade");
    }
}
