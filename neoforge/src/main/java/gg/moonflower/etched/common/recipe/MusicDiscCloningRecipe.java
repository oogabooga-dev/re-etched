package gg.moonflower.etched.common.recipe;

import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.Tags;

public class MusicDiscCloningRecipe extends CustomRecipe {
    public MusicDiscCloningRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static ItemStack findOriginal(CraftingInput input) {
        if (input.ingredientCount() != 2) return ItemStack.EMPTY;
        ItemStack original = ItemStack.EMPTY;
        boolean hasBlank = false;
        for (ItemStack stack : input.items()) {
            if (stack.is(Tags.Items.MUSIC_DISCS)) {
                original = stack;
            } else if (stack.is(Etched.BLANK_MUSIC_DISC.get())) {
                hasBlank = true;
            }
        }
        return hasBlank ? original : ItemStack.EMPTY;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !findOriginal(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return findOriginal(input).copyWithCount(1);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.hasCraftingRemainingItem()) {
                remaining.set(i, stack.getCraftingRemainingItem());
            } else if (stack.is(Tags.Items.MUSIC_DISCS)) {
                remaining.set(i, stack.copyWithCount(1));
            }
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) { return width * height >= 2; }

    @Override
    public RecipeSerializer<?> getSerializer() { return Etched.CLONE_MUSIC_DISC.get(); }
}
