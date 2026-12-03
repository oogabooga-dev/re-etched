package gg.moonflower.etched.common.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

public class BlankMusicDiscItem extends Item {
    public BlankMusicDiscItem(Properties properties) { super(properties); }

    public int getColor(ItemStack stack) {
        return DyedItemColor.getOrDefault(stack, 0x515151) & 0xFFFFFF;
    }
}
