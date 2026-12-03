package gg.moonflower.etched.common.recipe;

import gg.moonflower.etched.common.item.ComplexMusicLabelItem;
import gg.moonflower.etched.common.item.MusicLabelItem;
import gg.moonflower.etched.neoforge.Etched;
import gg.moonflower.etched.neoforge.LabelText;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public class ComplexMusicLabelRecipe extends CustomRecipe {
    public ComplexMusicLabelRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return hasTwoLabels(input);
    }

    private static boolean hasTwoLabels(CraftingInput input) {
        return input.ingredientCount() == 2 && input.items().stream()
                .allMatch(stack -> stack.isEmpty() || stack.getItem() instanceof MusicLabelItem);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        if (!hasTwoLabels(input)) return ItemStack.EMPTY;
        var labels = input.items().stream().filter(stack -> !stack.isEmpty()).toList();
        ItemStack result = getResultItem(registries);
        result.set(Etched.LABEL_TEXT.get(), labels.getFirst().getOrDefault(Etched.LABEL_TEXT.get(), LabelText.EMPTY));
        ComplexMusicLabelItem.setColor(result, MusicLabelItem.getLabelColor(labels.getFirst()), MusicLabelItem.getLabelColor(labels.getLast()));
        return result;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) { return Etched.COMPLEX_MUSIC_LABEL.toStack(); }

    @Override
    public boolean canCraftInDimensions(int width, int height) { return width * height >= 2; }

    @Override
    public RecipeSerializer<?> getSerializer() { return Etched.COMPLEX_LABEL_RECIPE.get(); }
}
