package net.grug.minecraft.grug;

/** A box a render pass recorded with draw_block_box, drawn with another block's textures. */
public final class GrugBlockBox {
    private final Object block;
    private final int damage;
    private final GrugBox box;

    public GrugBlockBox(Object block, int damage, GrugBox box) {
        this.block = block;
        this.damage = damage;
        this.box = box;
    }

    /** The loader's own block object. */
    public Object block() {
        return block;
    }

    public int damage() {
        return damage;
    }

    public GrugBox box() {
        return box;
    }
}
