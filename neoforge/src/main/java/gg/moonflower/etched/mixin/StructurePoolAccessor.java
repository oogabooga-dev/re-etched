package gg.moonflower.etched.mixin;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(StructureTemplatePool.class)
public interface StructurePoolAccessor {
    @Accessor("templates")
    ObjectArrayList<StructurePoolElement> etched$templates();

    @Accessor("maxSize")
    void etched$resetMaxSize(int size);
}
