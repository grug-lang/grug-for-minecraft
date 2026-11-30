package net.minecraft.client.network.handler;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MultiplayerInteractionManager;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.entity.mob.player.RemoteClientPlayerEntity;
import net.minecraft.client.entity.particle.EntityPickupParticle;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketHandler;
import net.minecraft.network.packet.AddEntityPacket;
import net.minecraft.network.packet.AddItemPacket;
import net.minecraft.network.packet.AddMobPacket;
import net.minecraft.network.packet.AddPlayerPacket;
import net.minecraft.network.packet.BlockEntityUpdatePacket;
import net.minecraft.network.packet.BlockUpdatePacket;
import net.minecraft.network.packet.BlocksUpdatePacket;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.network.packet.DisconnectPacket;
import net.minecraft.network.packet.EntityAnimationPacket;
import net.minecraft.network.packet.EntityMovePacket;
import net.minecraft.network.packet.EntityPickupPacket;
import net.minecraft.network.packet.EntityTeleportPacket;
import net.minecraft.network.packet.HandshakePacket;
import net.minecraft.network.packet.ItemPickupPacket;
import net.minecraft.network.packet.LoadWorldChunkPacket;
import net.minecraft.network.packet.LoginPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.PlayerHeldItemPacket;
import net.minecraft.network.packet.PlayerInventoryPacket;
import net.minecraft.network.packet.PlayerMovePacket;
import net.minecraft.network.packet.RemoveEntityPacket;
import net.minecraft.network.packet.SpawnPointPacket;
import net.minecraft.network.packet.WorldChunkPacket;
import net.minecraft.network.packet.WorldTimePacket;
import net.minecraft.world.chunk.WorldChunk;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;
import java.util.Random;

public class ClientNetworkHandler extends PacketHandler {
    private boolean disconnected = false;
    private Connection connection;
    public String message;
    private Minecraft minecraft;
    private MultiplayerWorld world;
    private boolean started = false;
    Random random = new Random();

    public ClientNetworkHandler(Minecraft minecraft, String address, int port) {
        this.minecraft = minecraft;
        Socket var4 = new Socket(InetAddress.getByName(address), port);
        this.connection = new Connection(var4, "Client", this);
    }

    public void tick() {
        if (!this.disconnected) {
            this.connection.tick();
        }
    }

    @Override
    public void handleLogin(LoginPacket packet) {
        this.minecraft.interactionManager = new MultiplayerInteractionManager(this.minecraft, this);
        this.world = new MultiplayerWorld(this);
        this.world.isMultiplayer = true;
        this.minecraft.setWorld(this.world);
        this.minecraft.openScreen(new DownloadingTerrainScreen(this));
    }

    @Override
    public void handleAddItem(AddItemPacket packet) {
        double var2 = packet.x / 32.0;
        double var4 = packet.y / 32.0;
        double var6 = packet.z / 32.0;
        ItemEntity var8 =
                new ItemEntity(
                        this.world, var2, var4, var6, new ItemStack(packet.item, packet.stackSize));
        var8.velocityX = packet.velocityX / 128.0;
        var8.velocityY = packet.velocityY / 128.0;
        var8.velocityZ = packet.velocityZ / 128.0;
        var8.lastKnownX = packet.x;
        var8.lastKnownY = packet.y;
        var8.lastKnownZ = packet.z;
        this.world.forceEntity(packet.id, var8);
    }

    @Override
    public void handleAddEntity(AddEntityPacket packet) {
        double var2 = packet.x / 32.0;
        double var4 = packet.y / 32.0;
        double var6 = packet.z / 32.0;
        Object var8 = null;
        if (packet.type == 10) {
            var8 = new MinecartEntity(this.world, var2, var4, var6, 0);
        }

        if (packet.type == 11) {
            var8 = new MinecartEntity(this.world, var2, var4, var6, 1);
        }

        if (packet.type == 12) {
            var8 = new MinecartEntity(this.world, var2, var4, var6, 2);
        }

        if (packet.type == 1) {
            var8 = new BoatEntity(this.world, var2, var4, var6);
        }

        if (var8 != null) {
            ((Entity) var8).lastKnownX = packet.x;
            ((Entity) var8).lastKnownY = packet.y;
            ((Entity) var8).lastKnownZ = packet.z;
            ((Entity) var8).yaw = 0.0F;
            ((Entity) var8).pitch = 0.0F;
            ((Entity) var8).networkId = packet.id;
            this.world.forceEntity(packet.id, (Entity) var8);
        }
    }

    @Override
    public void handleAddPlayer(AddPlayerPacket packet) {
        double var2 = packet.x / 32.0;
        double var4 = packet.y / 32.0;
        double var6 = packet.z / 32.0;
        float var8 = packet.yaw * 360 / 256.0F;
        float var9 = packet.pitch * 360 / 256.0F;
        RemoteClientPlayerEntity var10 =
                new RemoteClientPlayerEntity(this.minecraft.world, packet.name);
        var10.lastKnownX = packet.x;
        var10.lastKnownY = packet.y;
        var10.lastKnownZ = packet.z;
        int var11 = packet.itemInHand;
        if (var11 == 0) {
            var10.inventory.items[var10.inventory.selectedSlot] = null;
        } else {
            var10.inventory.items[var10.inventory.selectedSlot] = new ItemStack(var11);
        }

        var10.updatePositionAndAngles(var2, var4, var6, var8, var9);
        this.world.forceEntity(packet.id, var10);
    }

    @Override
    public void handleEntityTeleport(EntityTeleportPacket packet) {
        Entity var2 = this.world.getEntity(packet.id);
        if (var2 != null) {
            var2.lastKnownX = packet.x;
            var2.lastKnownY = packet.y;
            var2.lastKnownZ = packet.z;
            double var3 = var2.lastKnownX / 32.0;
            double var5 = var2.lastKnownY / 32.0;
            double var7 = var2.lastKnownZ / 32.0;
            float var9 = packet.yaw * 360 / 256.0F;
            float var10 = packet.pitch * 360 / 256.0F;
            var2.lerpPositionAndAngles(var3, var5, var7, var9, var10, 3);
        }
    }

    @Override
    public void handleEntityMove(EntityMovePacket packet) {
        Entity var2 = this.world.getEntity(packet.id);
        if (var2 != null) {
            var2.lastKnownX = var2.lastKnownX + packet.dx;
            var2.lastKnownY = var2.lastKnownY + packet.dy;
            var2.lastKnownZ = var2.lastKnownZ + packet.dz;
            double var3 = var2.lastKnownX / 32.0;
            double var5 = var2.lastKnownY / 32.0;
            double var7 = var2.lastKnownZ / 32.0;
            float var9 = packet.hasAngles ? packet.yaw * 360 / 256.0F : var2.yaw;
            float var10 = packet.hasAngles ? packet.pitch * 360 / 256.0F : var2.pitch;
            var2.lerpPositionAndAngles(var3, var5, var7, var9, var10, 3);
        }
    }

    @Override
    public void handleRemoveEntity(RemoveEntityPacket packet) {
        this.world.removeEntity(packet.id);
    }

    @Override
    public void handlePlayerMove(PlayerMovePacket packet) {
        ClientPlayerEntity var2 = this.minecraft.player;
        double var3 = var2.x;
        double var5 = var2.y;
        double var7 = var2.z;
        float var9 = var2.yaw;
        float var10 = var2.pitch;
        if (packet.hasPos) {
            var3 = packet.x;
            var5 = packet.minY;
            var7 = packet.z;
        }

        if (packet.hasAngles) {
            var9 = packet.yaw;
            var10 = packet.pitch;
        }

        var2.eyeHeightSneakOffset = 0.0F;
        var2.velocityX = var2.velocityY = var2.velocityZ = 0.0;
        var2.updatePositionAndAngles(var3, var5, var7, var9, var10);
        packet.x = var2.x;
        packet.minY = var2.shape.minY;
        packet.z = var2.z;
        packet.y = var2.y;
        this.connection.send(packet);
        if (!this.started) {
            this.minecraft.player.lastX = this.minecraft.player.x;
            this.minecraft.player.lastY = this.minecraft.player.y;
            this.minecraft.player.lastZ = this.minecraft.player.z;
            this.started = true;
            this.minecraft.openScreen(null);
        }
    }

    @Override
    public void handleLoadWorldChunk(LoadWorldChunkPacket packet) {
        this.world.updateChunk(packet.chunkX, packet.chunkZ, packet.load);
    }

    @Override
    public void handleBlocksUpdate(BlocksUpdatePacket packet) {
        WorldChunk var2 = this.world.getChunkAt(packet.chunkX, packet.chunkZ);
        int var3 = packet.chunkX * 16;
        int var4 = packet.chunkZ * 16;

        for (int var5 = 0; var5 < packet.blockChangeCount; var5++) {
            short var6 = packet.positions[var5];
            int var7 = packet.blockIds[var5] & 255;
            byte var8 = packet.blockMetadata[var5];
            int var9 = var6 >> 12 & 15;
            int var10 = var6 >> 8 & 15;
            int var11 = var6 & 255;
            var2.setBlockWithMetadataAt(var9, var11, var10, var7, var8);
            this.world.clearBlockResets(
                    var9 + var3, var11, var10 + var4, var9 + var3, var11, var10 + var4);
            this.world.notifyRegionChanged(
                    var9 + var3, var11, var10 + var4, var9 + var3, var11, var10 + var4);
        }
    }

    @Override
    public void handleWorldChunk(WorldChunkPacket packet) {
        this.world.clearBlockResets(
                packet.x,
                packet.y,
                packet.z,
                packet.x + packet.sizeX - 1,
                packet.y + packet.sizeY - 1,
                packet.z + packet.sizeZ - 1);
        this.world.unpackChunkData(
                packet.x,
                packet.y,
                packet.z,
                packet.sizeX,
                packet.sizeY,
                packet.sizeZ,
                packet.data);
    }

    @Override
    public void handleBlockUpdate(BlockUpdatePacket packet) {
        this.world.setBlockWithMetadataFromPacket(
                packet.x, packet.y, packet.z, packet.block, packet.metadata);
    }

    @Override
    public void handleDisconnect(DisconnectPacket packet) {
        this.connection.close("Got kicked");
        this.disconnected = true;
        this.minecraft.setWorld(null);
        this.minecraft.openScreen(new DisconnectedScreen("Disconnected by server", packet.reason));
    }

    @Override
    public void onDisconnect(String reason) {
        if (!this.disconnected) {
            this.disconnected = true;
            this.minecraft.setWorld(null);
            this.minecraft.openScreen(new DisconnectedScreen("Connection lost", reason));
        }
    }

    public void sendPacket(Packet packet) {
        if (!this.disconnected) {
            this.connection.send(packet);
        }
    }

    @Override
    public void handleEntityPickup(EntityPickupPacket packet) {
        ItemEntity var2 = (ItemEntity) this.world.getEntity(packet.id);
        Object var3 = (MobEntity) this.world.getEntity(packet.collectorId);
        if (var3 == null) {
            var3 = this.minecraft.player;
        }

        if (var2 != null) {
            this.world.playSound(
                    var2,
                    "random.pop",
                    0.2F,
                    ((this.random.nextFloat() - this.random.nextFloat()) * 0.7F + 1.0F) * 2.0F);
            this.minecraft.particleManager.add(
                    new EntityPickupParticle(this.minecraft.world, var2, (Entity) var3, -0.5F));
            this.world.removeEntity(packet.id);
        }
    }

    @Override
    public void handlePlayerHeldItem(PlayerHeldItemPacket packet) {
        Entity var2 = this.world.getEntity(packet.id);
        if (var2 != null) {
            PlayerEntity var3 = (PlayerEntity) var2;
            int var4 = packet.item;
            if (var4 == 0) {
                var3.inventory.items[var3.inventory.selectedSlot] = null;
            } else {
                var3.inventory.items[var3.inventory.selectedSlot] = new ItemStack(var4);
            }
        }
    }

    @Override
    public void handleChatMessage(ChatMessagePacket packet) {
        this.minecraft.gui.addChatMessage(packet.message);
    }

    @Override
    public void handleEntityAnimation(EntityAnimationPacket packet) {
        Entity var2 = this.world.getEntity(packet.id);
        if (var2 != null) {
            PlayerEntity var3 = (PlayerEntity) var2;
            var3.swingArm();
        }
    }

    @Override
    public void handleItemPickup(ItemPickupPacket packet) {
        this.minecraft.player.inventory.addItem(
                new ItemStack(packet.id, packet.count, packet.metadata));
    }

    @Override
    public void handleHandshake(HandshakePacket packet) {
        if (packet.key.equals("-")) {
            this.sendPacket(new LoginPacket(this.minecraft.session.username, "Password", 2));
        } else {
            try {
                URL var2 =
                        new URL(
                                "http://www.minecraft.net/game/joinserver.jsp?user="
                                        + this.minecraft.session.username
                                        + "&sessionId="
                                        + this.minecraft.session.id
                                        + "&serverId="
                                        + packet.key);
                BufferedReader var3 = new BufferedReader(new InputStreamReader(var2.openStream()));
                String var4 = var3.readLine();
                var3.close();
                if (var4.equalsIgnoreCase("ok")) {
                    this.sendPacket(
                            new LoginPacket(this.minecraft.session.username, "Password", 2));
                } else {
                    this.connection.close("Failed to login: " + var4);
                }
            } catch (Exception var5) {
                var5.printStackTrace();
                this.connection.close("Internal client error: " + var5.toString());
            }
        }
    }

    public void disconnect() {
        this.disconnected = true;
        this.connection.close("Closed");
    }

    @Override
    public void handleAddMob(AddMobPacket packet) {
        double var2 = packet.x / 32.0;
        double var4 = packet.y / 32.0;
        double var6 = packet.z / 32.0;
        float var8 = packet.yaw * 360 / 256.0F;
        float var9 = packet.pitch * 360 / 256.0F;
        MobEntity var10 = (MobEntity) Entities.create(packet.type, this.minecraft.world);
        var10.lastKnownX = packet.x;
        var10.lastKnownY = packet.y;
        var10.lastKnownZ = packet.z;
        var10.updatePositionAndAngles(var2, var4, var6, var8, var9);
        var10.interpolateOnly = true;
        this.world.forceEntity(packet.id, var10);
    }

    @Override
    public void handleWorldTime(WorldTimePacket packet) {
        this.minecraft.world.setTime(packet.time);
    }

    @Override
    public void handlePlayerInventory(PlayerInventoryPacket packet) {
        ClientPlayerEntity var2 = this.minecraft.player;
        if (packet.type == -1) {
            var2.inventory.items = packet.items;
        }

        if (packet.type == -2) {
            var2.inventory.crafting = packet.items;
        }

        if (packet.type == -3) {
            var2.inventory.armor = packet.items;
        }
    }

    @Override
    public void handleBlockEntityUpdate(BlockEntityUpdatePacket packet) {
        BlockEntity var2 = this.world.getBlockEntity(packet.x, packet.y, packet.z);
        if (var2 != null) {
            var2.readNbt(packet.nbt);
            this.world.notifyRegionChanged(
                    packet.x, packet.y, packet.z, packet.x, packet.y, packet.z);
        }
    }

    @Override
    public void handleSpawnPoint(SpawnPointPacket packet) {
        this.world.spawnPointX = packet.x;
        this.world.spawnPointY = packet.y;
        this.world.spawnPointZ = packet.z;
    }
}
