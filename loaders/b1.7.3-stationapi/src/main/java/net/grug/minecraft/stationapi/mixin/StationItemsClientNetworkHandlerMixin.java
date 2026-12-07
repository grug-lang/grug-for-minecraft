package net.grug.minecraft.stationapi.mixin;

import net.fabricmc.loader.api.FabricLoader;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.stationapi.client.GrugClientChunkGate;
import net.minecraft.client.Minecraft;
import net.modificationstation.stationapi.impl.client.network.StationItemsClientNetworkHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Skips an item entity spawn packet that reaches the client after its world is gone (#2386).
 *
 * <p>StationAPI's item handler reads {@code Minecraft.world} when the packet is applied and passes
 * it to the spawned entity, exactly as its flattened chunk handler does. A disconnect clears that
 * field while the connection still has packets queued behind the disconnect, so an item spawn
 * packet in that queue crashed the client with the same {@code NullPointerException}. The decision
 * lives in {@link GrugClientChunkGate}, which a unit test answers without a game.
 *
 * <p>The handler's other packet, {@code onEntityEquipmentUpdate}, is not guarded: it looks the
 * entity up through the vanilla network handler's own entity map and never reads the world.
 *
 * <p>The cancel runs at {@code HEAD}, before the handler reads the world. What no unit test can
 * reach is the game-instance lookup that finds the world, because a unit-test JVM has no game.
 */
@GrugGenerated(
        "the guard runs only inside the game: FabricLoader's game instance cannot be set up in a"
                + " unit-test JVM, and the null-world decision and its cancel are unit-tested in"
                + " GrugClientChunkGateTest")
@Mixin(StationItemsClientNetworkHandler.class)
public abstract class StationItemsClientNetworkHandlerMixin {

    @Inject(method = "onItemEntitySpawn", at = @At("HEAD"), cancellable = true, require = 1)
    private void grug$skipItemSpawnWithoutWorld(CallbackInfo ci) {
        Minecraft minecraft = (Minecraft) FabricLoader.getInstance().getGameInstance();
        GrugClientChunkGate.skipWhenNoWorld(minecraft == null ? null : minecraft.world, ci);
    }
}
