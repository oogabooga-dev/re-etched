package gg.moonflower.etched.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import gg.moonflower.etched.common.entity.WorkAtNoteBlock;
import gg.moonflower.etched.neoforge.Bard;
import net.minecraft.world.entity.ai.behavior.VillagerGoalPackages;
import net.minecraft.world.entity.ai.behavior.WorkAtPoi;
import net.minecraft.world.entity.npc.VillagerProfession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(VillagerGoalPackages.class)
public abstract class VillagerWorkMixin {
    @ModifyExpressionValue(method = "getWorkPackage", at = @At(value = "NEW", target = "net/minecraft/world/entity/ai/behavior/WorkAtPoi"))
    private static WorkAtPoi etched$workAtNoteBlock(WorkAtPoi original, @Local(argsOnly = true) VillagerProfession profession) {
        return profession == Bard.PROFESSION.get() ? new WorkAtNoteBlock() : original;
    }
}
