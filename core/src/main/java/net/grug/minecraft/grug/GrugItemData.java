package net.grug.minecraft.grug;

public class GrugItemData {
    public final String id;

    /** The most items one stack holds, which {@code ItemInitContext.set_max_stack} declares. */
    public int maxStack = 64;

    public GrugItemData(String id) {
        this.id = id;
    }
}
