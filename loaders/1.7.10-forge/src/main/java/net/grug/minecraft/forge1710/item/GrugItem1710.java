package net.grug.minecraft.forge1710.item;

import com.google.common.collect.Multimap;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.grug.GrugItemUse;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * An item backed by a grug item script, identified by the grug file id it was built from, with what
 * its {@code init()} declared. A tool answers with the game's own tool of its class and tier, so it
 * mines, harvests and wears as this version's tools do (#2439).
 */
@GrugGenerated("an item of the game's registry, built only inside a real game's boot")
public class GrugItem1710 extends Item {
    public final long itemFileId;
    private final GrugItemData data;

    /** {@code textureName} is stitched from the mods tree by GrugResourcePack on a client. */
    public GrugItem1710(long itemFileId, String textureName, GrugItemData data) {
        this.itemFileId = itemFileId;
        this.data = data;
        setTextureName(textureName);
        setMaxStackSize(data.maxStackSize());
        if (data.durability > 0) {
            setMaxDurability(data.durability);
        }
        if (data.toolClass != null) {
            setFull3D();
        }
    }

    public boolean wears() {
        return data.durability > 0;
    }

    public String toolClass() {
        return data.toolClass;
    }

    /** The game's wood, stone, iron or diamond tool of a class. */
    private Item vanilla(String toolClass) {
        Item[] tiers;
        if (toolClass.equals("axe")) {
            tiers =
                    new Item[] {
                        Items.wooden_axe, Items.stone_axe, Items.iron_axe, Items.diamond_axe
                    };
        } else if (toolClass.equals("shovel")) {
            tiers =
                    new Item[] {
                        Items.wooden_shovel,
                        Items.stone_shovel,
                        Items.iron_shovel,
                        Items.diamond_shovel
                    };
        } else if (toolClass.equals("hoe")) {
            tiers =
                    new Item[] {
                        Items.wooden_hoe, Items.stone_hoe, Items.iron_hoe, Items.diamond_hoe
                    };
        } else if (toolClass.equals("sword")) {
            tiers =
                    new Item[] {
                        Items.wooden_sword, Items.stone_sword, Items.iron_sword, Items.diamond_sword
                    };
        } else {
            tiers =
                    new Item[] {
                        Items.wooden_pickaxe,
                        Items.stone_pickaxe,
                        Items.iron_pickaxe,
                        Items.diamond_pickaxe
                    };
        }
        return tiers[data.tier()];
    }

    @Override
    public float getStrVsBlock(ItemStack stack, Block block) {
        return data.toolClass == null
                ? super.getStrVsBlock(stack, block)
                : data.miningSpeed(vanilla(data.toolClass).getStrVsBlock(stack, block));
    }

    @Override
    public boolean canItemHarvestBlock(Block block) {
        return data.toolClass == null
                ? super.canItemHarvestBlock(block)
                : vanilla(data.toolClass).canItemHarvestBlock(block);
    }

    @Override
    public boolean onBlockDestroyed(
            ItemStack stack,
            World world,
            Block block,
            int x,
            int y,
            int z,
            EntityLivingBase miner) {
        return data.toolClass != null
                && vanilla(data.wearClass()).onBlockDestroyed(stack, world, block, x, y, z, miner);
    }

    @Override
    public boolean hitEntity(ItemStack stack, EntityLivingBase target, EntityLivingBase attacker) {
        if (attacker instanceof EntityPlayer) {
            GrugItemUse.hit(itemFileId, attacker.worldObj, target, attacker, stack);
        }
        return data.toolClass != null
                && vanilla(data.wearClass()).hitEntity(stack, target, attacker);
    }

    @Override
    @SuppressWarnings("unchecked")
    public Multimap getItemAttributeModifiers() {
        Multimap modifiers = super.getItemAttributeModifiers();
        if (data.attackDamage != null) {
            // The player's own damage is 1, which the declared damage includes.
            modifiers.put(
                    SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
                    new AttributeModifier(
                            itemModifierUUID, "Tool modifier", data.attackDamage - 1.0, 0));
        }
        return modifiers;
    }

    /** Forge's bar under the icon, which a tooltip's bar takes the place of a tool's damage. */
    public boolean showDurabilityBar(ItemStack stack) {
        GrugStackViews1710.Answer answer = GrugStackViews1710.answer(stack);
        return answer != null && answer.tooltip.bar >= 0
                || data.durability > 0 && stack.getMetadata() > 0;
    }

    /** Forge asks how much of the bar is gone. */
    public double getDurabilityForDisplay(ItemStack stack) {
        GrugStackViews1710.Answer answer = GrugStackViews1710.answer(stack);
        if (answer != null && answer.tooltip.bar >= 0) return 1.0 - answer.tooltip.bar;
        return (double) stack.getMetadata() / stack.getMaxDurability();
    }

    /** A click on a block runs the item's {@code use}, which keeps the game from placing it. */
    @Override
    public boolean onItemUse(
            ItemStack stack,
            EntityPlayer player,
            World world,
            int x,
            int y,
            int z,
            int side,
            float hitX,
            float hitY,
            float hitZ) {
        // The server's run is the one that counts; the client's prediction leaves it alone.
        return !world.isRemote
                && (GrugItemUse.useOnBlock(itemFileId, world, player, stack, x, y, z, side)
                        || GrugPartPlacement.place(itemFileId, world, player, x, y, z, side));
    }

    /** A click at the air, whose held stack the export may have replaced. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) return stack;
        GrugItemUse.useInAir(itemFileId, world, player, stack);
        ItemStack held = player.inventory.getCurrentItem();
        return held == null ? stack : held;
    }
}
