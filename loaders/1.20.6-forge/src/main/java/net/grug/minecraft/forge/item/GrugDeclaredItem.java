package net.grug.minecraft.forge.item;

import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.grug.GrugItemUse;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A grug item with what its {@code properties()} declared. A tool answers with the game's own tool
 * of its class and tier, so it mines, harvests and wears as this version's tools do (#2439).
 */
public class GrugDeclaredItem extends Item {
    private final GrugItemData data;
    private final long itemFileId;

    private GrugDeclaredItem(Properties properties, GrugItemData data, long itemFileId) {
        super(properties);
        this.data = data;
        this.itemFileId = itemFileId;
    }

    /** This version takes the stack size, the durability and the damage at construction. */
    public static GrugDeclaredItem create(GrugItemData data, long itemFileId) {
        Properties properties = new Properties();
        if (data.durability > 0) {
            properties.durability(data.durability);
        } else {
            properties.stacksTo(data.maxStackSize());
        }
        if (data.attackDamage != null) {
            // The modifier adds to the player's own damage of one half heart.
            properties.attributes(
                    ItemAttributeModifiers.builder()
                            .add(
                                    Attributes.ATTACK_DAMAGE,
                                    new AttributeModifier(
                                            BASE_ATTACK_DAMAGE_UUID,
                                            "Weapon modifier",
                                            data.attackDamage - 1,
                                            AttributeModifier.Operation.ADD_VALUE),
                                    EquipmentSlotGroup.MAINHAND)
                            .build());
        }
        return new GrugDeclaredItem(properties, data, itemFileId);
    }

    /** The tool class the item declared, or null. */
    public String toolClass() {
        return data.toolClass;
    }

    /** The game's wood, stone, iron or diamond tool of a class. */
    private ItemStack vanilla(String toolClass) {
        Item[] tiers;
        if (toolClass.equals("axe")) {
            tiers =
                    new Item[] {
                        Items.WOODEN_AXE, Items.STONE_AXE, Items.IRON_AXE, Items.DIAMOND_AXE
                    };
        } else if (toolClass.equals("shovel")) {
            tiers =
                    new Item[] {
                        Items.WOODEN_SHOVEL,
                        Items.STONE_SHOVEL,
                        Items.IRON_SHOVEL,
                        Items.DIAMOND_SHOVEL
                    };
        } else if (toolClass.equals("hoe")) {
            tiers =
                    new Item[] {
                        Items.WOODEN_HOE, Items.STONE_HOE, Items.IRON_HOE, Items.DIAMOND_HOE
                    };
        } else if (toolClass.equals("sword")) {
            tiers =
                    new Item[] {
                        Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD, Items.DIAMOND_SWORD
                    };
        } else {
            tiers =
                    new Item[] {
                        Items.WOODEN_PICKAXE,
                        Items.STONE_PICKAXE,
                        Items.IRON_PICKAXE,
                        Items.DIAMOND_PICKAXE
                    };
        }
        return new ItemStack(tiers[data.tier()]);
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        return data.toolClass == null
                ? super.getDestroySpeed(stack, state)
                : data.miningSpeed(vanilla(data.toolClass).getDestroySpeed(state));
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return data.toolClass == null
                ? super.isCorrectToolForDrops(stack, state)
                : vanilla(data.toolClass).isCorrectToolForDrops(state);
    }

    @Override
    public boolean mineBlock(
            ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        if (data.toolClass != null && state.getDestroySpeed(level, pos) != 0.0F) {
            int uses = data.wearClass().equals("sword") ? 2 : 1;
            stack.hurtAndBreak(uses, miner, EquipmentSlot.MAINHAND);
        }
        return true;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (data.toolClass != null) {
            int uses = data.wearClass().equals("sword") ? 1 : 2;
            stack.hurtAndBreak(uses, attacker, EquipmentSlot.MAINHAND);
        }
        return true;
    }

    /** A click on a block runs the item's {@code use}, which keeps the game from placing it. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        BlockPos pos = context.getClickedPos();
        boolean ran =
                GrugItemUse.useOnBlock(
                        itemFileId,
                        context.getLevel(),
                        context.getPlayer(),
                        context.getItemInHand(),
                        pos.getX(),
                        pos.getY(),
                        pos.getZ(),
                        context.getClickedFace().get3DDataValue());
        return ran
                ? InteractionResult.sidedSuccess(context.getLevel().isClientSide)
                : InteractionResult.PASS;
    }

    /** A click at the air, whose held stack the export may have replaced. */
    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!GrugItemUse.useInAir(itemFileId, level, player, stack)) {
            return InteractionResultHolder.pass(stack);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
