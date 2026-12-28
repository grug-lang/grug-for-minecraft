package net.grug.minecraft.forge1710;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S1DPacketEntityEffect;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ServerConfigurationManager;
import net.minecraft.world.WorldServer;

/**
 * Moves a player between dimensions as {@code ServerConfigurationManager.transferPlayerToDimension}
 * does, but to the position they already stand at. The game's own method builds or finds a portal
 * and scales the position for the nether, and a test wants neither: its room stays where it was.
 */
final class GrugDimensionTravel1710 {
    private GrugDimensionTravel1710() {}

    @GrugGenerated("the potion loop: a test player carries no effect when it travels")
    static void move(MinecraftServer server, EntityPlayerMP player, int dimension) {
        ServerConfigurationManager manager = server.getConfigurationManager();
        WorldServer from = server.worldServerForDimension(player.dimension);
        player.dimension = dimension;
        WorldServer to = server.worldServerForDimension(dimension);
        player.playerNetServerHandler.sendPacket(
                new S07PacketRespawn(
                        dimension,
                        to.difficultySetting,
                        to.getWorldInfo().getTerrainType(),
                        player.theItemInWorldManager.getGameType()));
        from.removePlayerEntityDangerously(player);
        player.isDead = false;
        player.setLocationAndAngles(
                player.posX, player.posY, player.posZ, player.rotationYaw, player.rotationPitch);
        to.theChunkProviderServer.loadChunk((int) player.posX >> 4, (int) player.posZ >> 4);
        to.spawnEntityInWorld(player);
        to.updateEntityWithOptionalForce(player, false);
        player.setWorld(to);
        manager.func_72375_a(player, from);
        player.playerNetServerHandler.setPlayerLocation(
                player.posX, player.posY, player.posZ, player.rotationYaw, player.rotationPitch);
        player.theItemInWorldManager.setWorld(to);
        manager.updateTimeAndWeatherForPlayer(player, to);
        manager.syncPlayerInventory(player);
        for (Object effect : player.getActivePotionEffects()) {
            player.playerNetServerHandler.sendPacket(
                    new S1DPacketEntityEffect(player.getEntityId(), (PotionEffect) effect));
        }
    }
}
