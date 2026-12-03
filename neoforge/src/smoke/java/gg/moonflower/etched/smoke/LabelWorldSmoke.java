package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.item.ComplexMusicLabelItem;
import gg.moonflower.etched.common.item.MusicLabelItem;
import gg.moonflower.etched.common.item.SimpleMusicLabelItem;
import gg.moonflower.etched.common.network.play.ServerboundEditMusicLabelPacket;
import gg.moonflower.etched.neoforge.Etched;
import gg.moonflower.etched.neoforge.LabelText;
import java.util.List;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class LabelWorldSmoke {
    private static final LabelText TEXT = new LabelText("Автор A", "Название A");

    static void run(ServerLevel level, BarrelBlockEntity barrel, boolean reopen) {
        int red = ((DyeItem) Items.RED_DYE).getDyeColor().getTextureDiffuseColor() & 0xFFFFFF;
        int blue = ((DyeItem) Items.BLUE_DYE).getDyeColor().getTextureDiffuseColor() & 0xFFFFFF;
        if (!reopen) {
            ItemStack paper = Items.PAPER.getDefaultInstance(), empty = ItemStack.EMPTY;
            ItemStack label = craft(level, CraftingInput.of(3, 3, List.of(empty, paper, empty, paper, empty, paper, empty, paper, empty)), "music_label");
            check(label.is(Etched.MUSIC_LABEL.get()) && label.getCount() == 1, "paper recipe");
            var player = FakePlayerFactory.getMinecraft(level);
            label.inventoryTick(level, player, 0, true);
            check(SimpleMusicLabelItem.getAuthor(label).equals(player.getDisplayName().getString())
                    && SimpleMusicLabelItem.getTitle(label).equals("Custom Music"), "default inscription");
            ItemStack first = DyedItemColor.applyDyes(label, List.of((DyeItem) Items.RED_DYE));
            ItemStack second = DyedItemColor.applyDyes(label, List.of((DyeItem) Items.BLUE_DYE));
            Inventory inv = player.getInventory();
            inv.setItem(0, first);
            new ServerboundEditMusicLabelPacket(0, "  Автор    A ", "Название   A ").apply(inv);
            inv.setItem(Inventory.SLOT_OFFHAND, second);
            new ServerboundEditMusicLabelPacket(Inventory.SLOT_OFFHAND, "Автор B", "Название B").apply(inv);
            check(SimpleMusicLabelItem.getAuthor(second).equals("Автор B"), "offhand edit");
            inv.setItem(10, first);
            new ServerboundEditMusicLabelPacket(10, "Wrong", "Slot").apply(inv);
            ItemStack complex = craft(level, CraftingInput.of(2, 1, List.of(first, second)), "complex_music_label");
            inv.setItem(2, complex);
            new ServerboundEditMusicLabelPacket(2, "Wrong", "Type").apply(inv);
            ItemStack reversed = craft(level, CraftingInput.of(1, 2, List.of(second, first)), "complex_music_label");
            check(SimpleMusicLabelItem.getAuthor(reversed).equals("Автор B") &&
                    ComplexMusicLabelItem.getPrimaryColor(reversed) == blue &&
                    ComplexMusicLabelItem.getSecondaryColor(reversed) == red, "reverse order");
            var extra = CraftingInput.of(3, 1, List.of(first, second, paper));
            check(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, extra, level).isEmpty(), "extra ingredient");
            barrel.setItem(6, first);
            barrel.setItem(7, complex);
            barrel.setChanged();
        }
        ItemStack simple = barrel.getItem(6), complex = barrel.getItem(7);
        check(simple.is(Etched.MUSIC_LABEL.get()) && TEXT.equals(simple.get(Etched.LABEL_TEXT.get()))
                && MusicLabelItem.getLabelColor(simple) == red, "simple inscription and color");
        check(complex.is(Etched.COMPLEX_MUSIC_LABEL.get()) && TEXT.equals(complex.get(Etched.LABEL_TEXT.get()))
                && ComplexMusicLabelItem.getPrimaryColor(complex) == red
                && ComplexMusicLabelItem.getSecondaryColor(complex) == blue, "complex inscription and colors");
        check(CauldronInteraction.WATER.map().get(simple.getItem()) == CauldronInteraction.DYED_ITEM, "washable label");
        check(level.getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath("etched", "recipes/misc/music_label")) != null,
                "recipe unlock");
    }

    private static ItemStack craft(ServerLevel level, CraftingInput input, String id) {
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        check(recipe.id().equals(ResourceLocation.fromNamespaceAndPath("etched", id)), "recipe ID " + recipe.id());
        return recipe.value().assemble(input, level.registryAccess());
    }

    private static void check(boolean valid, String detail) {
        if (!valid) throw new AssertionError("Label smoke: " + detail);
    }
}
