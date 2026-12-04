package gg.moonflower.etched.client.render.item;

import com.google.common.collect.Iterables;
import gg.moonflower.etched.neoforge.Etched;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = "etched", value = Dist.CLIENT)
public final class AlbumCoverModel extends BakedModelWrapper<BakedModel> {
    private static final String PREFIX = "item/etched_album_cover/";
    private static final FileToIdConverter MODEL_FILES = FileToIdConverter.json("models");
    private static final ModelResourceLocation COVER = ModelResourceLocation.inventory(ResourceLocation.fromNamespaceAndPath("etched", "album_cover"));
    private final ItemOverrides overrides;

    private AlbumCoverModel(BakedModel base, Map<ResourceLocation, BakedModel> covers) {
        super(base);
        overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner, int seed) {
                BakedModel override = base.getOverrides().resolve(base, stack, level, owner, seed);
                if (override != base) return override;
                var artwork = stack.getOrDefault(Etched.COVER_RECORD.get(), ItemContainerContents.EMPTY);
                ItemStack record = Iterables.getFirst(artwork.nonEmptyItems(), ItemStack.EMPTY);
                if (record.has(DataComponents.JUKEBOX_PLAYABLE)) {
                    BakedModel cover = covers.get(BuiltInRegistries.ITEM.getKey(record.getItem()));
                    if (cover != null) return cover;
                }
                if (record.is(Etched.ETCHED_MUSIC_DISC.get())) {
                    var album = Etched.ETCHED_MUSIC_DISC.get().getAlbum(record);
                    if (album.isPresent()) return ProviderArtwork.resolve(album.get().url(), base);
                }
                return base;
            }
        };
    }

    @Override
    public ItemOverrides getOverrides() { return overrides; }

    @SubscribeEvent
    public static void registerAdditional(ModelEvent.RegisterAdditional event) {
        var resources = Minecraft.getInstance().getResourceManager();
        resources.listResources("models/item/etched_album_cover", id -> id.getPath().endsWith(".json"))
                .keySet().forEach(file -> event.register(ModelResourceLocation.standalone(MODEL_FILES.fileToId(file))));
    }

    @SubscribeEvent
    public static void onReload(ModelEvent.BakingCompleted event) { ProviderArtwork.clear(); }

    @SubscribeEvent
    public static void bindCoverModels(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var missing = models.get(ModelBakery.MISSING_MODEL_VARIANT);
        Map<ResourceLocation, BakedModel> covers = new HashMap<>();
        models.forEach((location, model) -> {
            String path = location.id().getPath();
            if (location.variant().equals(ModelResourceLocation.STANDALONE_VARIANT) && path.startsWith(PREFIX) && model != missing) {
                covers.put(location.id().withPath(path.substring(PREFIX.length())), model);
            }
        });
        models.computeIfPresent(COVER, (location, base) -> new AlbumCoverModel(base, covers));
    }
}
