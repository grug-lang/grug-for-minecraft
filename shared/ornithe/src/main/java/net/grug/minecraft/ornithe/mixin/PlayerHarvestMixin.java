package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugHarvest;
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.grug.minecraft.ornithe.item.GrugDeclaredItem;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PickaxeItem;
import net.minecraft.item.ShovelItem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A grug block that declared set_harvest_tool drops only for that tool class at that level. The
 * game asks the player before it drops a mined block's item, and these versions have no tool
 * classes, so a pickaxe's level is what the vanilla blocks it can mine say it is.
 */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(PlayerEntity.class)
public class PlayerHarvestMixin {
    @Inject(method = "canMineBlock", at = @At("HEAD"), cancellable = true)
    private void grugHarvestTool(Block block, CallbackInfoReturnable<Boolean> cir) {
        if (!(block instanceof GrugBlock)) return;
        GrugBlockData data =
                GrugDeclarations.blockDataByFileId.get(((GrugBlock) block).blockFileId);
        if (data.harvestTool == null) return;

        ItemStack stack = ((PlayerEntity) (Object) this).getItemInHand();
        Item held = stack == null ? null : stack.getItem();
        cir.setReturnValue(
                GrugHarvest.allows(
                        data,
                        toolClass(held),
                        level ->
                                level <= 3
                                        && held.canMineBlock(
                                                level == 3
                                                        ? Block.OBSIDIAN
                                                        : level == 2
                                                                ? Block.DIAMOND_ORE
                                                                : Block.IRON_ORE)));
    }

    private static String toolClass(Item held) {
        if (held instanceof PickaxeItem) return "pickaxe";
        if (held instanceof AxeItem) return "axe";
        if (held instanceof ShovelItem) return "shovel";
        return held instanceof GrugDeclaredItem ? ((GrugDeclaredItem) held).toolClass() : null;
    }
}
