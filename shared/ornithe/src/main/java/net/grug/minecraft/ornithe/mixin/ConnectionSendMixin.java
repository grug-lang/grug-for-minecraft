package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.GrugSendQueue;
import net.minecraft.network.Connection;
import net.minecraft.network.packet.Packet;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Keeps a test run's packets in the order they were sent. See {@link GrugSendQueue#sendNow}. */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(Connection.class)
public abstract class ConnectionSendMixin {
    @Redirect(
            method = "send",
            at =
                    @At(
                            value = "FIELD",
                            target = "Lnet/minecraft/network/packet/Packet;shouldDelay:Z"))
    private boolean grug$delay(Packet packet) {
        return !GrugSendQueue.sendNow && packet.shouldDelay;
    }
}
