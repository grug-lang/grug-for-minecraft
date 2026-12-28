package net.grug.minecraft.ornithe.item;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.grug.GrugItemUse;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * A grug item with what its {@code init()} declared. A tool answers with the game's own tool of its
 * class and tier, so it mines, harvests and wears as this version's tools do (#2439).
 */
public class GrugDeclaredItem extends GrugItem {
    private final GrugItemData data;

    public GrugDeclaredItem(int id, long itemFileId, GrugItemData data) {
        super(id, itemFileId);
        this.data = data;
        this.maxStackSize = data.maxStackSize();
        if (data.durability > 0) {
            this.maxDamage = data.durability;
        }
        if (data.toolClass != null) {
            this.handheld = true;
        }
    }

    /** Whether the item declared a durability, so it spends uses. */
    public boolean wears() {
        return data.durability > 0;
    }

    /** The tool class the item declared, or null. */
    public String toolClass() {
        return data.toolClass;
    }

    /** The game's wood, stone, iron or diamond tool of a class. */
    private Item vanilla(String toolClass) {
        Item[] tiers;
        if (toolClass.equals("axe")) {
            tiers = new Item[] {Item.WOODEN_AXE, Item.STONE_AXE, Item.IRON_AXE, Item.DIAMOND_AXE};
        } else if (toolClass.equals("shovel")) {
            tiers =
                    new Item[] {
                        Item.WOODEN_SHOVEL, Item.STONE_SHOVEL, Item.IRON_SHOVEL, Item.DIAMOND_SHOVEL
                    };
        } else if (toolClass.equals("hoe")) {
            tiers = new Item[] {Item.WOODEN_HOE, Item.STONE_HOE, Item.IRON_HOE, Item.DIAMOND_HOE};
        } else if (toolClass.equals("sword")) {
            tiers =
                    new Item[] {
                        Item.WOODEN_SWORD, Item.STONE_SWORD, Item.IRON_SWORD, Item.DIAMOND_SWORD
                    };
        } else {
            tiers =
                    new Item[] {
                        Item.WOODEN_PICKAXE,
                        Item.STONE_PICKAXE,
                        Item.IRON_PICKAXE,
                        Item.DIAMOND_PICKAXE
                    };
        }
        return tiers[data.tier()];
    }

    @Override
    public float getMiningSpeed(ItemStack stack, Block block) {
        return data.toolClass == null
                ? super.getMiningSpeed(stack, block)
                : data.miningSpeed(vanilla(data.toolClass).getMiningSpeed(stack, block));
    }

    @Override
    public boolean canMineBlock(Block block) {
        return data.toolClass == null
                ? super.canMineBlock(block)
                : vanilla(data.toolClass).canMineBlock(block);
    }

    @Override
    public int getAttackDamage(Entity target) {
        return data.attackDamage != null ? data.attackDamage : super.getAttackDamage(target);
    }

    @Override
    public void mineBlock(ItemStack stack, int blockId, int x, int y, int z) {
        if (data.toolClass != null) {
            vanilla(data.wearClass()).mineBlock(stack, blockId, x, y, z);
        }
    }

    /** A client's hit, which runs after the game dealt the item's damage. */
    @Override
    public void attack(ItemStack stack, MobEntity target) {
        hit(stack, target, (PlayerEntity) GrugCore.getAdapter().testPlayer());
        if (data.toolClass != null) {
            vanilla(data.wearClass()).attack(stack, target);
        }
    }

    /** The damage a hit with this item deals where the game's own answer is not there. */
    public int declaredAttackDamage() {
        return data.attackDamage != null ? data.attackDamage : 1;
    }

    /** Runs the item's {@code hit_entity} export. */
    public void hit(ItemStack stack, MobEntity target, PlayerEntity player) {
        GrugItemUse.hit(itemFileId, GrugCore.getAdapter().getLevel(), target, player, stack);
    }
}
