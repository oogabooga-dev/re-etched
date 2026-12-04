package gg.moonflower.etched.neoforge;

import gg.moonflower.etched.mixin.StructurePoolAccessor;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.ProcessorLists;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

final class BardHouses {
    private static final ResourceKey<StructureProcessorList> EMPTY = ResourceKey.create(Registries.PROCESSOR_LIST,
            ResourceLocation.withDefaultNamespace("empty"));

    static void addToVillages(ServerAboutToStartEvent event) {
        var access = event.getServer().registryAccess();
        add(access, "plains", 2, ProcessorLists.MOSSIFY_10_PERCENT, ProcessorLists.ZOMBIE_PLAINS);
        add(access, "desert", 2, EMPTY, ProcessorLists.ZOMBIE_DESERT);
        add(access, "savanna", 4, EMPTY, ProcessorLists.ZOMBIE_SAVANNA);
        add(access, "snowy", 4, EMPTY, ProcessorLists.ZOMBIE_SNOWY);
        add(access, "taiga", 4, ProcessorLists.MOSSIFY_10_PERCENT, ProcessorLists.ZOMBIE_TAIGA);
    }

    private static void add(RegistryAccess access, String village, int weight, ResourceKey<StructureProcessorList> ordinary,
            ResourceKey<StructureProcessorList> abandoned) {
        String base = "village/" + village + "/";
        var house = ResourceLocation.fromNamespaceAndPath("etched", base + "houses/" + village + "_bard_house_1");
        add(access, base + "houses", house, weight, ordinary);
        add(access, base + "zombie/houses", house, weight, abandoned);
    }

    private static void add(RegistryAccess access, String path, ResourceLocation house, int weight, ResourceKey<StructureProcessorList> processors) {
        var pool = access.registryOrThrow(Registries.TEMPLATE_POOL).get(ResourceLocation.withDefaultNamespace(path));
        var processor = access.registryOrThrow(Registries.PROCESSOR_LIST).getHolder(processors);
        if (pool == null || processor.isEmpty()) return;
        var piece = StructurePoolElement.legacy(house.toString(), processor.get()).apply(StructureTemplatePool.Projection.RIGID);
        var target = (StructurePoolAccessor) pool;
        for (int i = 0; i < weight; i++) target.etched$templates().add(piece);
        target.etched$resetMaxSize(Integer.MIN_VALUE);
    }
}
