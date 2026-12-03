package gg.moonflower.etched.smoke;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.common.item.BoomboxItem;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

final class BoomboxClientSmoke {
    static void check(Minecraft game, ItemStack boombox) {
        var contents = BoomboxItem.getRecord(boombox);
        if (!BoomboxItem.isPaused(boombox) || AlbumCoverItem.getRecords(contents).size() != 2
                || AlbumCoverItem.getCoverStack(contents).isEmpty()) throw new AssertionError("Lost boombox contents or pause on client");
        var tooltip = boombox.getTooltipLines(Item.TooltipContext.of(game.level), game.player, TooltipFlag.NORMAL)
                .stream().map(Component::getString).toList();
        if (!tooltip.contains(Component.translatable("item.etched.boombox.paused").getString())
                || !tooltip.contains(Component.translatable("item.etched.boombox.records").getString())
                || tooltip.stream().noneMatch(line -> line.contains("Сборник"))) throw new AssertionError("Boombox tooltip: " + tooltip);
        var model = game.getItemRenderer().getModel(boombox, game.level, game.player, 0);
        for (var display : List.of(ItemDisplayContext.GUI, ItemDisplayContext.GROUND, ItemDisplayContext.FIXED,
                ItemDisplayContext.FIRST_PERSON_LEFT_HAND, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                ItemDisplayContext.THIRD_PERSON_LEFT_HAND, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)) {
            var visible = model.applyTransform(display, new PoseStack(), display == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                    || display == ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
            var expected = display == ItemDisplayContext.GUI || display == ItemDisplayContext.GROUND || display == ItemDisplayContext.FIXED
                    ? "etched:item/boombox" : "etched:item/boombox_model";
            var faces = visible.getQuads(null, null, RandomSource.create(0));
            if (faces.isEmpty() || faces.stream().anyMatch(face -> !face.getSprite().contents().name().toString().equals(expected))) {
                throw new AssertionError("Wrong boombox model in " + display);
            }
        }
    }
}
