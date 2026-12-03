package gg.moonflower.etched.neoforge;

import gg.moonflower.etched.common.item.BlankMusicDiscItem;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.common.item.MusicLabelItem;
import gg.moonflower.etched.common.item.ComplexMusicLabelItem;
import gg.moonflower.etched.common.network.play.ServerboundEditMusicLabelPacket;
import gg.moonflower.etched.common.recipe.ComplexMusicLabelRecipe;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

@Mod("etched")
public final class Etched {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("etched");
    private static final DeferredRegister<RecipeSerializer<?>> RECIPES = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "etched");
    public static final DeferredItem<MusicLabelItem> MUSIC_LABEL = ITEMS.registerItem("music_label", MusicLabelItem::new);
    public static final DeferredItem<ComplexMusicLabelItem> COMPLEX_MUSIC_LABEL = ITEMS.registerItem("complex_music_label", ComplexMusicLabelItem::new);
    public static final Supplier<SimpleCraftingRecipeSerializer<ComplexMusicLabelRecipe>> COMPLEX_LABEL_RECIPE =
            RECIPES.register("complex_music_label", () -> new SimpleCraftingRecipeSerializer<>(ComplexMusicLabelRecipe::new));
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, "etched");
    public static final DeferredItem<BlankMusicDiscItem> BLANK_MUSIC_DISC =
            ITEMS.registerItem("blank_music_disc", BlankMusicDiscItem::new);
    public static final DeferredItem<EtchedMusicDiscItem> ETCHED_MUSIC_DISC =
            ITEMS.registerItem("etched_music_disc", EtchedMusicDiscItem::new, new Item.Properties().stacksTo(1));
    public static final Supplier<DataComponentType<DiscRecording>> RECORDING =
            COMPONENTS.registerComponentType("recording", builder -> builder.persistent(DiscRecording.CODEC));
    public static final Supplier<DataComponentType<DiscAppearance>> DISC_APPEARANCE =
            COMPONENTS.registerComponentType("disc_appearance", builder -> builder.persistent(DiscAppearance.CODEC));
    public static final Supplier<DataComponentType<LabelText>> LABEL_TEXT =
            COMPONENTS.registerComponentType("label_text", builder -> builder.persistent(LabelText.CODEC));
    public static final Supplier<DataComponentType<LabelColors>> LABEL_COLORS =
            COMPONENTS.registerComponentType("label_colors", builder -> builder.persistent(LabelColors.CODEC));

    public Etched(IEventBus bus, ModContainer container) {
        COMPONENTS.register(bus);
        ITEMS.register(bus);
        RECIPES.register(bus);
        bus.addListener(ServerboundEditMusicLabelPacket::register);
        bus.addListener(Etched::commonSetup);
        bus.addListener(Etched::creativeTab);
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            CauldronInteraction.WATER.map().put(BLANK_MUSIC_DISC.get(), CauldronInteraction.DYED_ITEM);
            CauldronInteraction.WATER.map().put(MUSIC_LABEL.get(), CauldronInteraction.DYED_ITEM);
        });
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(MUSIC_LABEL.get());
            event.accept(BLANK_MUSIC_DISC.get());
        }
    }
}
