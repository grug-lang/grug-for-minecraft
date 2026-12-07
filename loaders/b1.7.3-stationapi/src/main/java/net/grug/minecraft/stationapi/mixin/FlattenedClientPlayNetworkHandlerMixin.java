package net.grug.minecraft.stationapi.mixin;

import net.fabricmc.loader.api.FabricLoader;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.stationapi.client.GrugClientChunkGate;
import net.minecraft.client.Minecraft;
import net.modificationstation.stationapi.impl.client.network.FlattenedClientPlayNetworkHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Skips a flattened chunk packet that reaches the client after its world is gone (#2386).
 *
 * <p>StationAPI's handler reads {@code Minecraft.world} when the packet is applied, and a
 * disconnect sets that field to null while the connection still has packets queued behind the
 * disconnect. The handler then dereferenced the null world and crashed the client. The decision
 * lives in {@link GrugClientChunkGate}, which a unit test answers without a game; the reason the
 * packet is skipped, and why nothing is replayed, is in that class's comment.
 *
 * <p>All four handlers are guarded because all four read the same field: the chunk data, block
 * change, multi block change and chunk section packets. The mixin refuses to apply when any of the
 * four is missing, so a StationAPI update that renames one fails loudly instead of silently leaving
 * it unguarded.
 *
 * <p>The cancel runs at {@code HEAD}, before the handler reads the world. What no unit test can
 * reach is the game-instance lookup that finds the world, because a unit-test JVM has no game.
 */
@GrugGenerated(
        "the guard runs only inside the game: FabricLoader's game instance cannot be set up in a"
                + " unit-test JVM, and the null-world decision and its cancel are unit-tested in"
                + " GrugClientChunkGateTest")
@Mixin(FlattenedClientPlayNetworkHandler.class)
public abstract class FlattenedClientPlayNetworkHandlerMixin {

    @Inject(
            method = {"onMapChunk", "onBlockChange", "onMultiBlockChange", "onChunkSection"},
            at = @At("HEAD"),
            cancellable = true,
            require = 4)
    private void grug$skipChunkWithoutWorld(CallbackInfo ci) {
        Minecraft minecraft = (Minecraft) FabricLoader.getInstance().getGameInstance();
        GrugClientChunkGate.skipWhenNoWorld(minecraft == null ? null : minecraft.world, ci);
    }
}
