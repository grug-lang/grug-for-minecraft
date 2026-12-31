package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.GrugStackData;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives a stack the data id and name these versions have no NBT for (#2439). */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(ItemStack.class)
public abstract class ItemStackDataMixin implements GrugStackData {
    @Unique private String grug$dataId;

    @Unique private String grug$customName;

    @Override
    public String grug$dataId() {
        return grug$dataId;
    }

    @Override
    public void grug$setDataId(String id) {
        grug$dataId = id;
    }

    @Override
    public String grug$customName() {
        return grug$customName;
    }

    @Override
    public void grug$setCustomName(String name) {
        grug$customName = name;
    }

    @Inject(method = "copy", at = @At("RETURN"))
    private void grug$copy(CallbackInfoReturnable<ItemStack> cir) {
        GrugStackData.copy((ItemStack) (Object) this, cir.getReturnValue());
    }

    // The a0.2.1 server's stack has no split, so there is nothing to inject into there.
    @Inject(method = "split", at = @At("RETURN"), require = 0)
    private void grug$split(int amount, CallbackInfoReturnable<ItemStack> cir) {
        GrugStackData.copy((ItemStack) (Object) this, cir.getReturnValue());
    }

    @Inject(method = "writeNbt", at = @At("HEAD"))
    private void grug$write(NbtCompound nbt, CallbackInfoReturnable<NbtCompound> cir) {
        if (grug$dataId != null) {
            nbt.putString("GrugData", grug$dataId);
        }
        if (grug$customName != null) {
            nbt.putString("GrugName", grug$customName);
        }
    }

    @Inject(method = "readNbt", at = @At("RETURN"))
    private void grug$read(NbtCompound nbt, CallbackInfo ci) {
        grug$dataId = nbt.contains("GrugData") ? nbt.getString("GrugData") : null;
        grug$customName = nbt.contains("GrugName") ? nbt.getString("GrugName") : null;
    }
}
