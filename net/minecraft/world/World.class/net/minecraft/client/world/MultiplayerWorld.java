package net.minecraft.client.world;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.client.world.chunk.MultiplayerChunkCache;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.BlockEntityUpdatePacket;
import net.minecraft.network.packet.DisconnectPacket;
import net.minecraft.util.Int2ObjectHashMap;
import net.minecraft.world.World;
import net.minecraft.world.WorldEventListener;
import net.minecraft.world.chunk.ChunkSource;

import java.io.File;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.Set;

public class MultiplayerWorld extends World {
    private LinkedList blockResets = new LinkedList();
    private ClientNetworkHandler networkHandler;
    private MultiplayerChunkCache chunkCache;
    private boolean noSendingBlockEntityUpdates = false;
    private Int2ObjectHashMap entitiesByNetworkId = new Int2ObjectHashMap();
    private Set forcedEntities = new HashSet();
    private Set pendingEntities = new HashSet();

    public MultiplayerWorld(ClientNetworkHandler clientNetworkHandler) {
        super("MpServer");
        this.networkHandler = clientNetworkHandler;
        this.spawnPointX = 8;
        this.spawnPointY = 64;
        this.spawnPointZ = 8;
    }

    @Override
    public void tick() {
        this.ticks++;
        int var1 = this.calculateAmbientDarkness(1.0F);
        if (var1 != this.ambientDarkness) {
            this.ambientDarkness = var1;

            for (int var2 = 0; var2 < this.eventListeners.size(); var2++) {
                ((WorldEventListener) this.eventListeners.get(var2)).notifyAmbientDarknessChanged();
            }
        }

        for (int var4 = 0; var4 < 10 && !this.pendingEntities.isEmpty(); var4++) {
            Entity var3 = (Entity) this.pendingEntities.iterator().next();
            this.addEntity(var3);
        }

        this.networkHandler.tick();

        for (int var5 = 0; var5 < this.blockResets.size(); var5++) {
            MultiplayerWorld$BlockReset var6 =
                    (MultiplayerWorld$BlockReset) this.blockResets.get(var5);
            if (--var6.delay == 0) {
                super.setBlockWithMetadataQuietly(
                        var6.x, var6.y, var6.z, var6.block, var6.metadata);
                super.notifyBlockChanged(var6.x, var6.y, var6.z);
                this.blockResets.remove(var5--);
            }
        }
    }

    public void clearBlockResets(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        for (int var7 = 0; var7 < this.blockResets.size(); var7++) {
            MultiplayerWorld$BlockReset var8 =
                    (MultiplayerWorld$BlockReset) this.blockResets.get(var7);
            if (var8.x >= minX
                    && var8.y >= minY
                    && var8.z >= minZ
                    && var8.x <= maxX
                    && var8.y <= maxY
                    && var8.z <= maxZ) {
                this.blockResets.remove(var7--);
            }
        }
    }

    @Override
    protected ChunkSource createChunkCache(File dir) {
        this.chunkCache = new MultiplayerChunkCache(this);
        return this.chunkCache;
    }

    @Override
    public void resetSpawnPoint() {
        this.spawnPointX = 8;
        this.spawnPointY = 64;
        this.spawnPointZ = 8;
    }

    @Override
    protected void tickChunks() {}

    @Override
    public void scheduleTick(int x, int y, int z, int block) {}

    @Override
    public boolean doScheduledTicks(boolean flush) {
        return false;
    }

    public void updateChunk(int chunkX, int chunkZ, boolean load) {
        if (load) {
            this.chunkCache.loadChunk(chunkX, chunkZ);
        } else {
            this.chunkCache.unloadChunk(chunkX, chunkZ);
        }

        if (!load) {
            this.notifyRegionChanged(
                    chunkX * 16, 0, chunkZ * 16, chunkX * 16 + 15, 128, chunkZ * 16 + 15);
        }
    }

    @Override
    public boolean addEntity(Entity entity) {
        boolean var2 = super.addEntity(entity);
        if (entity instanceof ClientPlayerEntity) {
            this.forcedEntities.add(entity);
        }

        return var2;
    }

    @Override
    public void removeEntity(Entity entity) {
        super.removeEntity(entity);
        if (entity instanceof ClientPlayerEntity) {
            this.forcedEntities.remove(entity);
        }
    }

    @Override
    protected void notifyEntityAdded(Entity entity) {
        super.notifyEntityAdded(entity);
        if (this.pendingEntities.contains(entity)) {
            this.pendingEntities.remove(entity);
        }
    }

    @Override
    protected void notifyEntityRemoved(Entity entity) {
        super.notifyEntityRemoved(entity);
        if (this.forcedEntities.contains(entity)) {
            this.pendingEntities.add(entity);
        }
    }

    public void forceEntity(int networkId, Entity entity) {
        this.forcedEntities.add(entity);
        if (!this.addEntity(entity)) {
            this.pendingEntities.add(entity);
        }

        this.entitiesByNetworkId.put(networkId, entity);
    }

    public Entity getEntity(int networkId) {
        return (Entity) this.entitiesByNetworkId.get(networkId);
    }

    public Entity removeEntity(int networkId) {
        Entity var2 = (Entity) this.entitiesByNetworkId.remove(networkId);
        if (var2 != null) {
            this.forcedEntities.remove(var2);
            this.removeEntity(var2);
        }

        return var2;
    }

    @Override
    public boolean setBlockMetadataQuietly(int x, int y, int z, int metadata) {
        int var5 = this.getBlock(x, y, z);
        int var6 = this.getBlockMetadata(x, y, z);
        if (super.setBlockMetadataQuietly(x, y, z, metadata)) {
            this.blockResets.add(new MultiplayerWorld$BlockReset(this, x, y, z, var5, var6));
            return true;
        } else {
            return false;
        }
    }

    @Override
    public boolean setBlockWithMetadataQuietly(int x, int y, int z, int block, int metadata) {
        int var6 = this.getBlock(x, y, z);
        int var7 = this.getBlockMetadata(x, y, z);
        if (super.setBlockWithMetadataQuietly(x, y, z, block, metadata)) {
            this.blockResets.add(new MultiplayerWorld$BlockReset(this, x, y, z, var6, var7));
            return true;
        } else {
            return false;
        }
    }

    @Override
    public boolean setBlockQuietly(int x, int y, int z, int block) {
        int var5 = this.getBlock(x, y, z);
        int var6 = this.getBlockMetadata(x, y, z);
        if (super.setBlockQuietly(x, y, z, block)) {
            this.blockResets.add(new MultiplayerWorld$BlockReset(this, x, y, z, var5, var6));
            return true;
        } else {
            return false;
        }
    }

    public boolean setBlockWithMetadataFromPacket(int x, int y, int z, int block, int metadata) {
        this.clearBlockResets(x, y, z, x, y, z);
        if (super.setBlockWithMetadataQuietly(x, y, z, block, metadata)) {
            this.onBlockChanged(x, y, z, block);
            return true;
        } else {
            return false;
        }
    }

    @Override
    public void notifyBlockEntityChanged(int x, int y, int z, BlockEntity blockEntity) {
        if (!this.noSendingBlockEntityUpdates) {
            this.networkHandler.sendPacket(new BlockEntityUpdatePacket(x, y, z, blockEntity));
        }
    }

    @Override
    public void disconnect() {
        this.networkHandler.sendPacket(new DisconnectPacket("Quitting"));
    }
}
