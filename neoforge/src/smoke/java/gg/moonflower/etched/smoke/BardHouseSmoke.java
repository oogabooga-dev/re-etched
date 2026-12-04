package gg.moonflower.etched.smoke;

import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;

final class BardHouseSmoke {
    static void run(ServerLevel level) {
        var pools = level.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        for (String village : List.of("plains", "desert", "savanna", "snowy", "taiga")) {
            int weight = village.equals("plains") || village.equals("desert") ? 2 : 4;
            String base = "village/" + village + "/";
            var house = ResourceLocation.fromNamespaceAndPath("etched", base + "houses/" + village + "_bard_house_1");
            var template = level.getStructureManager().get(house).orElseThrow();
            if (template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.NOTE_BLOCK).isEmpty()) {
                throw new AssertionError("Bard house is missing its workstation: " + house);
            }
            for (boolean zombie : List.of(false, true)) {
                var pool = pools.get(ResourceLocation.withDefaultNamespace(base + (zombie ? "zombie/houses" : "houses")));
                var entries = pool.getShuffledTemplates(level.random);
                var processor = zombie ? "zombie_" + village : (village.equals("plains") || village.equals("taiga") ? "mossify_10_percent" : "empty");
                var piece = entries.stream().distinct().filter(entry -> {
                    var json = StructurePoolElement.CODEC.encodeStart(ops, entry).getOrThrow().getAsJsonObject();
                    return json.has("location") && house.toString().equals(json.get("location").getAsString())
                            && ("minecraft:" + processor).equals(json.get("processors").getAsString());
                }).findFirst().orElseThrow(() -> new AssertionError("Missing house in " + pool + " with " + processor));
                if (entries.stream().filter(entry -> entry == piece).count() != weight) throw new AssertionError("Wrong house weight: " + house);
            }
        }
    }
}
