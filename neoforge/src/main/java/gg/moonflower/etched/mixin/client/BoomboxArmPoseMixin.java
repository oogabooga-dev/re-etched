package gg.moonflower.etched.mixin.client;

import gg.moonflower.etched.client.BoomboxPlayback;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class BoomboxArmPoseMixin {
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Inject(method = "poseRightArm", at = @At("HEAD"), cancellable = true)
    private void etched$poseRightArm(LivingEntity owner, CallbackInfo ci) {
        etched$poseBoombox(owner, HumanoidArm.RIGHT, rightArm, ci);
    }

    @Inject(method = "poseLeftArm", at = @At("HEAD"), cancellable = true)
    private void etched$poseLeftArm(LivingEntity owner, CallbackInfo ci) {
        etched$poseBoombox(owner, HumanoidArm.LEFT, leftArm, ci);
    }

    @Unique
    private static void etched$poseBoombox(LivingEntity owner, HumanoidArm arm, ModelPart part, CallbackInfo ci) {
        if (!(owner instanceof Player) || !owner.isAlive()) return;
        var hand = arm == owner.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (hand != BoomboxPlayback.playingHand(owner)) return;
        part.xRot = (float)Math.PI;
        part.yRot = 0F;
        part.zRot = arm == HumanoidArm.RIGHT ? -0.610865F : 0.610865F;
        ci.cancel();
    }

    // Keep vanilla's torso turn and arm pivots. 4.3.1 skips the final swing of the carrying arm.
    @Inject(method = "setupAttackAnimation", at = @At(value = "FIELD", target = "Lnet/minecraft/client/model/geom/ModelPart;xRot:F",
            opcode = Opcodes.PUTFIELD, ordinal = 0, shift = At.Shift.AFTER), cancellable = true)
    private void etched$keepBoomboxOnShoulder(LivingEntity owner, float age, CallbackInfo ci) {
        var hand = BoomboxPlayback.playingHand(owner);
        if (hand != null && hand == owner.swingingArm && owner.isAlive()) ci.cancel();
    }
}
