package net.grug.minecraft.stationapi.item;

import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.grug.GrugItemUse;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.modificationstation.stationapi.api.template.item.TemplateItem;
import net.modificationstation.stationapi.api.util.Identifier;

/**
 * A grug item with what its {@code properties()} declared. A tool answers with the game's own tool
 * of its class and tier, so it mines, harvests and wears as this version's tools do (#2439).
 */
public class GrugItem extends TemplateItem {
    public final Identifier identifier;
    public long itemFileId;
    private final GrugItemData data;

    public GrugItem(Identifier identifier, long itemFileId, GrugItemData data) {
        super(identifier);
        this.identifier = identifier;
        this.itemFileId = itemFileId;
        this.data = data;
        setMaxCount(data.maxStackSize());
        if (data.durability > 0) {
            setMaxDamage(data.durability);
        }
        if (data.toolClass != null) {
            setHandheld();
        }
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
    public float getMiningSpeedMultiplier(ItemStack stack, Block block) {
        return data.toolClass == null
                ? super.getMiningSpeedMultiplier(stack, block)
                : data.miningSpeed(vanilla(data.toolClass).getMiningSpeedMultiplier(stack, block));
    }

    @Override
    public boolean isSuitableFor(Block block) {
        return data.toolClass == null
                ? super.isSuitableFor(block)
                : vanilla(data.toolClass).isSuitableFor(block);
    }

    @Override
    public boolean postMine(ItemStack stack, int blockId, int x, int y, int z, LivingEntity miner) {
        return data.toolClass != null
                && vanilla(data.wearClass()).postMine(stack, blockId, x, y, z, miner);
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        return data.toolClass != null && vanilla(data.wearClass()).postHit(stack, target, attacker);
    }

    @Override
    public int getAttackDamage(Entity target) {
        return data.attackDamage != null ? data.attackDamage : super.getAttackDamage(target);
    }

    /** A click on a block runs the item's {@code use}, which keeps the game from placing it. */
    @Override
    public boolean useOnBlock(
            ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int side) {
        return GrugItemUse.useOnBlock(itemFileId, world, player, stack, x, y, z, side);
    }

    /** A click at the air, whose held stack the export may have replaced. */
    @Override
    public ItemStack use(ItemStack stack, World world, PlayerEntity player) {
        GrugItemUse.useInAir(itemFileId, world, player, stack);
        ItemStack held = player.inventory.getSelectedItem();
        return held == null ? stack : held;
    }
}
