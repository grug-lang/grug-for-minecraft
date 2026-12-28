package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;

import org.apache.commons.lang3.tuple.Pair;

import java.util.List;

import javax.vecmath.Matrix4f;

/**
 * The item model of a block with flat lighting: the model's own, handed to the item's renderer,
 * because the game lights every quad of a model that it draws itself (#3168).
 */
@GrugGenerated("draws an item, so it is coupled to the renderer rather than to grug")
final class GrugFlatItemModel1122 implements IBakedModel {

    private final IBakedModel original;

    GrugFlatItemModel1122(IBakedModel original) {
        this.original = original;
    }

    @Override
    public Pair<? extends IBakedModel, Matrix4f> handlePerspective(
            ItemCameraTransforms.TransformType type) {
        return Pair.of(this, original.handlePerspective(type).getRight());
    }

    @Override
    public boolean isBuiltInRenderer() {
        return true;
    }

    @Override
    public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand) {
        return original.getQuads(state, side, rand);
    }

    @Override
    public boolean isAmbientOcclusion() {
        return original.isAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return original.isGui3d();
    }

    @Override
    public TextureAtlasSprite getParticleTexture() {
        return original.getParticleTexture();
    }

    @Override
    @SuppressWarnings("deprecation")
    public ItemCameraTransforms getItemCameraTransforms() {
        return original.getItemCameraTransforms();
    }

    @Override
    public ItemOverrideList getOverrides() {
        return original.getOverrides();
    }
}
