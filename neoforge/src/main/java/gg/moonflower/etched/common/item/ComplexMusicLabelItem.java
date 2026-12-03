package gg.moonflower.etched.common.item;

import gg.moonflower.etched.neoforge.Etched;
import gg.moonflower.etched.neoforge.LabelColors;
import net.minecraft.world.item.ItemStack;

public class ComplexMusicLabelItem extends SimpleMusicLabelItem {

    public ComplexMusicLabelItem(Properties properties) {
        super(properties);
    }

    public static int getPrimaryColor(ItemStack stack) {
        return stack.getOrDefault(Etched.LABEL_COLORS.get(), LabelColors.WHITE).primary();
    }

    public static int getSecondaryColor(ItemStack itemStack) {
        return itemStack.getOrDefault(Etched.LABEL_COLORS.get(), LabelColors.WHITE).secondary();
    }

    public static void setColor(ItemStack stack, int primary, int secondary) {
        if (!(stack.getItem() instanceof ComplexMusicLabelItem)) {
            return;
        }

        stack.set(Etched.LABEL_COLORS.get(), new LabelColors(primary, secondary));
    }
}
