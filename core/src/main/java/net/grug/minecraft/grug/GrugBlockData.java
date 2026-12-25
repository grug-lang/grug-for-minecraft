package net.grug.minecraft.grug;

public class GrugBlockData {
    public final String id;
    public String blockEntityString;

    public float hardness = 0.0f;

    /**
     * The explosion resistance as the game reports it, declared by set_explosion_resistance, or
     * null when the block never declared one: such a block keeps the resistance its hardness
     * implies, which is what set_hardness alone gives it on every loader.
     */
    public Float explosionResistance = null;

    /**
     * How much light the block emits, as the fraction of the game's 15 light levels that set_light
     * declares, where 0 is a block that emits none. Every loader but 1.20.6 stores that fraction as
     * the whole level it truncates to; 1.20.6 takes that level at registration.
     */
    public float light = 0.0f;

    public String material = "stone";

    /** The liquid this block is a still source of, or null, declared by set_liquid. */
    public String liquid = null;

    public int inventorySize = 0;

    /**
     * Whether the block draws its own geometry from its block entity's render function, declared by
     * set_custom_render or set_frame_render. When it does, the loader skips the model its
     * blockstate names.
     */
    public boolean customRender = false;

    /**
     * Whether all of that geometry is drawn per frame, declared by set_frame_render: the chunk mesh
     * holds nothing for this block and render() is not asked for.
     */
    public boolean frameRender = false;

    /**
     * Whether the block decides for itself when its frame pass runs, declared by
     * set_frame_render_bounds: every frame the engine asks its block entity's render_bounds() which
     * volumes the frame pass draws, and runs render_frame() only when one of them is in view. A
     * block without it keeps the rendered world's own answer, which is that the block entity is in
     * view exactly when its own block is.
     */
    public boolean frameRenderBounds = false;

    /**
     * Whether the block is not a full, opaque cube: it draws its own geometry without having
     * declared set_opaque_cube, or it is a liquid, which entities are inside of without
     * suffocating. The loaders take its opacity and its neighbours' face culling from this.
     */
    public boolean seeThrough() {
        return liquid != null || (customRender && !opaqueCube);
    }

    /**
     * Cleared before a hot reload's init() so it declares from scratch: a script that dropped its
     * set_block_entity, set_custom_render or set_liquid would otherwise keep what it declared.
     */
    public void forgetScriptDeclarations() {
        blockEntityString = null;
        customRender = false;
        flatLighting = false;
        hasShape = false;
        hasDisplayTick = false;
        liquid = null;
        slab = false;
        stairs = false;
        faceMetadata = false;
        harvestTool = null;
        harvestLevel = 0;
    }

    /**
     * Whether the chunk's geometry holds this block's shape, which a frame-only block has none of.
     */
    public boolean drawsChunkGeometry() {
        return customRender && !frameRender;
    }

    /**
     * Whether the custom geometry is drawn flat, declared by set_flat_lighting: no shade per side,
     * and the light at the block's own position on every face.
     */
    public boolean flatLighting = false;

    /**
     * Whether the block is a full, opaque cube even though it draws its own geometry, declared by
     * set_opaque_cube: it blocks light and hides the faces of the blocks beside it, the way a block
     * with a model does.
     */
    public boolean opaqueCube = false;

    /**
     * Whether the block's collision and selection boxes come from its shape export, declared by
     * set_shape. When it does, the loader asks the script for the boxes at a position rather than
     * using the full cube, which is what lets a shape follow its neighbours.
     */
    public boolean hasShape = false;

    /**
     * Whether the block's script exports display_tick, declared by set_display_tick. The game calls
     * a block's display tick for blocks sampled at random around the player, so only a block that
     * declared one is asked.
     */
    public boolean hasDisplayTick = false;

    /**
     * Whether breaking the block drops nothing at all, declared by set_drops_nothing. The game's
     * own drop rules would otherwise leave the block's own item, which is wrong for a block that
     * only exists as part of a structure, such as a frame a machine builds.
     */
    public boolean dropsNothing = false;

    /**
     * The tool class a player needs for the block to drop, declared by set_harvest_tool, or null
     * when the block never declared one and the game's own material rule applies.
     */
    public String harvestTool = null;

    /** The lowest harvest level of {@link #harvestTool} that makes the block drop. */
    public int harvestLevel = 0;

    /**
     * Whether a player's placement stores the clicked face in the block's metadata, declared by
     * set_face_metadata.
     */
    public boolean faceMetadata = false;

    /** Whether the block is a half block as the game's slabs are, declared by set_slab. */
    public boolean slab = false;

    /** Whether the block is a stair as the game's stairs are, declared by set_stairs. */
    public boolean stairs = false;

    /** Declared by set_replaceable: a placement may take this block's cell. */
    public boolean replaceable = false;

    /** Declared by set_untargetable: no crosshair ray hits the block. */
    public boolean untargetable = false;

    /** The data bags add_listed_stack answered, one for each extra creative list stack. */
    public final java.util.List<GrugStore> listedStacks = new java.util.ArrayList<>();

    public GrugBlockData(String id) {
        this.id = id;
    }
}
