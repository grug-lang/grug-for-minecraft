package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.GrugDialledAddress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ConnectScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records the server a join dialled. Alpha and b1.7.3 keep no record of the join itself: the launch
 * address is only the launch's, and the last-server field beside it can be stale. Both the
 * multiplayer screen and the launch's {@code --server} path construct this screen, so one hook
 * catches every join and the last one replaces the earlier.
 *
 * <p>Excluded from coverage because only a client joined to another server builds this screen; a
 * run's client opens its own singleplayer world instead.
 */
@GrugGenerated("only a client joined to another server builds a ConnectScreen")
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin {

    @Inject(method = "<init>", at = @At("HEAD"))
    private static void grug$rememberDialledAddress(
            Minecraft minecraft, String address, int port, CallbackInfo ci) {
        GrugDialledAddress.remember(address, port);
    }
}
