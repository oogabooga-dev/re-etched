package gg.moonflower.etched.smoke;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.moonflower.etched.neoforge.Etched;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

final class BoomboxPoseSmoke {
    static void check(Minecraft game, @Nullable InteractionHand playing) {
        var player = game.player;
        var mainArm = player.getMainArm();
        var swinging = player.swingingArm;
        try {
            for (var dominant : HumanoidArm.values()) {
                player.setMainArm(dominant);
                for (var hand : InteractionHand.values()) {
                    var arm = hand == InteractionHand.MAIN_HAND ? dominant : dominant.getOpposite();
                    var stack = player.getItemInHand(hand);
                    if (stack.is(Etched.BOOMBOX.get())) {
                        checkModel(game, stack, hand == playing, arm == HumanoidArm.LEFT);
                        checkModel(game, stack.copy(), false, arm == HumanoidArm.LEFT);
                    }
                    var model = new HumanoidModel<LocalPlayer>(game.getEntityModels().bakeLayer(ModelLayers.PLAYER));
                    model.leftArmPose = model.rightArmPose = HumanoidModel.ArmPose.ITEM;
                    model.setupAnim(player, 0, 0, 0, 0, 0);
                    var part = arm == HumanoidArm.LEFT ? model.leftArm : model.rightArm;
                    float restX = hand == playing ? (float)Math.PI : -(float)Math.PI / 10;
                    float direction = arm == HumanoidArm.RIGHT ? 1F : -1F;
                    float restZ = direction * (hand == playing ? -0.610865F + 0.1F : 0.1F);
                    if (Math.abs(part.xRot - restX) > 0.001F || Math.abs(part.zRot - restZ) > 0.001F) {
                        throw new AssertionError("Wrong arm pose for " + dominant + ", hand " + hand + ", playing " + playing);
                    }
                    player.swingingArm = hand;
                    model.attackTime = 0.4F;
                    model.setupAnim(player, 0, 0, 0, 0, 0);
                    if ((Math.abs(part.zRot - restZ) < 0.001F) != (hand == playing)) {
                        throw new AssertionError("Wrong attack swing for " + hand + " while playing " + playing);
                    }
                }
            }
        } finally {
            player.setMainArm(mainArm);
            player.swingingArm = swinging;
        }
    }

    private static void checkModel(Minecraft game, ItemStack stack, boolean playing, boolean left) {
        var model = game.getItemRenderer().getModel(stack, game.level, game.player, 0);
        var name = playing ? "boombox_playing" : "boombox_in_hand";
        var id = ResourceLocation.fromNamespaceAndPath("etched", "models/item/" + name + ".json");
        try (var reader = game.getResourceManager().openAsReader(id)) {
            var reference = BlockModel.fromStream(reader).getTransforms();
            for (var context : List.of(left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                    left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)) {
                var expected = new PoseStack();
                reference.getTransform(context).apply(left, expected);
                var actual = new PoseStack();
                model.applyTransform(context, actual, left);
                if (!expected.last().pose().equals(actual.last().pose(), 0.0001F)) {
                    throw new AssertionError("Wrong " + context + " transform for " + name);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (var context : List.of(ItemDisplayContext.GUI, ItemDisplayContext.GROUND, ItemDisplayContext.FIXED)) {
            var icon = model.applyTransform(context, new PoseStack(), false);
            var faces = icon.getQuads(null, null, RandomSource.create(0));
            if (faces.isEmpty() || faces.stream().anyMatch(face -> !face.getSprite().contents().name().toString().equals("etched:item/boombox"))) {
                throw new AssertionError("Wrong boombox icon in " + context);
            }
        }
    }
}
