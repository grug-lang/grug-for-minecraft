package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.client.GrugItemViewDraw;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Draws the {@code tooltip()} of the slot under the pointer on a container screen. */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(InventoryMenuScreen.class)
public abstract class ItemTooltipMixin {

    @Shadow protected int backgroundWidth;

    @Shadow protected int backgroundHeight;

    @Shadow protected List<?> menuSlots;

    @Inject(method = "render", at = @At("TAIL"))
    private void grug$drawItemTooltip(int mouseX, int mouseY, float tickDelta, CallbackInfo ci) {
        Screen screen = (Screen) (Object) this;
        GrugItemViewDraw.drawTooltip(
                menuSlots,
                (screen.width - backgroundWidth) / 2,
                (screen.height - backgroundHeight) / 2,
                mouseX,
                mouseY,
                screen.width,
                screen.height);
    }
}
