package net.grug.minecraft.grug;

/**
 * What an item's script declared about it, and the decisions that follow from the declarations, so
 * every loader's item takes them from one place (#2439).
 */
public class GrugItemData {
    public final String id;

    /** Declared by set_max_stack: how many one stack holds, before a durability counts. */
    public int maxStack = 64;

    /** Declared by set_part_host: the block a click with this item places, or null. */
    public String partHost = null;

    /** Declared by set_dispenser_use: a dispenser uses the item instead of ejecting it. */
    public boolean dispenserUse = false;

    /** The data bags add_listed_stack answered, one for each extra creative list stack. */
    public final java.util.List<GrugStore> listedStacks = new java.util.ArrayList<>();

    /** Declared by set_durability: the uses before the stack is gone, or 0 for no wear. */
    public int durability = 0;

    /** The tool class declared by set_tool, or null for an item that mines nothing. */
    public String toolClass = null;

    /** The harvest level of {@link #toolClass}: 0 wood and gold, 1 stone, 2 iron, 3 diamond. */
    public int harvestLevel = 0;

    /** The speed {@link #toolClass} breaks the blocks of its class at. */
    public float toolSpeed = 1.0F;

    /** The half hearts one melee hit does, declared by set_attack_damage, or null. */
    public Integer attackDamage = null;

    public GrugItemData(String id) {
        this.id = id;
    }

    /** How many of the item one stack holds: an item with a durability stacks to 1. */
    public int maxStackSize() {
        return durability > 0 ? 1 : maxStack;
    }

    /**
     * The row of a loader's table of the game's own tools that stands for this item's harvest
     * level: 0 wood, 1 stone, 2 iron, 3 diamond.
     */
    public int tier() {
        return Math.max(0, Math.min(3, harvestLevel));
    }

    /**
     * The speed the item breaks a block at, given the speed the game's own tool of the same class
     * and tier breaks it at. A pickaxe, axe, shovel or hoe is faster than 1 exactly on the blocks
     * of its class. A sword is a little faster on every block, so it keeps the game's speed.
     */
    public float miningSpeed(float vanillaToolSpeed) {
        boolean ofItsClass =
                toolClass != null && !toolClass.equals("sword") && vanillaToolSpeed > 1.0F;
        return ofItsClass ? toolSpeed : vanillaToolSpeed;
    }

    /** The class of the game's own tool that this tool wears as: a sword, or any other tool. */
    public String wearClass() {
        return "sword".equals(toolClass) ? "sword" : "pickaxe";
    }
}
