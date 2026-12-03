package gg.moonflower.etched.common.item;

import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.ItemStack;

public class MusicLabelItem extends SimpleMusicLabelItem {
    public MusicLabelItem(Properties properties) {
        super(properties);
    }

    public int getColor(ItemStack itemStack) {
        return DyedItemColor.getOrDefault(itemStack, 0xFFFFFF) & 0xFFFFFF;
    }

    public static int getLabelColor(ItemStack stack) {
        if (stack.getItem() instanceof MusicLabelItem) {
            return ((MusicLabelItem) stack.getItem()).getColor(stack);
        }
        return -1;
    }
}
