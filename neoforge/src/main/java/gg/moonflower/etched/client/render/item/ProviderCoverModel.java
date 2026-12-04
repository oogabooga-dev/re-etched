package gg.moonflower.etched.client.render.item;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

final class ProviderCoverModel extends BakedModelWrapper<BakedModel> implements AutoCloseable {
    private static final BlockModel LAYER = BlockModel.fromString("{\"textures\":{\"layer0\":\"etched:item/album_cover_overlay\"}}");
    private final ResourceLocation texture;
    private final BakedModel base;

    static ProviderCoverModel create(NativeImage image, BakedModel base) {
        var manager = Minecraft.getInstance().getTextureManager();
        var texture = manager.register("etched/album", new DynamicTexture(image));
        // DynamicTexture owns the image. Baking only reads its alpha mask, as in the 4.x item renderer.
        var contents = new SpriteContents(texture, new FrameSize(image.getWidth(), image.getHeight()), image, ResourceMetadata.EMPTY);
        var sprite = new TextureAtlasSprite(texture, contents, image.getWidth(), image.getHeight(), 0, 0) {
            @Override
            public float uvShrinkRatio() { return 0F; }
        };
        try {
            var generated = new ItemModelGenerator().generateBlockModel(material -> sprite, LAYER);
            var model = generated.bakeVanilla(null, LAYER, material -> sprite, BlockModelRotation.X0_Y0, false);
            return new ProviderCoverModel(model, base, texture);
        } catch (RuntimeException failure) {
            manager.release(texture);
            throw failure;
        }
    }

    private ProviderCoverModel(BakedModel model, BakedModel base, ResourceLocation texture) {
        super(model);
        this.base = base;
        this.texture = texture;
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext display, PoseStack pose, boolean left) {
        base.applyTransform(display, pose, left);
        return this;
    }

    @Override
    public boolean usesBlockLight() { return base.usesBlockLight(); }

    @Override
    public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) { return List.of(this); }

    @Override
    public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) { return List.of(RenderType.entityCutout(texture)); }

    @Override
    public void close() { Minecraft.getInstance().getTextureManager().release(texture); }
}
