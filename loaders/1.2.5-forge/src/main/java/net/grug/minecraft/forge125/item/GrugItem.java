package net.grug.minecraft.forge125.item;

import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.grug.GrugItemUse;
import net.minecraft.src.Block;
import net.minecraft.src.Entity;
import net.minecraft.src.EntityLiving;
import net.minecraft.src.EntityPlayer;
import net.minecraft.src.Item;
import net.minecraft.src.ItemStack;
import net.minecraft.src.World;

/**
 * A dynamic item backed by a grug item script, with what its {@code properties()} declared. A tool
 * answers with the game's own tool of its class and tier, so it mines, harvests and wears as this
 * version's tools do (#2439).
 *
 * <p>1.2.5 has no item registry object, so a {@code GrugItem} is identified by the grug file id it
 * was built from. The adapter scans {@code Item.itemsList} for these when resolving a grug item.
 */
public class GrugItem extends Item {
    public final long itemFileId;
    private final GrugItemData data;

    public GrugItem(int id, long itemFileId, GrugItemData data) {
        super(id);
        this.itemFileId = itemFileId;
        this.data = data;
        setMaxStackSize(data.maxStackSize());
        if (data.durability > 0) {
            setMaxDamage(data.durability);
        }
        if (data.toolClass != null) {
            setFull3D();
        }
    }

    /** The game's wood, stone, iron or diamond tool of a class. */
    private Item vanilla(String toolClass) {
        Item[] tiers;
        if (toolClass.equals("axe")) {
            tiers = new Item[] {axeWood, axeStone, axeSteel, axeDiamond};
        } else if (toolClass.equals("shovel")) {
            tiers = new Item[] {shovelWood, shovelStone, shovelSteel, shovelDiamond};
        } else if (toolClass.equals("hoe")) {
            tiers = new Item[] {hoeWood, hoeStone, hoeSteel, hoeDiamond};
        } else if (toolClass.equals("sword")) {
            tiers = new Item[] {swordWood, swordStone, swordSteel, swordDiamond};
        } else {
            tiers = new Item[] {pickaxeWood, pickaxeStone, pickaxeSteel, pickaxeDiamond};
        }
        return tiers[data.tier()];
    }

    @Override
    public float getStrVsBlock(ItemStack stack, Block block, int metadata) {
        return data.toolClass == null
                ? super.getStrVsBlock(stack, block, metadata)
                : data.miningSpeed(vanilla(data.toolClass).getStrVsBlock(stack, block, metadata));
    }

    @Override
    public boolean canHarvestBlock(Block block) {
        return data.toolClass == null
                ? super.canHarvestBlock(block)
                : vanilla(data.toolClass).canHarvestBlock(block);
    }

    @Override
    public boolean onBlockDestroyed(
            ItemStack stack, int blockId, int x, int y, int z, EntityLiving miner) {
        return data.toolClass != null
                && vanilla(data.wearClass()).onBlockDestroyed(stack, blockId, x, y, z, miner);
    }

    @Override
    public boolean hitEntity(ItemStack stack, EntityLiving target, EntityLiving attacker) {
        return data.toolClass != null
                && vanilla(data.wearClass()).hitEntity(stack, target, attacker);
    }

    @Override
    public int getDamageVsEntity(Entity target) {
        return data.attackDamage != null ? data.attackDamage : super.getDamageVsEntity(target);
    }

    /** A click on a block runs the item's {@code use}, which keeps the game from placing it. */
    @Override
    public boolean onItemUse(
            ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side) {
        return GrugItemUse.useOnBlock(itemFileId, world, player, stack, x, y, z, side);
    }

    /** A click at the air, whose held stack the export may have replaced. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        GrugItemUse.useInAir(itemFileId, world, player, stack);
        ItemStack held = player.inventory.getCurrentItem();
        return held == null ? stack : held;
    }
}
