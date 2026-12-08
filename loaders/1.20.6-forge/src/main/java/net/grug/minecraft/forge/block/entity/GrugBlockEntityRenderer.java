package net.grug.minecraft.forge.block.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.grug.minecraft.forge.block.GrugBakedModel;
import net.grug.minecraft.forge.block.GrugBlock;
import net.grug.minecraft.grug.GrugBlockGeometry;
import net.grug.minecraft.grug.GrugBoxDraw;
import net.grug.minecraft.grug.GrugFrameDraw;
import net.grug.minecraft.grug.GrugFrameGeometry;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemDraw;
import net.grug.minecraft.grug.GrugLiquidDraw;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugModelDraw;
import net.grug.minecraft.grug.GrugRenderBounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * Draws what a grug block entity's {@code render_frame()} drew, on top of the chunk geometry, once
 * per frame.
 *
 * <p>The block's own shape is baked into its chunk's geometry by {@code render()}, which is built
 * once per rebuild and does not change with the camera or between ticks. A part that turns to face
 * the player, as BuildCraft's travelling items do, cannot go there, so it is drawn here instead,
 * through the block entity renderer this version draws its own block entities with. The pose stack
 * is already at the block entity and relative to the camera, which is where the frame pass's
 * block-local draws start from.
 *
 * <p>The stack is drawn the way this version draws a dropped item: a block through the item
 * renderer's own model, which is the block's inventory model, and anything else as the item's icon
 * on one flat quad turned to face the camera. The reference's size and lift are applied here so the
 * port reads the same on every loader. A model the script drew with {@code draw_model} is drawn
 * here too, at the block entity the pose stack is already at, which is where this version's own
 * block entity renderers draw their boxes and where the vertices stay beside the block instead of
 * at its place in the world. The vertex light is the light at the block entity, which is what the
 * reference's lighting off leaves applied: BuildCraft disables GL lighting around the item loop but
 * the tile entity renderer's lightmap still darkens the pipe's items.
 *
 * <p>Excluded from coverage because the class carries {@link GrugGenerated}: it draws into the
 * game's renderer. What it draws is decided by core's {@code GrugItemDraw}, which is measured
 * there, and by the screenshot tests.
 */
@GrugGenerated(
        "draws during the game's frame, so it is coupled to the renderer rather than to grug")
public class GrugBlockEntityRenderer implements BlockEntityRenderer<GrugBlockEntity> {

    /**
     * Whether the game draws this block entity outside its own section's visibility, which a block
     * that declared {@code set_frame_render_bounds} asks for: the volume its {@code
     * render_bounds()} declares may be in view while the block that draws it is not (#2453). The
     * game adds such a block entity to its global list, which it tests against {@link
     * GrugBlockEntity#getRenderBoundingBox()} on every frame instead of skipping a section that is
     * out of view.
     */
    @Override
    public boolean shouldRenderOffScreen(GrugBlockEntity blockEntity) {
        return blockEntity.getBlockState().getBlock() instanceof GrugBlock grugBlock
                && grugBlock.drawsFrameRenderBounds();
    }

    /**
     * Whether the game draws this block entity at all, which for a block that declared {@code
     * set_frame_render_bounds} is the declared volume's question rather than the block's own
     * distance from the camera.
     *
     * <p>The game's answer drops a block entity whose block centre is 64 blocks or more from the
     * camera, a distance measured from the block's own single-block volume. A block that declared
     * frame render bounds is culled on the union {@code render_bounds()} returned instead, through
     * {@link GrugBlockEntity#getRenderBoundingBox()}, and that volume can be in view while the
     * block that draws it stands far outside it: BuildCraft's land mark draws its laser volume from
     * a mark behind the camera (#2453), and a machine's frame can reach a player who walked away.
     * Applying the distance gate as well would drop a pass the game's frustum cull had just asked
     * for, so it is bypassed only for a block that declared a volume (#3055). What the pass draws
     * is still culled on that volume, and a declaration of nothing never runs it. A block that
     * declared no bounds keeps the game's own answer.
     */
    @Override
    public boolean shouldRender(GrugBlockEntity blockEntity, Vec3 cameraPos) {
        BlockState state = blockEntity.getBlockState();
        if (state.getBlock() instanceof GrugBlock grugBlock && grugBlock.drawsFrameRenderBounds()) {
            return true;
        }
        return BlockEntityRenderer.super.shouldRender(blockEntity, cameraPos);
    }

    @Override
    public void render(
            GrugBlockEntity blockEntity,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            int packedOverlay) {
        BlockState state = blockEntity.getBlockState();
        if (!(state.getBlock() instanceof GrugBlock grugBlock)
                || !grugBlock.drawsCustomGeometry()) {
            return;
        }

        // The camera is already interpolated for this frame, so its yaw is the direction the
        // player looks in without the partial tick being applied again here.
        float yaw = Minecraft.getInstance().gameRenderer.getMainCamera().getYRot();
        GrugFrameGeometry geometry;
        if (grugBlock.drawsFrameRenderBounds()) {
            // The game culled this entity on the declared volume through getRenderBoundingBox(),
            // whose declaration core kept for this pass, so render_bounds() is asked once this
            // frame and the cull and the pass read the same answer. The view here only enforces
            // that a declaration of nothing draws nothing: a union that is empty never runs the
            // frame pass.
            BlockPos pos = blockEntity.getBlockPos();
            geometry =
                    GrugBlockGeometry.drawFrame(
                            blockEntity.getGrugEntityHandle(),
                            blockEntity,
                            blockEntity.getBoundsFnId(),
                            blockEntity.getFrameRenderFnId(),
                            partialTick,
                            yaw,
                            pos.getX(),
                            pos.getY(),
                            pos.getZ(),
                            GrugRenderBounds.View.EVERYTHING);
        } else {
            geometry =
                    GrugBlockGeometry.drawFrame(
                            blockEntity.getGrugEntityHandle(),
                            blockEntity.getFrameRenderFnId(),
                            partialTick,
                            yaw);
        }
        if (geometry.draws().isEmpty()) return;

        for (GrugFrameDraw draw : geometry.draws()) {
            if (draw instanceof GrugModelDraw model) {
                GrugBakedModel.drawInFrame(model, poseStack, buffer, packedLight);
            } else if (draw instanceof GrugItemDraw item) {
                drawItem(blockEntity, item, poseStack, buffer, packedLight, yaw);
            } else if (draw instanceof GrugLiquidDraw liquid) {
                drawLiquid(blockEntity, liquid, poseStack, buffer);
            } else if (draw instanceof GrugBoxDraw box) {
                drawBox(blockEntity, box, poseStack, buffer);
            }
        }
    }

    /**
     * Draws one stack, at the pose stack's current block entity, the way this version draws a
     * dropped item.
     */
    private void drawItem(
            GrugBlockEntity blockEntity,
            GrugItemDraw draw,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            float yaw) {
        // A mod may name a block rather than its item. This version's lookup always answers with
        // the item, but a block is accepted and drawn as its item form rather than ignored.
        ItemStack stack;
        if (draw.item() instanceof net.minecraft.world.item.Item item) {
            stack = new ItemStack(item, 1);
        } else if (draw.item() instanceof net.minecraft.world.level.block.Block block) {
            stack = new ItemStack(block.asItem(), 1);
        } else {
            return;
        }
        stack.setDamageValue(draw.damage());

        int copies = draw.copies();
        if (copies == 0) return;

        if (stack.getItem() instanceof BlockItem) {
            double lift = 0.25;
            double scale = 0.25;
            poseStack.pushPose();
            poseStack.translate(draw.x(), draw.y() + lift, draw.z());
            poseStack.scale((float) scale, (float) scale, (float) scale);
            for (int copy = 0; copy < copies; copy++) {
                poseStack.pushPose();
                if (copy > 0) {
                    double[] scatter = GrugItemDraw.scatter(copy);
                    // The reference scatters a block inside the already-scaled matrix, so the
                    // divide by the scale is what makes every block move the same distance on
                    // screen whatever its size.
                    poseStack.translate(
                            scatter[0] * 0.2 / scale,
                            scatter[1] * 0.2 / scale,
                            scatter[2] * 0.2 / scale);
                }
                Minecraft.getInstance()
                        .getItemRenderer()
                        .renderStatic(
                                stack,
                                ItemDisplayContext.NONE,
                                packedLight,
                                OverlayTexture.NO_OVERLAY,
                                poseStack,
                                buffer,
                                blockEntity.getLevel(),
                                0);
                poseStack.popPose();
            }
            poseStack.popPose();
            return;
        }

        double lift = 0.1;
        double scale = 0.5;
        ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
        BakedModel model = itemRenderer.getModel(stack, blockEntity.getLevel(), null, 0);
        TextureAtlasSprite sprite = model.getParticleIcon();
        VertexConsumer vertices = buffer.getBuffer(RenderType.entityCutout(sprite.atlasLocation()));

        poseStack.pushPose();
        poseStack.translate(draw.x(), draw.y() + lift, draw.z());
        poseStack.scale((float) scale, (float) scale, (float) scale);
        for (int copy = 0; copy < copies; copy++) {
            poseStack.pushPose();
            if (copy > 0) {
                double[] scatter = GrugItemDraw.scatter(copy);
                poseStack.translate(scatter[0] * 0.3, scatter[1] * 0.3, scatter[2] * 0.3);
            }
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
            PoseStack.Pose pose = poseStack.last();
            vertex(vertices, pose, packedLight, -0.5F, -0.25F, sprite.getU0(), sprite.getV1());
            vertex(vertices, pose, packedLight, 0.5F, -0.25F, sprite.getU1(), sprite.getV1());
            vertex(vertices, pose, packedLight, 0.5F, 0.75F, sprite.getU1(), sprite.getV0());
            vertex(vertices, pose, packedLight, -0.5F, 0.75F, sprite.getU0(), sprite.getV0());
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    /** One corner of the sprite's quad, at the block entity's light, front towards positive z. */
    private static void vertex(
            VertexConsumer vertices,
            PoseStack.Pose pose,
            int packedLight,
            float x,
            float y,
            float u,
            float v) {
        vertices.vertex(pose, x, y, 0.0F)
                .color(255, 255, 255, 255)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight)
                .normal(0.0F, 0.0F, 1.0F)
                .endVertex();
    }

    /** The draw_box textures already reported as not being in the block atlas. */
    private static final Set<String> BOX_REPORTED = new HashSet<>();

    /**
     * Draws the box a frame recorded with {@code draw_box}, the way the reference's {@code
     * RenderEntityBlock} draws an {@code EntityBlock}: split into the unit cubes it covers, each
     * cube showing the part of the image its fraction covers on each axis, every face taking the
     * game's own shade for its direction times the light of the cube's own world cell.
     *
     * <p>The reference draws each cube from its own minimum corner and repeats the whole image once
     * per block, so a shaft half a block across shows half the tile across and a whole tile per
     * block of height. The light comes from the cell the cube starts in, which is the block's
     * position plus the box's minimum corner, floored, plus the cube's index along the axis. Its
     * {@code f4} floor is the same cell's brightness on every face of the cube, because the
     * renderer is called once per cube.
     *
     * <p>The texture is one the mod ships under its {@code textures/block}, which this version's
     * resource pack stitches into the block atlas, so the box is drawn from that stitched sprite,
     * with the sprite's own bounds and the same 0.01 of a texel pulled off the larger edge.
     */
    private static void drawBox(
            GrugBlockEntity blockEntity,
            GrugBoxDraw draw,
            PoseStack poseStack,
            MultiBufferSource buffer) {
        Level level = blockEntity.getLevel();
        if (level == null) return;
        TextureAtlasSprite sprite = boxSprite(draw.texture());
        if (sprite == null) return;

        int cubesX = draw.cubesX();
        int cubesY = draw.cubesY();
        int cubesZ = draw.cubesZ();
        if (cubesX == 0 || cubesY == 0 || cubesZ == 0) return;

        double x1 = draw.x1();
        double y1 = draw.y1();
        double z1 = draw.z1();
        double sizeX = draw.x2() - x1;
        double sizeY = draw.y2() - y1;
        double sizeZ = draw.z2() - z1;

        BlockPos base = blockEntity.getBlockPos();
        int cellX = base.getX() + (int) Math.floor(x1);
        int cellY = base.getY() + (int) Math.floor(y1);
        int cellZ = base.getZ() + (int) Math.floor(z1);

        float u0 = sprite.getU0();
        float v0 = sprite.getV0();
        float spanU = sprite.getU1() - u0;
        float spanV = sprite.getV1() - v0;

        VertexConsumer vertices =
                buffer.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose pose = poseStack.last();
        for (int ix = 0; ix < cubesX; ix++) {
            double lx = x1 + ix;
            double hx = lx + Math.min(1.0, sizeX - ix);
            double fx = Math.min(1.0, sizeX - ix);
            for (int iy = 0; iy < cubesY; iy++) {
                double ly = y1 + iy;
                double hy = ly + Math.min(1.0, sizeY - iy);
                double fy = Math.min(1.0, sizeY - iy);
                for (int iz = 0; iz < cubesZ; iz++) {
                    double lz = z1 + iz;
                    double hz = lz + Math.min(1.0, sizeZ - iz);
                    double fz = Math.min(1.0, sizeZ - iz);
                    int light =
                            LevelRenderer.getLightColor(
                                    level, new BlockPos(cellX + ix, cellY + iy, cellZ + iz));

                    // The reference's own coordinates for a cube: min 0 and max the cube's
                    // fraction on each axis, with the larger edge pulled in 0.01 of a texel.
                    float ux = u0 + (float) ((fx * 16.0 - 0.01) / 16.0) * spanU;
                    float uz = u0 + (float) ((fz * 16.0 - 0.01) / 16.0) * spanU;
                    float vy = v0 + (float) ((fy * 16.0 - 0.01) / 16.0) * spanV;
                    float vz = v0 + (float) ((fz * 16.0 - 0.01) / 16.0) * spanV;

                    boxVertex(
                            vertices,
                            pose,
                            SHADE[0],
                            light,
                            (float) lx,
                            (float) ly,
                            (float) hz,
                            u0,
                            vz);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[0],
                            light,
                            (float) lx,
                            (float) ly,
                            (float) lz,
                            u0,
                            v0);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[0],
                            light,
                            (float) hx,
                            (float) ly,
                            (float) lz,
                            ux,
                            v0);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[0],
                            light,
                            (float) hx,
                            (float) ly,
                            (float) hz,
                            ux,
                            vz);

                    boxVertex(
                            vertices,
                            pose,
                            SHADE[1],
                            light,
                            (float) hx,
                            (float) hy,
                            (float) hz,
                            ux,
                            vz);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[1],
                            light,
                            (float) hx,
                            (float) hy,
                            (float) lz,
                            ux,
                            v0);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[1],
                            light,
                            (float) lx,
                            (float) hy,
                            (float) lz,
                            u0,
                            v0);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[1],
                            light,
                            (float) lx,
                            (float) hy,
                            (float) hz,
                            u0,
                            vz);

                    boxVertex(
                            vertices,
                            pose,
                            SHADE[2],
                            light,
                            (float) lx,
                            (float) hy,
                            (float) lz,
                            ux,
                            v0);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[2],
                            light,
                            (float) hx,
                            (float) hy,
                            (float) lz,
                            u0,
                            v0);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[2],
                            light,
                            (float) hx,
                            (float) ly,
                            (float) lz,
                            u0,
                            vy);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[2],
                            light,
                            (float) lx,
                            (float) ly,
                            (float) lz,
                            ux,
                            vy);

                    // The reference's west face reads the image along +x where the east face
                    // reads it along -x, so this tile is not mirrored.
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[3],
                            light,
                            (float) lx,
                            (float) hy,
                            (float) hz,
                            u0,
                            v0);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[3],
                            light,
                            (float) lx,
                            (float) ly,
                            (float) hz,
                            u0,
                            vy);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[3],
                            light,
                            (float) hx,
                            (float) ly,
                            (float) hz,
                            ux,
                            vy);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[3],
                            light,
                            (float) hx,
                            (float) hy,
                            (float) hz,
                            ux,
                            v0);

                    boxVertex(
                            vertices,
                            pose,
                            SHADE[4],
                            light,
                            (float) lx,
                            (float) hy,
                            (float) hz,
                            uz,
                            v0);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[4],
                            light,
                            (float) lx,
                            (float) hy,
                            (float) lz,
                            u0,
                            v0);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[4],
                            light,
                            (float) lx,
                            (float) ly,
                            (float) lz,
                            u0,
                            vy);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[4],
                            light,
                            (float) lx,
                            (float) ly,
                            (float) hz,
                            uz,
                            vy);

                    boxVertex(
                            vertices,
                            pose,
                            SHADE[5],
                            light,
                            (float) hx,
                            (float) ly,
                            (float) hz,
                            u0,
                            vy);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[5],
                            light,
                            (float) hx,
                            (float) ly,
                            (float) lz,
                            uz,
                            vy);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[5],
                            light,
                            (float) hx,
                            (float) hy,
                            (float) lz,
                            uz,
                            v0);
                    boxVertex(
                            vertices,
                            pose,
                            SHADE[5],
                            light,
                            (float) hx,
                            (float) hy,
                            (float) hz,
                            u0,
                            v0);
                }
            }
        }
    }

    /** The game's shade per side, from the block renderer: 0 down, 1 up, 2 north ... 5 east. */
    private static final float[] SHADE = {0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F};

    /** One corner of a box, shaded by its face and lit by its cube's own cell. */
    private static void boxVertex(
            VertexConsumer vertices,
            PoseStack.Pose pose,
            float side,
            int light,
            float x,
            float y,
            float z,
            float u,
            float v) {
        int colour = Math.round(side * 255.0F);
        vertices.vertex(pose, x, y, z)
                .color(colour, colour, colour, 255)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    /**
     * The block atlas sprite of a {@code draw_box} texture, or null when the path is not a PNG
     * under a mod's {@code textures/block}, which is the tree this version stitches into the atlas.
     */
    private static TextureAtlasSprite boxSprite(String texture) {
        String path = texture.replace('\\', '/');
        int assets = path.indexOf("/assets/");
        int slash = assets < 0 ? -1 : path.indexOf('/', assets + "/assets/".length());
        if (assets <= 0 || slash < 0) {
            reportBoxTexture(texture);
            return null;
        }
        String namespace = path.substring(assets + "/assets/".length(), slash);
        String resource = path.substring(slash + 1);
        int dot = resource.lastIndexOf('.');
        if (!resource.startsWith("textures/block/") || dot < 0) {
            reportBoxTexture(texture);
            return null;
        }
        String spritePath = resource.substring("textures/".length(), dot);
        ResourceLocation location = new ResourceLocation(namespace, spritePath);
        TextureAtlasSprite sprite =
                Minecraft.getInstance()
                        .getModelManager()
                        .getAtlas(InventoryMenu.BLOCK_ATLAS)
                        .getSprite(location);
        // The atlas answers a name it does not know with the missing texture, so a box would draw
        // that picture rather than nothing. The reference's own box names a file it ships, and a
        // missing one is a mod-tree defect like any other texture nothing provides.
        if (!sprite.contents().name().equals(location)) {
            reportMissingBoxSprite(texture, location);
            return null;
        }
        return sprite;
    }

    /** Reports a draw_box texture whose path is outside a mod's textures/block, once per path. */
    private static void reportBoxTexture(String texture) {
        if (BOX_REPORTED.add(texture)) {
            GrugModTreeDefect.report(
                    "The texture "
                            + texture
                            + " is not under a mod's textures/block, so this version's block"
                            + " atlas does not stitch it.");
        }
    }

    /**
     * Reports a draw_box texture under textures/block that this version's block atlas does not
     * stitch, once per path.
     *
     * <p>The atlas answers a name it does not know with the missing-texture sprite, so a path that
     * is correct but matches no stitched file has to be told apart from one that is not under the
     * tree at all. The path is right and the sprite is missing, and the report says which.
     */
    private static void reportMissingBoxSprite(String texture, ResourceLocation location) {
        if (BOX_REPORTED.add(texture)) {
            GrugModTreeDefect.report(
                    "The texture "
                            + texture
                            + " names the sprite "
                            + location
                            + ", which this version's block atlas does not stitch.");
        }
    }

    /**
     * Draws the liquid a frame recorded as a box, with the still liquid's own block atlas sprite,
     * the way the reference's {@code RenderEntityBlock} draws a tank's column: every face of the
     * box drawn, unlit, from the liquid's own texture rather than a texture the mod ships.
     *
     * <p>A liquid this version has no still sprite for, such as BuildCraft's oil, draws nothing
     * rather than a box in another liquid's colours.
     */
    private static void drawLiquid(
            GrugBlockEntity blockEntity,
            GrugLiquidDraw draw,
            PoseStack poseStack,
            MultiBufferSource buffer) {
        TextureAtlasSprite sprite = stillSprite(draw.liquid());
        if (sprite == null) return;

        // This version's still water is a grey sprite that the game tints with the biome's water
        // colour, while the reference draws the already blue still texture of 1.2.5, so the tank
        // tints water the way a water block is tinted and leaves every other liquid as it is.
        int rgb = 0xFFFFFF;
        if ("minecraft:water".equals(draw.liquid()) && blockEntity.getLevel() != null) {
            rgb =
                    BiomeColors.getAverageWaterColor(
                            blockEntity.getLevel(), blockEntity.getBlockPos());
        }

        VertexConsumer vertices = buffer.getBuffer(RenderType.translucent());
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();

        poseStack.pushPose();
        poseStack.translate(draw.x1(), draw.y1(), draw.z1());
        PoseStack.Pose pose = poseStack.last();

        float x1 = 0.0F;
        float y1 = 0.0F;
        float z1 = 0.0F;
        float x2 = (float) (draw.x2() - draw.x1());
        float y2 = (float) (draw.y2() - draw.y1());
        float z2 = (float) (draw.z2() - draw.z1());

        // RenderEntityBlock maps the box's own extent onto the sprite's sub-rectangle rather
        // than stretching the whole tile across it: a column 0.135 to 0.865 across shows the
        // sprite's columns 2.16 to 13.84, with 0.01 of a texel off the larger edge the way
        // RenderBlocks does, so every texel lands where the reference puts it.
        float spanU = u1 - u0;
        float spanV = v1 - v0;
        float bx1 = (float) draw.x1();
        float by1 = (float) draw.y1();
        float bz1 = (float) draw.z1();
        float bx2 = (float) draw.x2();
        float by2 = (float) draw.y2();
        float bz2 = (float) draw.z2();
        float uX1 = u0 + bx1 * spanU;
        float uX2 = u0 + (bx2 - 0.01F / 16.0F) * spanU;
        float uZ1 = u0 + bz1 * spanU;
        float uZ2 = u0 + (bz2 - 0.01F / 16.0F) * spanU;
        float vY1 = v0 + by1 * spanV;
        float vY2 = v0 + (by2 - 0.01F / 16.0F) * spanV;
        float vZ1 = v0 + bz1 * spanV;
        float vZ2 = v0 + (bz2 - 0.01F / 16.0F) * spanV;

        // Every face of the box is drawn, including the inward ones, because the column is seen
        // through the tank's own glass faces and the reference's box renderer draws all six. The
        // six faces keep RenderEntityBlock's own order and corner and UV mapping, including the
        // faces that are mirrored against the world axes.
        liquidVertex(vertices, pose, rgb, x1, y1, z2, uX1, vZ2);
        liquidVertex(vertices, pose, rgb, x1, y1, z1, uX1, vZ1);
        liquidVertex(vertices, pose, rgb, x2, y1, z1, uX2, vZ1);
        liquidVertex(vertices, pose, rgb, x2, y1, z2, uX2, vZ2);

        liquidVertex(vertices, pose, rgb, x2, y2, z2, uX2, vZ2);
        liquidVertex(vertices, pose, rgb, x2, y2, z1, uX2, vZ1);
        liquidVertex(vertices, pose, rgb, x1, y2, z1, uX1, vZ1);
        liquidVertex(vertices, pose, rgb, x1, y2, z2, uX1, vZ2);

        liquidVertex(vertices, pose, rgb, x1, y2, z1, uX2, vY1);
        liquidVertex(vertices, pose, rgb, x2, y2, z1, uX1, vY1);
        liquidVertex(vertices, pose, rgb, x2, y1, z1, uX1, vY2);
        liquidVertex(vertices, pose, rgb, x1, y1, z1, uX2, vY2);

        liquidVertex(vertices, pose, rgb, x1, y2, z2, uX1, vY1);
        liquidVertex(vertices, pose, rgb, x1, y1, z2, uX1, vY2);
        liquidVertex(vertices, pose, rgb, x2, y1, z2, uX2, vY2);
        liquidVertex(vertices, pose, rgb, x2, y2, z2, uX2, vY1);

        liquidVertex(vertices, pose, rgb, x1, y2, z2, uZ2, vY1);
        liquidVertex(vertices, pose, rgb, x1, y2, z1, uZ1, vY1);
        liquidVertex(vertices, pose, rgb, x1, y1, z1, uZ1, vY2);
        liquidVertex(vertices, pose, rgb, x1, y1, z2, uZ2, vY2);

        liquidVertex(vertices, pose, rgb, x2, y1, z2, uZ1, vY2);
        liquidVertex(vertices, pose, rgb, x2, y1, z1, uZ2, vY2);
        liquidVertex(vertices, pose, rgb, x2, y2, z1, uZ2, vY1);
        liquidVertex(vertices, pose, rgb, x2, y2, z2, uZ1, vY1);

        poseStack.popPose();
    }

    /**
     * One corner of a liquid box, at the block atlas, the liquid's colour and the full brightness
     * the reference draws a liquid at, since it turns GL lighting off around its column.
     */
    private static void liquidVertex(
            VertexConsumer vertices,
            PoseStack.Pose pose,
            int rgb,
            float x,
            float y,
            float z,
            float u,
            float v) {
        vertices.vertex(pose, x, y, z)
                .color((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, 255)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    /**
     * The block atlas sprite of a still liquid, or null for a liquid this version does not have.
     * The sprite names the still frame, which is what the reference's tank column is drawn with.
     */
    private static TextureAtlasSprite stillSprite(String liquid) {
        String path;
        if ("minecraft:water".equals(liquid)) {
            path = "block/water_still";
        } else if ("minecraft:lava".equals(liquid)) {
            path = "block/lava_still";
        } else {
            return null;
        }
        return Minecraft.getInstance()
                .getModelManager()
                .getAtlas(InventoryMenu.BLOCK_ATLAS)
                .getSprite(new ResourceLocation("minecraft", path));
    }
}
