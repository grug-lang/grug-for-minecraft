package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.forge1122.block.GrugBlock;
import net.grug.minecraft.forge1122.block.GrugChunkGeometry;
import net.grug.minecraft.grug.GrugBox;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugQuad;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.vertex.VertexFormatElement;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.model.pipeline.UnpackedBakedQuad;
import net.minecraftforge.common.property.IExtendedBlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The chunk geometry of a block that draws its own (#3168): the boxes and model faces its {@code
 * render()} recorded, as quads the game's tesselation lights. It follows the 1.20.6 port's: every
 * quad is returned from the call with no side, so the game culls none of them by itself, and a
 * box's face is dropped only when the box reaches that boundary and the neighbour hides a face
 * there. A box takes the sprite of the face of the block's own model.
 */
@GrugGenerated("draws into a chunk compile, so it is coupled to the renderer rather than to grug")
final class GrugBakedModel1122 implements IBakedModel {

    private final IBakedModel original;

    GrugBakedModel1122(IBakedModel original) {
        this.original = original;
    }

    @Override
    public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand) {
        if (side != null || !(state instanceof IExtendedBlockState)) {
            return Collections.emptyList();
        }
        GrugChunkGeometry chunk =
                ((IExtendedBlockState) state).getValue(GrugChunkGeometry.PROPERTY);
        if (chunk == null) return Collections.emptyList();

        boolean flat = flat(state);
        List<BakedQuad> quads = new ArrayList<BakedQuad>();
        for (EnumFacing face : EnumFacing.values()) {
            boolean visible = (chunk.visibleSides & (1 << face.getIndex())) != 0;
            TextureAtlasSprite sprite = sprite(state, face, rand);
            for (GrugBox box : chunk.geometry.boxes()) {
                if (!visible && reaches(box, face)) continue;
                quads.add(boxQuad(box, face, sprite, flat));
            }
        }
        for (GrugQuad quad : chunk.geometry.quads()) {
            int cull = quad.cullSide();
            if (cull >= 0 && (chunk.visibleSides & (1 << cull)) == 0) continue;
            quads.add(modelQuad(quad, flat));
        }
        return quads;
    }

    private static boolean flat(IBlockState state) {
        return state != null
                && state.getBlock() instanceof GrugBlock
                && ((GrugBlock) state.getBlock()).drawsFlatLighting();
    }

    private TextureAtlasSprite sprite(IBlockState state, EnumFacing face, long rand) {
        List<BakedQuad> quads = original.getQuads(state, face, rand);
        return quads.isEmpty() ? original.getParticleTexture() : quads.get(0).getSprite();
    }

    private static boolean reaches(GrugBox box, EnumFacing face) {
        switch (face) {
            case DOWN:
                return box.y1() <= 0.0;
            case UP:
                return box.y2() >= 1.0;
            case NORTH:
                return box.z1() <= 0.0;
            case SOUTH:
                return box.z2() >= 1.0;
            case WEST:
                return box.x1() <= 0.0;
            default:
                return box.x2() >= 1.0;
        }
    }

    /**
     * One face of a box, wound and textured as the game's model baker does an element with no
     * {@code uv}: the sprite is clipped to the box's part of the face rather than stretched.
     */
    private static BakedQuad boxQuad(
            GrugBox box, EnumFacing face, TextureAtlasSprite sprite, boolean flat) {
        double ax = box.x1();
        double ay = box.y1();
        double az = box.z1();
        double bx = box.x2();
        double by = box.y2();
        double bz = box.z2();
        double[][] corners;
        double[] uv;
        switch (face) {
            case DOWN:
                corners = new double[][] {{ax, ay, bz}, {ax, ay, az}, {bx, ay, az}, {bx, ay, bz}};
                uv = new double[] {ax, 1 - bz, bx, 1 - az};
                break;
            case UP:
                corners = new double[][] {{ax, by, az}, {ax, by, bz}, {bx, by, bz}, {bx, by, az}};
                uv = new double[] {ax, az, bx, bz};
                break;
            case NORTH:
                corners = new double[][] {{bx, by, az}, {bx, ay, az}, {ax, ay, az}, {ax, by, az}};
                uv = new double[] {1 - bx, 1 - by, 1 - ax, 1 - ay};
                break;
            case SOUTH:
                corners = new double[][] {{ax, by, bz}, {ax, ay, bz}, {bx, ay, bz}, {bx, by, bz}};
                uv = new double[] {ax, 1 - by, bx, 1 - ay};
                break;
            case WEST:
                corners = new double[][] {{ax, by, az}, {ax, ay, az}, {ax, ay, bz}, {ax, by, bz}};
                uv = new double[] {az, 1 - by, bz, 1 - ay};
                break;
            default:
                corners = new double[][] {{bx, by, bz}, {bx, ay, bz}, {bx, ay, az}, {bx, by, az}};
                uv = new double[] {1 - bz, 1 - by, 1 - az, 1 - ay};
                break;
        }
        double[] us = new double[4];
        double[] vs = new double[4];
        for (int i = 0; i < 4; i++) {
            us[i] = i < 2 ? uv[0] : uv[2];
            vs[i] = i == 1 || i == 2 ? uv[3] : uv[1];
        }
        return quad(corners, us, vs, face, sprite, flat);
    }

    private static BakedQuad modelQuad(GrugQuad quad, boolean flat) {
        TextureAtlasSprite sprite =
                Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(quad.texture());
        double[][] corners = new double[4][];
        double[] us = new double[4];
        double[] vs = new double[4];
        for (int i = 0; i < 4; i++) {
            corners[i] = new double[] {quad.x(i), quad.y(i), quad.z(i)};
            us[i] = quad.u(i);
            vs[i] = quad.v(i);
        }
        return quad(corners, us, vs, EnumFacing.byIndex(quad.side()), sprite, flat);
    }

    /** A quad in the item format, with texture coordinates as fractions of the sprite. */
    private static BakedQuad quad(
            double[][] corners,
            double[] us,
            double[] vs,
            EnumFacing face,
            TextureAtlasSprite sprite,
            boolean flat) {
        VertexFormat format = DefaultVertexFormats.ITEM;
        UnpackedBakedQuad.Builder builder = new UnpackedBakedQuad.Builder(format);
        builder.setQuadOrientation(face);
        builder.setTexture(sprite);
        builder.setApplyDiffuseLighting(!flat);
        for (int corner = 0; corner < 4; corner++) {
            for (int e = 0; e < format.getElementCount(); e++) {
                VertexFormatElement element = format.getElement(e);
                switch (element.getUsage()) {
                    case POSITION:
                        builder.put(
                                e,
                                (float) corners[corner][0],
                                (float) corners[corner][1],
                                (float) corners[corner][2],
                                1.0F);
                        break;
                    case COLOR:
                        builder.put(e, 1.0F, 1.0F, 1.0F, 1.0F);
                        break;
                    case UV:
                        builder.put(
                                e,
                                sprite.getInterpolatedU(us[corner] * 16.0),
                                sprite.getInterpolatedV(vs[corner] * 16.0),
                                0.0F,
                                1.0F);
                        break;
                    case NORMAL:
                        builder.put(
                                e, face.getXOffset(), face.getYOffset(), face.getZOffset(), 0.0F);
                        break;
                    default:
                        builder.put(e);
                }
            }
        }
        return builder.build();
    }

    @Override
    public boolean isAmbientOcclusion() {
        return original.isAmbientOcclusion();
    }

    /** A flat block gets no smooth lighting. */
    @Override
    public boolean isAmbientOcclusion(IBlockState state) {
        return !flat(state) && original.isAmbientOcclusion(state);
    }

    @Override
    public boolean isGui3d() {
        return original.isGui3d();
    }

    @Override
    public boolean isBuiltInRenderer() {
        return false;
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
