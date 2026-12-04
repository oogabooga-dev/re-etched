package gg.moonflower.etched.neoforge;

import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.common.item.BlankMusicDiscItem;
import gg.moonflower.etched.common.item.BoomboxItem;
import gg.moonflower.etched.common.item.PortalRadioItem;
import gg.moonflower.etched.common.entity.MinecartJukebox;
import gg.moonflower.etched.common.item.MinecartJukeboxItem;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Unit;
import gg.moonflower.etched.common.block.EtchingTableBlock;
import gg.moonflower.etched.common.block.AlbumJukeboxBlock;
import gg.moonflower.etched.common.block.RadioBlock;
import gg.moonflower.etched.common.blockentity.RadioBlockEntity;
import gg.moonflower.etched.common.blockentity.AlbumJukeboxBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import gg.moonflower.etched.common.menu.BoomboxMenu;
import gg.moonflower.etched.common.menu.EtchingMenu;
import gg.moonflower.etched.common.menu.AlbumCoverMenu;
import gg.moonflower.etched.common.menu.RadioMenu;
import gg.moonflower.etched.common.network.play.SetRadioStationPacket;
import gg.moonflower.etched.common.menu.AlbumJukeboxMenu;
import gg.moonflower.etched.common.network.play.PlayLocalAlbumPacket;
import gg.moonflower.etched.common.network.play.PlayMixedAlbumPacket;
import gg.moonflower.etched.common.network.play.SelectAlbumTrackPacket;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import gg.moonflower.etched.common.network.play.PlayLocalRecordPacket;
import gg.moonflower.etched.common.network.play.PlayRemoteRecordPacket;
import gg.moonflower.etched.common.network.play.EtchLocalSoundPacket;
import net.minecraft.world.item.BlockItem;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.common.item.MusicLabelItem;
import gg.moonflower.etched.common.item.ComplexMusicLabelItem;
import gg.moonflower.etched.common.network.play.ServerboundEditMusicLabelPacket;
import gg.moonflower.etched.common.recipe.ComplexMusicLabelRecipe;
import gg.moonflower.etched.common.recipe.MusicDiscCloningRecipe;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.GrindstoneEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

@Mod("etched")
public final class Etched {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("etched");
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("etched");
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "etched");
    public static final DeferredBlock<AlbumJukeboxBlock> ALBUM_JUKEBOX = BLOCKS.register("album_jukebox",
            () -> new AlbumJukeboxBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX)));
    public static final DeferredItem<BlockItem> ALBUM_JUKEBOX_ITEM = ITEMS.registerSimpleBlockItem(ALBUM_JUKEBOX);
    public static final Supplier<BlockEntityType<AlbumJukeboxBlockEntity>> ALBUM_JUKEBOX_BE = BLOCK_ENTITIES.register("album_jukebox",
            () -> BlockEntityType.Builder.of(AlbumJukeboxBlockEntity::new, ALBUM_JUKEBOX.get()).build(null));
    public static final DeferredBlock<RadioBlock> RADIO = BLOCKS.register("radio",
            () -> new RadioBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.JUKEBOX).noOcclusion()));
    public static final DeferredItem<BlockItem> RADIO_ITEM = ITEMS.registerSimpleBlockItem(RADIO);
    public static final DeferredItem<PortalRadioItem> PORTAL_RADIO_ITEM =
            ITEMS.registerItem("portal_radio", properties -> new PortalRadioItem(RADIO.get(), properties));
    public static final Supplier<BlockEntityType<RadioBlockEntity>> RADIO_BE = BLOCK_ENTITIES.register("radio",
            () -> BlockEntityType.Builder.of(RadioBlockEntity::new, RADIO.get()).build(null));
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, "etched");
    public static final Supplier<EntityType<MinecartJukebox>> JUKEBOX_CART_TYPE = ENTITIES.register("jukebox_minecart", () ->
            EntityType.Builder.<MinecartJukebox>of(MinecartJukebox::new, MobCategory.MISC)
                    .sized(0.98F, 0.7F).clientTrackingRange(8).build("etched:jukebox_minecart"));
    public static final DeferredItem<MinecartJukeboxItem> JUKEBOX_MINECART = ITEMS.registerItem("jukebox_minecart",
            MinecartJukeboxItem::new, new Item.Properties().stacksTo(1));
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "etched");
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, "etched");
    public static final DeferredBlock<EtchingTableBlock> ETCHING_TABLE = BLOCKS.register("etching_table", () ->
            new EtchingTableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PODZOL).strength(2.5F).sound(SoundType.WOOD)));
    public static final DeferredItem<BlockItem> ETCHING_TABLE_ITEM = ITEMS.registerSimpleBlockItem(ETCHING_TABLE);
    public static final Supplier<MenuType<RadioMenu>> RADIO_MENU = MENUS.register("radio",
            () -> IMenuTypeExtension.create(RadioMenu::new));
    public static final Supplier<MenuType<AlbumJukeboxMenu>> ALBUM_JUKEBOX_MENU = MENUS.register("album_jukebox",
            () -> IMenuTypeExtension.create(AlbumJukeboxMenu::new));
    public static final Supplier<MenuType<BoomboxMenu>> BOOMBOX_MENU = MENUS.register("boombox",
            () -> new MenuType<>(BoomboxMenu::new, FeatureFlags.VANILLA_SET));
    public static final Supplier<MenuType<AlbumCoverMenu>> ALBUM_COVER_MENU = MENUS.register("album_cover",
            () -> new MenuType<>(AlbumCoverMenu::new, FeatureFlags.VANILLA_SET));
    public static final Supplier<MenuType<EtchingMenu>> ETCHING_MENU = MENUS.register("etching_table",
            () -> new MenuType<>(EtchingMenu::new, FeatureFlags.VANILLA_SET));
    public static final Supplier<SoundEvent> UI_ETCHER_TAKE_RESULT = SOUNDS.register("ui.etching_table.take_result",
            SoundEvent::createVariableRangeEvent);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPES = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "etched");
    public static final DeferredItem<MusicLabelItem> MUSIC_LABEL = ITEMS.registerItem("music_label", MusicLabelItem::new);
    public static final DeferredItem<ComplexMusicLabelItem> COMPLEX_MUSIC_LABEL = ITEMS.registerItem("complex_music_label", ComplexMusicLabelItem::new);
    public static final Supplier<SimpleCraftingRecipeSerializer<ComplexMusicLabelRecipe>> COMPLEX_LABEL_RECIPE =
            RECIPES.register("complex_music_label", () -> new SimpleCraftingRecipeSerializer<>(ComplexMusicLabelRecipe::new));
    public static final Supplier<SimpleCraftingRecipeSerializer<MusicDiscCloningRecipe>> CLONE_MUSIC_DISC =
            RECIPES.register("music_disc_cloning", () -> new SimpleCraftingRecipeSerializer<>(MusicDiscCloningRecipe::new));
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, "etched");
    public static final DeferredItem<BlankMusicDiscItem> BLANK_MUSIC_DISC =
            ITEMS.registerItem("blank_music_disc", BlankMusicDiscItem::new);
    public static final DeferredItem<EtchedMusicDiscItem> ETCHED_MUSIC_DISC =
            ITEMS.registerItem("etched_music_disc", EtchedMusicDiscItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<AlbumCoverItem> ALBUM_COVER =
            ITEMS.registerItem("album_cover", AlbumCoverItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<BoomboxItem> BOOMBOX =
            ITEMS.registerItem("boombox", BoomboxItem::new, new Item.Properties().stacksTo(1));
    public static final Supplier<DataComponentType<Unit>> BOOMBOX_PAUSED = COMPONENTS.registerComponentType("boombox_paused",
            builder -> builder.persistent(Unit.CODEC).networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));
    public static final Supplier<DataComponentType<ItemContainerContents>> COVER_RECORD =
            COMPONENTS.registerComponentType("cover_record", builder -> builder.persistent(ItemContainerContents.CODEC)
                    .networkSynchronized(ItemContainerContents.STREAM_CODEC));
    public static final Supplier<DataComponentType<DiscRecording>> RECORDING =
            COMPONENTS.registerComponentType("recording", builder -> builder.persistent(DiscRecording.CODEC));
    public static final Supplier<DataComponentType<DiscAppearance>> DISC_APPEARANCE =
            COMPONENTS.registerComponentType("disc_appearance", builder -> builder.persistent(DiscAppearance.CODEC));
    public static final Supplier<DataComponentType<LabelText>> LABEL_TEXT =
            COMPONENTS.registerComponentType("label_text", builder -> builder.persistent(LabelText.CODEC));
    public static final Supplier<DataComponentType<LabelColors>> LABEL_COLORS =
            COMPONENTS.registerComponentType("label_colors", builder -> builder.persistent(LabelColors.CODEC));

    public static final ModConfigSpec.BooleanValue USE_BOOMBOX_MENU;
    public static final ModConfigSpec.BooleanValue USE_ALBUM_COVER_MENU;
    public static final ModConfigSpec.BooleanValue ALLOW_PRIVATE_ETCHING_HOSTS;
    public static final ModConfigSpec.BooleanValue SHOW_NOTES;
    public static final ModConfigSpec.BooleanValue FORCE_STEREO;
    public static final ModConfigSpec.BooleanValue ALLOW_PRIVATE_NETWORK_STATIONS;
    private static final ModConfigSpec CLIENT_CONFIG;
    private static final ModConfigSpec SERVER_CONFIG;
    static {
        var builder = new ModConfigSpec.Builder();
        builder.push("Boombox");
        USE_BOOMBOX_MENU = builder.comment("Open boomboxes with Use instead of inserting records by right-clicking inventory slots.")
                .define("Use boombox menu", false);
        builder.pop();
        builder.push("Album Cover");
        USE_ALBUM_COVER_MENU = builder.comment("Open album covers with Use instead of inserting discs by right-clicking inventory slots.")
                .define("Use album cover menu", false);
        builder.pop();
        builder.push("Etching Table");
        ALLOW_PRIVATE_ETCHING_HOSTS = builder.comment("Allow the server to check media links on private networks.")
                .define("Allow private media hosts", false);
        builder.pop();
        SERVER_CONFIG = builder.build();

        var client = new ModConfigSpec.Builder();
        client.push("Game Feel");
        SHOW_NOTES = client.define("Display Note Particles", true);
        FORCE_STEREO = client.define("Force Stereo", false);
        client.pop();
        client.push("Radio");
        ALLOW_PRIVATE_NETWORK_STATIONS = client.comment("Allow private network stations on trusted servers.")
                .define("Allow Private Network Stations", false);
        client.pop();
        CLIENT_CONFIG = client.build();
    }

    public Etched(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, CLIENT_CONFIG);
        container.registerConfig(ModConfig.Type.SERVER, SERVER_CONFIG);
        COMPONENTS.register(bus);
        BLOCKS.register(bus);
        BLOCK_ENTITIES.register(bus);
        ENTITIES.register(bus);
        Bard.register(bus);
        MENUS.register(bus);
        SOUNDS.register(bus);
        ITEMS.register(bus);
        RECIPES.register(bus);
        bus.addListener(ServerboundEditMusicLabelPacket::register);
        bus.addListener(EtchLocalSoundPacket::register);
        bus.addListener(SetRadioStationPacket::register);
        bus.addListener(PlayLocalRecordPacket::register);
        bus.addListener(PlayRemoteRecordPacket::register);
        bus.addListener(PlayLocalAlbumPacket::register);
        bus.addListener(PlayMixedAlbumPacket::register);
        bus.addListener(SelectAlbumTrackPacket::register);
        bus.addListener(Etched::commonSetup);
        bus.addListener(Etched::creativeTab);
        NeoForge.EVENT_BUS.addListener(Etched::onGrindstoneChange);
        NeoForge.EVENT_BUS.addListener(Etched::onRadioTravel);
    }

    private static void onGrindstoneChange(GrindstoneEvent.OnPlaceItem event) {
        ItemStack top = event.getTopItem();
        ItemStack bottom = event.getBottomItem();
        if (top.isEmpty() == bottom.isEmpty()) return;

        ItemStack input = top.isEmpty() ? bottom : top;
        if (AlbumCoverItem.getCoverStack(input).isEmpty()) return;
        ItemStack result = input.copyWithCount(1);
        AlbumCoverItem.setCover(result, ItemStack.EMPTY);
        event.setOutput(result);
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            CauldronInteraction.WATER.map().put(BLANK_MUSIC_DISC.get(), CauldronInteraction.DYED_ITEM);
            CauldronInteraction.WATER.map().put(MUSIC_LABEL.get(), CauldronInteraction.DYED_ITEM);
            CauldronInteraction.WATER.map().put(COMPLEX_MUSIC_LABEL.get(), (state, level, pos, player, hand, stack) -> {
                if (!level.isClientSide) {
                    var washed = stack.transmuteCopy(MUSIC_LABEL.get());
                    washed.remove(LABEL_COLORS.get());
                    player.setItemInHand(hand, washed);
                    player.awardStat(net.minecraft.stats.Stats.CLEAN_ARMOR);
                    net.minecraft.world.level.block.LayeredCauldronBlock.lowerFillLevel(state, level, pos);
                }
                return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
            });
        });
    }

    private static void onRadioTravel(EntityTravelToDimensionEvent event) {
        if (event.getDimension() == Level.NETHER && event.getEntity() instanceof ItemEntity item
                && item.getItem().is(RADIO_ITEM.get())) {
            item.setItem(item.getItem().transmuteCopy(PORTAL_RADIO_ITEM.get()));
        }
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ETCHING_TABLE_ITEM.get());
            event.accept(ALBUM_JUKEBOX_ITEM.get());
            event.accept(RADIO_ITEM.get());
        }
        if (event.getTabKey() == CreativeModeTabs.REDSTONE_BLOCKS) event.accept(JUKEBOX_MINECART.get());
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(BOOMBOX.get());
            event.accept(ALBUM_COVER.get());
            event.accept(MUSIC_LABEL.get());
            event.accept(BLANK_MUSIC_DISC.get());
        }
    }
}
