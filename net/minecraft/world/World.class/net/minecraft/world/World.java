package net.minecraft.world;

import net.minecraft.block.Block;
import net.minecraft.block.LiquidBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.ai.pathing.PathFinder;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.ProgressListener;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.ChunkCache;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.chunk.storage.AlphaChunkStorage;
import net.minecraft.world.explosion.Explosion;
import net.minecraft.world.gen.chunk.OverworldChunkGenerator;
import net.minecraft.world.storage.exception.SessionLockException;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

public class World implements WorldView {
    private List lightUpdates = new ArrayList();
    public List entities = new ArrayList();
    private List entitiesToRemove = new ArrayList();
    private TreeSet scheduledTicksInOrder = new TreeSet();
    private Set scheduledTicks = new HashSet();
    public List blockEntities = new ArrayList();
    public long ticks = 0L;
    public boolean snowCovered = false;
    private long skyColor = 8961023L;
    private long fogColor = 12638463L;
    private long cloudColor = 16777215L;
    public int ambientDarkness = 0;
    protected int randomTickLCG = new Random().nextInt();
    protected int randomTickLCGIncrement = 1013904223;
    public boolean suppressNeighborChangedUpdates = false;
    public static float[] brightnessTable = new float[16];
    private final long initTimeMillis = System.currentTimeMillis();
    protected int lastSaveTime = 40;
    public List players = new ArrayList();
    public int difficulty;
    public Object textRenderer;
    public Random random = new Random();
    public int spawnPointX;
    public int spawnPointY;
    public int spawnPointZ;
    public boolean isNew = false;
    protected List eventListeners = new ArrayList();
    private ChunkSource chunkSource;
    public File saveDir;
    public long seed = 0L;
    private NbtCompound playerData;
    public long sizeOnDisk = 0L;
    public final String saveName;
    public boolean searchingSpawnPoint;
    private ArrayList collisions = new ArrayList();
    private Set tickingChunks = new HashSet();
    private int ambientSoundCooldown = this.random.nextInt(12000);
    private List entitiesInArea = new ArrayList();
    public boolean isMultiplayer = false;

    public static NbtCompound getWorldData(File gameDir, String saveName) {
        File var2 = new File(gameDir, "saves");
        File var3 = new File(var2, saveName);
        if (!var3.exists()) {
            return null;
        } else {
            File var4 = new File(var3, "level.dat");
            if (var4.exists()) {
                try {
                    NbtCompound var5 = NbtIo.readCompressed(new FileInputStream(var4));
                    return var5.getCompound("Data");
                } catch (Exception var7) {
                    var7.printStackTrace();
                }
            }

            return null;
        }
    }

    public static void deleteWorld(File gameDir, String saveName) {
        File var2 = new File(gameDir, "saves");
        File var3 = new File(var2, saveName);
        if (var3.exists()) {
            deleteFilesRecursively(var3.listFiles());
            var3.delete();
        }
    }

    private static void deleteFilesRecursively(File[] files) {
        for (int var1 = 0; var1 < files.length; var1++) {
            if (files[var1].isDirectory()) {
                deleteFilesRecursively(files[var1].listFiles());
            }

            files[var1].delete();
        }
    }

    public World(File dir, String saveName) {
        this(dir, saveName, new Random().nextLong());
    }

    public World(String saveName) {
        this.saveName = saveName;
        this.chunkSource = this.createChunkCache(this.saveDir);
        this.initAmbientDarkness();
    }

    public World(File dir, String saveName, long seed) {
        this.saveName = saveName;
        dir.mkdirs();
        this.saveDir = new File(dir, saveName);
        this.saveDir.mkdirs();

        try {
            File var5 = new File(this.saveDir, "session.lock");
            DataOutputStream var6 = new DataOutputStream(new FileOutputStream(var5));

            try {
                var6.writeLong(this.initTimeMillis);
            } finally {
                var6.close();
            }
        } catch (IOException var13) {
            throw new RuntimeException("Failed to check session lock, aborting");
        }

        File var14 = new File(this.saveDir, "level.dat");
        this.isNew = !var14.exists();
        if (var14.exists()) {
            try {
                NbtCompound var15 = NbtIo.readCompressed(new FileInputStream(var14));
                NbtCompound var7 = var15.getCompound("Data");
                this.seed = var7.getLong("RandomSeed");
                this.spawnPointX = var7.getInt("SpawnX");
                this.spawnPointY = var7.getInt("SpawnY");
                this.spawnPointZ = var7.getInt("SpawnZ");
                this.ticks = var7.getLong("Time");
                this.sizeOnDisk = var7.getLong("SizeOnDisk");
                this.snowCovered = var7.getBoolean("SnowCovered");
                if (var7.contains("Player")) {
                    this.playerData = var7.getCompound("Player");
                }
            } catch (Exception var11) {
                var11.printStackTrace();
            }
        } else {
            this.snowCovered = this.random.nextInt(4) == 0;
        }

        boolean var16 = false;
        if (this.seed == 0L) {
            this.seed = seed;
            var16 = true;
        }

        this.chunkSource = this.createChunkCache(this.saveDir);
        if (var16) {
            this.searchingSpawnPoint = true;
            this.spawnPointX = 0;
            this.spawnPointY = 64;

            for (this.spawnPointZ = 0;
                    !this.isValidSpawnPoint(this.spawnPointX, this.spawnPointZ);
                    this.spawnPointZ =
                            this.spawnPointZ
                                    + (this.random.nextInt(64) - this.random.nextInt(64))) {
                this.spawnPointX =
                        this.spawnPointX + (this.random.nextInt(64) - this.random.nextInt(64));
            }

            this.searchingSpawnPoint = false;
        }

        this.initAmbientDarkness();
    }

    protected ChunkSource createChunkCache(File dir) {
        return new ChunkCache(
                this,
                new AlphaChunkStorage(dir, true),
                new OverworldChunkGenerator(this, this.seed));
    }

    public void resetSpawnPoint() {
        if (this.spawnPointY <= 0) {
            this.spawnPointY = 64;
        }

        while (this.getSurfaceBlock(this.spawnPointX, this.spawnPointZ) == 0) {
            this.spawnPointX = this.spawnPointX + (this.random.nextInt(8) - this.random.nextInt(8));
            this.spawnPointZ = this.spawnPointZ + (this.random.nextInt(8) - this.random.nextInt(8));
        }
    }

    private boolean isValidSpawnPoint(int x, int z) {
        int var3 = this.getSurfaceBlock(x, z);
        return var3 == Block.SAND.id;
    }

    private int getSurfaceBlock(int x, int z) {
        int var3 = 63;

        while (this.getBlock(x, var3 + 1, z) != 0) {
            var3++;
        }

        return this.getBlock(x, var3, z);
    }

    public void loadPlayer(PlayerEntity player) {
        try {
            if (this.playerData != null) {
                player.readNbt(this.playerData);
                this.playerData = null;
            }

            this.addEntity(player);
        } catch (Exception var3) {
            var3.printStackTrace();
        }
    }

    public void save(boolean saveEntities, ProgressListener progressListener) {
        if (this.chunkSource.shouldSave()) {
            if (progressListener != null) {
                progressListener.progressStartNoAbort("Saving level");
            }

            this.saveData();
            if (progressListener != null) {
                progressListener.progressStage("Saving chunks");
            }

            this.chunkSource.save(saveEntities, progressListener);
        }
    }

    private void saveData() {
        this.checkSessionLock();
        NbtCompound var1 = new NbtCompound();
        var1.putLong("RandomSeed", this.seed);
        var1.putInt("SpawnX", this.spawnPointX);
        var1.putInt("SpawnY", this.spawnPointY);
        var1.putInt("SpawnZ", this.spawnPointZ);
        var1.putLong("Time", this.ticks);
        var1.putLong("SizeOnDisk", this.sizeOnDisk);
        var1.putBoolean("SnowCovered", this.snowCovered);
        var1.putLong("LastPlayed", System.currentTimeMillis());
        PlayerEntity var2 = null;
        if (this.players.size() > 0) {
            var2 = (PlayerEntity) this.players.get(0);
        }

        if (var2 != null) {
            NbtCompound var3 = new NbtCompound();
            var2.writeNbtWithoutId(var3);
            var1.putCompound("Player", var3);
        }

        NbtCompound var8 = new NbtCompound();
        var8.put("Data", var1);

        try {
            File var4 = new File(this.saveDir, "level.dat_new");
            File var5 = new File(this.saveDir, "level.dat_old");
            File var6 = new File(this.saveDir, "level.dat");
            NbtIo.writeCompressed(var8, new FileOutputStream(var4));
            if (var5.exists()) {
                var5.delete();
            }

            var6.renameTo(var5);
            if (var6.exists()) {
                var6.delete();
            }

            var4.renameTo(var6);
            if (var4.exists()) {
                var4.delete();
            }
        } catch (Exception var7) {
            var7.printStackTrace();
        }
    }

    public boolean saveWhilePaused(int step) {
        if (!this.chunkSource.shouldSave()) {
            return true;
        } else {
            if (step == 0) {
                this.saveData();
            }

            return this.chunkSource.save(false, null);
        }
    }

    @Override
    public int getBlock(int x, int y, int z) {
        if (x < -32000000 || z < -32000000 || x >= 32000000 || z > 32000000) {
            return 0;
        } else if (y < 0) {
            return 0;
        } else {
            return y >= 128 ? 0 : this.getChunkAt(x >> 4, z >> 4).getBlockAt(x & 15, y, z & 15);
        }
    }

    public boolean isChunkLoaded(int x, int y, int z) {
        return y >= 0 && y < 128 ? this.isChunkLoadedAt(x >> 4, z >> 4) : false;
    }

    public boolean isAreaLoaded(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (maxY >= 0 && minY < 128) {
            minX >>= 4;
            minY >>= 4;
            minZ >>= 4;
            maxX >>= 4;
            maxY >>= 4;
            maxZ >>= 4;

            for (int var7 = minX; var7 <= maxX; var7++) {
                for (int var8 = minZ; var8 <= maxZ; var8++) {
                    if (!this.isChunkLoadedAt(var7, var8)) {
                        return false;
                    }
                }
            }

            return true;
        } else {
            return false;
        }
    }

    private boolean isChunkLoadedAt(int chunkX, int chunkZ) {
        return this.chunkSource.hasChunk(chunkX, chunkZ);
    }

    public WorldChunk getChunk(int x, int z) {
        return this.getChunkAt(x >> 4, z >> 4);
    }

    public WorldChunk getChunkAt(int chunkX, int chunkZ) {
        return this.chunkSource.getChunk(chunkX, chunkZ);
    }

    public boolean setBlockWithMetadataQuietly(int x, int y, int z, int block, int metadata) {
        if (x < -32000000 || z < -32000000 || x >= 32000000 || z > 32000000) {
            return false;
        } else if (y < 0) {
            return false;
        } else if (y >= 128) {
            return false;
        } else {
            WorldChunk var6 = this.getChunkAt(x >> 4, z >> 4);
            return var6.setBlockWithMetadataAt(x & 15, y, z & 15, block, metadata);
        }
    }

    public boolean setBlockQuietly(int x, int y, int z, int block) {
        if (x < -32000000 || z < -32000000 || x >= 32000000 || z > 32000000) {
            return false;
        } else if (y < 0) {
            return false;
        } else if (y >= 128) {
            return false;
        } else {
            WorldChunk var5 = this.getChunkAt(x >> 4, z >> 4);
            return var5.setBlockAt(x & 15, y, z & 15, block);
        }
    }

    @Override
    public Material getMaterial(int x, int y, int z) {
        int var4 = this.getBlock(x, y, z);
        return var4 == 0 ? Material.AIR : Block.BY_ID[var4].material;
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        if (x < -32000000 || z < -32000000 || x >= 32000000 || z > 32000000) {
            return 0;
        } else if (y < 0) {
            return 0;
        } else if (y >= 128) {
            return 0;
        } else {
            WorldChunk var4 = this.getChunkAt(x >> 4, z >> 4);
            x &= 15;
            z &= 15;
            return var4.getBlockMetadataAt(x, y, z);
        }
    }

    public void setBlockMetadata(int x, int y, int z, int metadata) {
        this.setBlockMetadataQuietly(x, y, z, metadata);
    }

    public boolean setBlockMetadataQuietly(int x, int y, int z, int metadata) {
        if (x < -32000000 || z < -32000000 || x >= 32000000 || z > 32000000) {
            return false;
        } else if (y < 0) {
            return false;
        } else if (y >= 128) {
            return false;
        } else {
            WorldChunk var5 = this.getChunkAt(x >> 4, z >> 4);
            x &= 15;
            z &= 15;
            var5.setBlockMetadataAt(x, y, z, metadata);
            return true;
        }
    }

    public boolean setBlock(int x, int y, int z, int block) {
        if (this.setBlockQuietly(x, y, z, block)) {
            this.onBlockChanged(x, y, z, block);
            return true;
        } else {
            return false;
        }
    }

    public boolean setBlockWithMetadata(int x, int y, int z, int block, int metadata) {
        if (this.setBlockWithMetadataQuietly(x, y, z, block, metadata)) {
            this.onBlockChanged(x, y, z, block);
            return true;
        } else {
            return false;
        }
    }

    public void notifyBlockChanged(int x, int y, int z) {
        for (int var4 = 0; var4 < this.eventListeners.size(); var4++) {
            ((WorldEventListener) this.eventListeners.get(var4)).notifyBlockChanged(x, y, z);
        }
    }

    protected void onBlockChanged(int x, int y, int z, int block) {
        this.notifyBlockChanged(x, y, z);
        this.updateNeighbors(x, y, z, block);
    }

    public void onHeightMapChanged(int x, int z, int newHeight, int oldHeight) {
        if (newHeight > oldHeight) {
            int var5 = oldHeight;
            oldHeight = newHeight;
            newHeight = var5;
        }

        this.notifyRegionChanged(x, newHeight, z, x, oldHeight, z);
    }

    public void notifyRegionChanged(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        for (int var7 = 0; var7 < this.eventListeners.size(); var7++) {
            ((WorldEventListener) this.eventListeners.get(var7))
                    .notifyRegionChanged(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }

    public void updateNeighbors(int x, int y, int z, int block) {
        this.neighborChanged(x - 1, y, z, block);
        this.neighborChanged(x + 1, y, z, block);
        this.neighborChanged(x, y - 1, z, block);
        this.neighborChanged(x, y + 1, z, block);
        this.neighborChanged(x, y, z - 1, block);
        this.neighborChanged(x, y, z + 1, block);
    }

    private void neighborChanged(int x, int y, int z, int neighborBlock) {
        if (!this.suppressNeighborChangedUpdates && !this.isMultiplayer) {
            Block var5 = Block.BY_ID[this.getBlock(x, y, z)];
            if (var5 != null) {
                var5.neighborChanged(this, x, y, z, neighborBlock);
            }
        }
    }

    public boolean hasSkyAccess(int x, int y, int z) {
        return this.getChunkAt(x >> 4, z >> 4).hasSkyAccessAt(x & 15, y, z & 15);
    }

    public int getRawBrightness(int x, int y, int z) {
        return this.getRawBrightness(x, y, z, true);
    }

    public int getRawBrightness(int x, int y, int z, boolean useNeighborLight) {
        if (x >= -32000000 && z >= -32000000 && x < 32000000 && z <= 32000000) {
            if (useNeighborLight) {
                int var5 = this.getBlock(x, y, z);
                if (var5 == Block.STONE_SLAB.id || var5 == Block.FARMLAND.id) {
                    int var6 = this.getRawBrightness(x, y + 1, z, false);
                    int var7 = this.getRawBrightness(x + 1, y, z, false);
                    int var8 = this.getRawBrightness(x - 1, y, z, false);
                    int var9 = this.getRawBrightness(x, y, z + 1, false);
                    int var10 = this.getRawBrightness(x, y, z - 1, false);
                    if (var7 > var6) {
                        var6 = var7;
                    }

                    if (var8 > var6) {
                        var6 = var8;
                    }

                    if (var9 > var6) {
                        var6 = var9;
                    }

                    if (var10 > var6) {
                        var6 = var10;
                    }

                    return var6;
                }
            }

            if (y < 0) {
                return 0;
            } else if (y >= 128) {
                int var14 = 15 - this.ambientDarkness;
                if (var14 < 0) {
                    var14 = 0;
                }

                return var14;
            } else {
                WorldChunk var13 = this.getChunkAt(x >> 4, z >> 4);
                x &= 15;
                z &= 15;
                return var13.getActualLightAt(x, y, z, this.ambientDarkness);
            }
        } else {
            return 15;
        }
    }

    public boolean hasSkyLight(int x, int y, int z) {
        if (x < -32000000 || z < -32000000 || x >= 32000000 || z > 32000000) {
            return false;
        } else if (y < 0) {
            return false;
        } else if (y >= 128) {
            return true;
        } else if (!this.isChunkLoadedAt(x >> 4, z >> 4)) {
            return false;
        } else {
            WorldChunk var4 = this.getChunkAt(x >> 4, z >> 4);
            x &= 15;
            z &= 15;
            return var4.hasSkyAccessAt(x, y, z);
        }
    }

    public int getHeight(int x, int z) {
        if (x >= -32000000 && z >= -32000000 && x < 32000000 && z <= 32000000) {
            if (!this.isChunkLoadedAt(x >> 4, z >> 4)) {
                return 0;
            } else {
                WorldChunk var3 = this.getChunkAt(x >> 4, z >> 4);
                return var3.getHeight(x & 15, z & 15);
            }
        } else {
            return 0;
        }
    }

    public void updateLightIfOtherThan(LightType type, int x, int y, int z, int light) {
        if (this.isChunkLoaded(x, y, z)) {
            if (type == LightType.SKY) {
                if (this.hasSkyLight(x, y, z)) {
                    light = 15;
                }
            } else if (type == LightType.BLOCK) {
                int var6 = this.getBlock(x, y, z);
                if (Block.LIGHT[var6] > light) {
                    light = Block.LIGHT[var6];
                }
            }

            if (this.getLight(type, x, y, z) != light) {
                this.updateLight(type, x, y, z, x, y, z);
            }
        }
    }

    public int getLight(LightType type, int x, int y, int z) {
        if (y >= 0
                && y < 128
                && x >= -32000000
                && z >= -32000000
                && x < 32000000
                && z <= 32000000) {
            int var5 = x >> 4;
            int var6 = z >> 4;
            if (!this.isChunkLoadedAt(var5, var6)) {
                return 0;
            } else {
                WorldChunk var7 = this.getChunkAt(var5, var6);
                return var7.getLightAt(type, x & 15, y, z & 15);
            }
        } else {
            return type.defaultValue;
        }
    }

    public void setLight(LightType type, int x, int y, int z, int light) {
        if (x >= -32000000 && z >= -32000000 && x < 32000000 && z <= 32000000) {
            if (y >= 0) {
                if (y < 128) {
                    if (this.isChunkLoadedAt(x >> 4, z >> 4)) {
                        WorldChunk var6 = this.getChunkAt(x >> 4, z >> 4);
                        var6.setLightAt(type, x & 15, y, z & 15, light);

                        for (int var7 = 0; var7 < this.eventListeners.size(); var7++) {
                            ((WorldEventListener) this.eventListeners.get(var7))
                                    .notifyBlockChanged(x, y, z);
                        }
                    }
                }
            }
        }
    }

    @Override
    public float getBrightness(int x, int y, int z) {
        return brightnessTable[this.getRawBrightness(x, y, z)];
    }

    public boolean isSunny() {
        return this.ambientDarkness < 4;
    }

    public HitResult rayTrace(Vec3d from, Vec3d to) {
        return this.rayTrace(from, to, false);
    }

    public HitResult rayTrace(Vec3d from, Vec3d to, boolean allowLiquids) {
        if (Double.isNaN(from.x) || Double.isNaN(from.y) || Double.isNaN(from.z)) {
            return null;
        } else if (!Double.isNaN(to.x) && !Double.isNaN(to.y) && !Double.isNaN(to.z)) {
            int var4 = MathHelper.floor(to.x);
            int var5 = MathHelper.floor(to.y);
            int var6 = MathHelper.floor(to.z);
            int var7 = MathHelper.floor(from.x);
            int var8 = MathHelper.floor(from.y);
            int var9 = MathHelper.floor(from.z);
            int var10 = 20;

            while (var10-- >= 0) {
                if (Double.isNaN(from.x) || Double.isNaN(from.y) || Double.isNaN(from.z)) {
                    return null;
                }

                if (var7 == var4 && var8 == var5 && var9 == var6) {
                    return null;
                }

                double var11 = 999.0;
                double var13 = 999.0;
                double var15 = 999.0;
                if (var4 > var7) {
                    var11 = var7 + 1.0;
                }

                if (var4 < var7) {
                    var11 = var7 + 0.0;
                }

                if (var5 > var8) {
                    var13 = var8 + 1.0;
                }

                if (var5 < var8) {
                    var13 = var8 + 0.0;
                }

                if (var6 > var9) {
                    var15 = var9 + 1.0;
                }

                if (var6 < var9) {
                    var15 = var9 + 0.0;
                }

                double var17 = 999.0;
                double var19 = 999.0;
                double var21 = 999.0;
                double var23 = to.x - from.x;
                double var25 = to.y - from.y;
                double var27 = to.z - from.z;
                if (var11 != 999.0) {
                    var17 = (var11 - from.x) / var23;
                }

                if (var13 != 999.0) {
                    var19 = (var13 - from.y) / var25;
                }

                if (var15 != 999.0) {
                    var21 = (var15 - from.z) / var27;
                }

                byte var29 = 0;
                if (var17 < var19 && var17 < var21) {
                    if (var4 > var7) {
                        var29 = 4;
                    } else {
                        var29 = 5;
                    }

                    from.x = var11;
                    from.y += var25 * var17;
                    from.z += var27 * var17;
                } else if (var19 < var21) {
                    if (var5 > var8) {
                        var29 = 0;
                    } else {
                        var29 = 1;
                    }

                    from.x += var23 * var19;
                    from.y = var13;
                    from.z += var27 * var19;
                } else {
                    if (var6 > var9) {
                        var29 = 2;
                    } else {
                        var29 = 3;
                    }

                    from.x += var23 * var21;
                    from.y += var25 * var21;
                    from.z = var15;
                }

                Vec3d var30 = Vec3d.fromPool(from.x, from.y, from.z);
                var7 = (int) (var30.x = MathHelper.floor(from.x));
                if (var29 == 5) {
                    var7--;
                    var30.x++;
                }

                var8 = (int) (var30.y = MathHelper.floor(from.y));
                if (var29 == 1) {
                    var8--;
                    var30.y++;
                }

                var9 = (int) (var30.z = MathHelper.floor(from.z));
                if (var29 == 3) {
                    var9--;
                    var30.z++;
                }

                int var31 = this.getBlock(var7, var8, var9);
                int var32 = this.getBlockMetadata(var7, var8, var9);
                Block var33 = Block.BY_ID[var31];
                if (var31 > 0 && var33.canRayTrace(var32, allowLiquids)) {
                    HitResult var34 = var33.rayTrace(this, var7, var8, var9, from, to);
                    if (var34 != null) {
                        return var34;
                    }
                }
            }

            return null;
        } else {
            return null;
        }
    }

    public void playSound(Entity source, String sound, float volume, float pitch) {
        for (int var5 = 0; var5 < this.eventListeners.size(); var5++) {
            ((WorldEventListener) this.eventListeners.get(var5))
                    .playSound(
                            sound, source.x, source.y - source.eyeHeight, source.z, volume, pitch);
        }
    }

    public void playSound(double x, double y, double z, String sound, float volume, float pitch) {
        for (int var10 = 0; var10 < this.eventListeners.size(); var10++) {
            ((WorldEventListener) this.eventListeners.get(var10))
                    .playSound(sound, x, y, z, volume, pitch);
        }
    }

    public void playRecordMusic(String record, int x, int y, int z) {
        for (int var5 = 0; var5 < this.eventListeners.size(); var5++) {
            ((WorldEventListener) this.eventListeners.get(var5)).playRecordMusic(record, x, y, z);
        }
    }

    public void addParticle(
            String type,
            double x,
            double y,
            double z,
            double velocityX,
            double velocityY,
            double velocityZ) {
        for (int var14 = 0; var14 < this.eventListeners.size(); var14++) {
            ((WorldEventListener) this.eventListeners.get(var14))
                    .addParticle(type, x, y, z, velocityX, velocityY, velocityZ);
        }
    }

    public boolean addEntity(Entity entity) {
        int var2 = MathHelper.floor(entity.x / 16.0);
        int var3 = MathHelper.floor(entity.z / 16.0);
        boolean var4 = false;
        if (entity instanceof PlayerEntity) {
            var4 = true;
        }

        if (!var4 && !this.isChunkLoadedAt(var2, var3)) {
            return false;
        } else {
            if (entity instanceof PlayerEntity) {
                this.players.add((PlayerEntity) entity);
                System.out.println("Player count: " + this.players.size());
            }

            this.getChunkAt(var2, var3).addEntity(entity);
            this.entities.add(entity);
            this.notifyEntityAdded(entity);
            return true;
        }
    }

    protected void notifyEntityAdded(Entity entity) {
        for (int var2 = 0; var2 < this.eventListeners.size(); var2++) {
            ((WorldEventListener) this.eventListeners.get(var2)).notifyEntityAdded(entity);
        }
    }

    protected void notifyEntityRemoved(Entity entity) {
        for (int var2 = 0; var2 < this.eventListeners.size(); var2++) {
            ((WorldEventListener) this.eventListeners.get(var2)).notifyEntityRemoved(entity);
        }
    }

    public void removeEntity(Entity entity) {
        entity.remove();
        if (entity instanceof PlayerEntity) {
            this.players.remove((PlayerEntity) entity);
            System.out.println("Player count: " + this.players.size());
        }
    }

    public void addEventListener(WorldEventListener listener) {
        this.eventListeners.add(listener);
    }

    public void removeEventListener(WorldEventListener listener) {
        this.eventListeners.remove(listener);
    }

    public List getCollisions(Entity entity, Box shape) {
        this.collisions.clear();
        int var3 = MathHelper.floor(shape.minX);
        int var4 = MathHelper.floor(shape.maxX + 1.0);
        int var5 = MathHelper.floor(shape.minY);
        int var6 = MathHelper.floor(shape.maxY + 1.0);
        int var7 = MathHelper.floor(shape.minZ);
        int var8 = MathHelper.floor(shape.maxZ + 1.0);

        for (int var9 = var3; var9 < var4; var9++) {
            for (int var10 = var7; var10 < var8; var10++) {
                if (this.isChunkLoaded(var9, 64, var10)) {
                    for (int var11 = var5 - 1; var11 < var6; var11++) {
                        Block var12 = Block.BY_ID[this.getBlock(var9, var11, var10)];
                        if (var12 != null) {
                            var12.addCollisions(this, var9, var11, var10, shape, this.collisions);
                        }
                    }
                }
            }
        }

        double var14 = 0.25;
        List var15 = this.getEntities(entity, shape.grown(var14, var14, var14));

        for (int var16 = 0; var16 < var15.size(); var16++) {
            Box var13 = ((Entity) var15.get(var16)).getCollisionShape();
            if (var13 != null && var13.intersects(shape)) {
                this.collisions.add(var13);
            }

            var13 = entity.getCollisionAgainstShape((Entity) var15.get(var16));
            if (var13 != null && var13.intersects(shape)) {
                this.collisions.add(var13);
            }
        }

        return this.collisions;
    }

    public int calculateAmbientDarkness(float tickDelta) {
        float var2 = this.getTimeOfDay(tickDelta);
        float var3 = 1.0F - (MathHelper.cos(var2 * (float) Math.PI * 2.0F) * 2.0F + 0.5F);
        if (var3 < 0.0F) {
            var3 = 0.0F;
        }

        if (var3 > 1.0F) {
            var3 = 1.0F;
        }

        return (int) (var3 * 11.0F);
    }

    public Vec3d getSkyColor(float tickDelta) {
        float var2 = this.getTimeOfDay(tickDelta);
        float var3 = MathHelper.cos(var2 * (float) Math.PI * 2.0F) * 2.0F + 0.5F;
        if (var3 < 0.0F) {
            var3 = 0.0F;
        }

        if (var3 > 1.0F) {
            var3 = 1.0F;
        }

        float var4 = (float) (this.skyColor >> 16 & 255L) / 255.0F;
        float var5 = (float) (this.skyColor >> 8 & 255L) / 255.0F;
        float var6 = (float) (this.skyColor & 255L) / 255.0F;
        var4 *= var3;
        var5 *= var3;
        var6 *= var3;
        return Vec3d.fromPool(var4, var5, var6);
    }

    public float getTimeOfDay(float tickDelta) {
        int var2 = (int) (this.ticks % 24000L);
        float var3 = (var2 + tickDelta) / 24000.0F - 0.25F;
        if (var3 < 0.0F) {
            var3++;
        }

        if (var3 > 1.0F) {
            var3--;
        }

        float var5 = 1.0F - (float) ((Math.cos(var3 * Math.PI) + 1.0) / 2.0);
        return var3 + (var5 - var3) / 3.0F;
    }

    public Vec3d getCloudColor(float tickDelta) {
        float var2 = this.getTimeOfDay(tickDelta);
        float var3 = MathHelper.cos(var2 * (float) Math.PI * 2.0F) * 2.0F + 0.5F;
        if (var3 < 0.0F) {
            var3 = 0.0F;
        }

        if (var3 > 1.0F) {
            var3 = 1.0F;
        }

        float var4 = (float) (this.cloudColor >> 16 & 255L) / 255.0F;
        float var5 = (float) (this.cloudColor >> 8 & 255L) / 255.0F;
        float var6 = (float) (this.cloudColor & 255L) / 255.0F;
        var4 *= var3 * 0.9F + 0.1F;
        var5 *= var3 * 0.9F + 0.1F;
        var6 *= var3 * 0.85F + 0.15F;
        return Vec3d.fromPool(var4, var5, var6);
    }

    public Vec3d getFogColor(float tickDelta) {
        float var2 = this.getTimeOfDay(tickDelta);
        float var3 = MathHelper.cos(var2 * (float) Math.PI * 2.0F) * 2.0F + 0.5F;
        if (var3 < 0.0F) {
            var3 = 0.0F;
        }

        if (var3 > 1.0F) {
            var3 = 1.0F;
        }

        float var4 = (float) (this.fogColor >> 16 & 255L) / 255.0F;
        float var5 = (float) (this.fogColor >> 8 & 255L) / 255.0F;
        float var6 = (float) (this.fogColor & 255L) / 255.0F;
        var4 *= var3 * 0.94F + 0.06F;
        var5 *= var3 * 0.94F + 0.06F;
        var6 *= var3 * 0.91F + 0.09F;
        return Vec3d.fromPool(var4, var5, var6);
    }

    public int getSurfaceHeight(int x, int z) {
        WorldChunk var3 = this.getChunk(x, z);
        int var4 = 127;
        x &= 15;

        for (int var7 = z & 15; var4 > 0; var4--) {
            int var5 = var3.getBlockAt(x, var4, var7);
            if (var5 != 0
                    && (Block.BY_ID[var5].material.blocksMovement()
                            || Block.BY_ID[var5].material.isLiquid())) {
                return var4 + 1;
            }
        }

        return -1;
    }

    public int getPrecipitationHeight(int x, int z) {
        return this.getChunk(x, z).getHeight(x & 15, z & 15);
    }

    public float getStarBrightness(float tickDelta) {
        float var2 = this.getTimeOfDay(tickDelta);
        float var3 = 1.0F - (MathHelper.cos(var2 * (float) Math.PI * 2.0F) * 2.0F + 0.75F);
        if (var3 < 0.0F) {
            var3 = 0.0F;
        }

        if (var3 > 1.0F) {
            var3 = 1.0F;
        }

        return var3 * var3 * 0.5F;
    }

    public void scheduleTick(int x, int y, int z, int block) {
        ScheduledTick var5 = new ScheduledTick(x, y, z, block);
        byte var6 = 8;
        if (this.isAreaLoaded(x - var6, y - var6, z - var6, x + var6, y + var6, z + var6)) {
            if (block > 0) {
                var5.setTime(Block.BY_ID[block].getTickRate() + this.ticks);
            }

            if (!this.scheduledTicks.contains(var5)) {
                this.scheduledTicks.add(var5);
                this.scheduledTicksInOrder.add(var5);
            }
        }
    }

    public void tickEntities() {
        this.entities.removeAll(this.entitiesToRemove);

        for (int var1 = 0; var1 < this.entitiesToRemove.size(); var1++) {
            Entity var2 = (Entity) this.entitiesToRemove.get(var1);
            int var3 = var2.chunkX;
            int var4 = var2.chunkZ;
            if (var2.inChunk && this.isChunkLoadedAt(var3, var4)) {
                this.getChunkAt(var3, var4).removeEntity(var2);
            }
        }

        for (int var5 = 0; var5 < this.entitiesToRemove.size(); var5++) {
            this.notifyEntityRemoved((Entity) this.entitiesToRemove.get(var5));
        }

        this.entitiesToRemove.clear();

        for (int var6 = 0; var6 < this.entities.size(); var6++) {
            Entity var8 = (Entity) this.entities.get(var6);
            if (var8.vehicle != null) {
                if (!var8.vehicle.removed && var8.vehicle.rider == var8) {
                    continue;
                }

                var8.vehicle.rider = null;
                var8.vehicle = null;
            }

            if (!var8.removed) {
                this.tickEntity(var8);
            }

            if (var8.removed) {
                int var10 = var8.chunkX;
                int var11 = var8.chunkZ;
                if (var8.inChunk && this.isChunkLoadedAt(var10, var11)) {
                    this.getChunkAt(var10, var11).removeEntity(var8);
                }

                this.entities.remove(var6--);
                this.notifyEntityRemoved(var8);
            }
        }

        for (int var7 = 0; var7 < this.blockEntities.size(); var7++) {
            BlockEntity var9 = (BlockEntity) this.blockEntities.get(var7);
            var9.tick();
        }
    }

    protected void tickEntity(Entity entity) {
        int var2 = MathHelper.floor(entity.x);
        int var3 = MathHelper.floor(entity.z);
        byte var4 = 16;
        if (this.isAreaLoaded(var2 - var4, 0, var3 - var4, var2 + var4, 128, var3 + var4)) {
            entity.prevX = entity.x;
            entity.prevY = entity.y;
            entity.prevZ = entity.z;
            entity.lastYaw = entity.yaw;
            entity.lastPitch = entity.pitch;
            if (entity.vehicle != null) {
                entity.rideTick();
            } else {
                entity.tick();
            }

            int var5 = MathHelper.floor(entity.x / 16.0);
            int var6 = MathHelper.floor(entity.y / 16.0);
            int var7 = MathHelper.floor(entity.z / 16.0);
            if (!entity.inChunk
                    || entity.chunkX != var5
                    || entity.chunkY != var6
                    || entity.chunkZ != var7) {
                if (entity.inChunk && this.isChunkLoadedAt(entity.chunkX, entity.chunkZ)) {
                    this.getChunkAt(entity.chunkX, entity.chunkZ)
                            .removeEntity(entity, entity.chunkY);
                }

                if (this.isChunkLoadedAt(var5, var7)) {
                    this.getChunkAt(var5, var7).addEntity(entity);
                } else {
                    entity.inChunk = false;
                    System.out.println("Removing entity because it's not in a chunk!!");
                    entity.remove();
                }
            }

            if (entity.rider != null) {
                if (!entity.rider.removed && entity.rider.vehicle == entity) {
                    this.tickEntity(entity.rider);
                } else {
                    entity.rider.vehicle = null;
                    entity.rider = null;
                }
            }

            if (Double.isNaN(entity.x) || Double.isInfinite(entity.x)) {
                entity.x = entity.prevX;
            }

            if (Double.isNaN(entity.y) || Double.isInfinite(entity.y)) {
                entity.y = entity.prevY;
            }

            if (Double.isNaN(entity.z) || Double.isInfinite(entity.z)) {
                entity.z = entity.prevZ;
            }

            if (Double.isNaN(entity.pitch) || Double.isInfinite(entity.pitch)) {
                entity.pitch = entity.lastPitch;
            }

            if (Double.isNaN(entity.yaw) || Double.isInfinite(entity.yaw)) {
                entity.yaw = entity.lastYaw;
            }
        }
    }

    public boolean isUnobstructed(Box bounds) {
        List var2 = this.getEntities(null, bounds);

        for (int var3 = 0; var3 < var2.size(); var3++) {
            Entity var4 = (Entity) var2.get(var3);
            if (!var4.removed && var4.blocksBuilding) {
                return false;
            }
        }

        return true;
    }

    public boolean containsLiquid(Box bounds) {
        int var2 = MathHelper.floor(bounds.minX);
        int var3 = MathHelper.floor(bounds.maxX + 1.0);
        int var4 = MathHelper.floor(bounds.minY);
        int var5 = MathHelper.floor(bounds.maxY + 1.0);
        int var6 = MathHelper.floor(bounds.minZ);
        int var7 = MathHelper.floor(bounds.maxZ + 1.0);
        if (bounds.minX < 0.0) {
            var2--;
        }

        if (bounds.minY < 0.0) {
            var4--;
        }

        if (bounds.minZ < 0.0) {
            var6--;
        }

        for (int var8 = var2; var8 < var3; var8++) {
            for (int var9 = var4; var9 < var5; var9++) {
                for (int var10 = var6; var10 < var7; var10++) {
                    Block var11 = Block.BY_ID[this.getBlock(var8, var9, var10)];
                    if (var11 != null && var11.material.isLiquid()) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    public boolean containsFireSource(Box bounds) {
        int var2 = MathHelper.floor(bounds.minX);
        int var3 = MathHelper.floor(bounds.maxX + 1.0);
        int var4 = MathHelper.floor(bounds.minY);
        int var5 = MathHelper.floor(bounds.maxY + 1.0);
        int var6 = MathHelper.floor(bounds.minZ);
        int var7 = MathHelper.floor(bounds.maxZ + 1.0);

        for (int var8 = var2; var8 < var3; var8++) {
            for (int var9 = var4; var9 < var5; var9++) {
                for (int var10 = var6; var10 < var7; var10++) {
                    int var11 = this.getBlock(var8, var9, var10);
                    if (var11 == Block.FIRE.id
                            || var11 == Block.FLOWING_LAVA.id
                            || var11 == Block.LAVA.id) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    public boolean applyLiquidDrag(Box bounds, Material material, Entity entity) {
        int var4 = MathHelper.floor(bounds.minX);
        int var5 = MathHelper.floor(bounds.maxX + 1.0);
        int var6 = MathHelper.floor(bounds.minY);
        int var7 = MathHelper.floor(bounds.maxY + 1.0);
        int var8 = MathHelper.floor(bounds.minZ);
        int var9 = MathHelper.floor(bounds.maxZ + 1.0);
        boolean var10 = false;
        Vec3d var11 = Vec3d.fromPool(0.0, 0.0, 0.0);

        for (int var12 = var4; var12 < var5; var12++) {
            for (int var13 = var6; var13 < var7; var13++) {
                for (int var14 = var8; var14 < var9; var14++) {
                    Block var15 = Block.BY_ID[this.getBlock(var12, var13, var14)];
                    if (var15 != null && var15.material == material) {
                        double var16 =
                                var13
                                        + 1
                                        - LiquidBlock.getHeightLoss(
                                                this.getBlockMetadata(var12, var13, var14));
                        if (var7 >= var16) {
                            var10 = true;
                            var15.applyMaterialDrag(this, var12, var13, var14, entity, var11);
                        }
                    }
                }
            }
        }

        if (var11.length() > 0.0) {
            var11 = var11.normalize();
            double var19 = 0.004;
            entity.velocityX = entity.velocityX + var11.x * var19;
            entity.velocityY = entity.velocityY + var11.y * var19;
            entity.velocityZ = entity.velocityZ + var11.z * var19;
        }

        return var10;
    }

    public boolean containsMaterial(Box bounds, Material material) {
        int var3 = MathHelper.floor(bounds.minX);
        int var4 = MathHelper.floor(bounds.maxX + 1.0);
        int var5 = MathHelper.floor(bounds.minY);
        int var6 = MathHelper.floor(bounds.maxY + 1.0);
        int var7 = MathHelper.floor(bounds.minZ);
        int var8 = MathHelper.floor(bounds.maxZ + 1.0);

        for (int var9 = var3; var9 < var4; var9++) {
            for (int var10 = var5; var10 < var6; var10++) {
                for (int var11 = var7; var11 < var8; var11++) {
                    Block var12 = Block.BY_ID[this.getBlock(var9, var10, var11)];
                    if (var12 != null && var12.material == material) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    public boolean containsLiquid(Box bounds, Material material) {
        int var3 = MathHelper.floor(bounds.minX);
        int var4 = MathHelper.floor(bounds.maxX + 1.0);
        int var5 = MathHelper.floor(bounds.minY);
        int var6 = MathHelper.floor(bounds.maxY + 1.0);
        int var7 = MathHelper.floor(bounds.minZ);
        int var8 = MathHelper.floor(bounds.maxZ + 1.0);

        for (int var9 = var3; var9 < var4; var9++) {
            for (int var10 = var5; var10 < var6; var10++) {
                for (int var11 = var7; var11 < var8; var11++) {
                    Block var12 = Block.BY_ID[this.getBlock(var9, var10, var11)];
                    if (var12 != null && var12.material == material) {
                        int var13 = this.getBlockMetadata(var9, var10, var11);
                        double var14 = var10 + 1;
                        if (var13 < 8) {
                            var14 = var10 + 1 - var13 / 8.0;
                        }

                        if (var14 >= bounds.minY) {
                            return true;
                        }
                    }
                }
            }
        }

        return false;
    }

    public void explode(Entity source, double x, double y, double z, float power) {
        new Explosion().damageEntities(this, source, x, y, z, power);
    }

    public float getBlockDensity(Vec3d pos, Box bounds) {
        double var3 = 1.0 / ((bounds.maxX - bounds.minX) * 2.0 + 1.0);
        double var5 = 1.0 / ((bounds.maxY - bounds.minY) * 2.0 + 1.0);
        double var7 = 1.0 / ((bounds.maxZ - bounds.minZ) * 2.0 + 1.0);
        int var9 = 0;
        int var10 = 0;

        for (float var11 = 0.0F; var11 <= 1.0F; var11 = (float) (var11 + var3)) {
            for (float var12 = 0.0F; var12 <= 1.0F; var12 = (float) (var12 + var5)) {
                for (float var13 = 0.0F; var13 <= 1.0F; var13 = (float) (var13 + var7)) {
                    double var14 = bounds.minX + (bounds.maxX - bounds.minX) * var11;
                    double var16 = bounds.minY + (bounds.maxY - bounds.minY) * var12;
                    double var18 = bounds.minZ + (bounds.maxZ - bounds.minZ) * var13;
                    if (this.rayTrace(Vec3d.fromPool(var14, var16, var18), pos) == null) {
                        var9++;
                    }

                    var10++;
                }
            }
        }

        return (float) var9 / var10;
    }

    public void extinguishFire(int x, int y, int z, int face) {
        if (face == 0) {
            y--;
        }

        if (face == 1) {
            y++;
        }

        if (face == 2) {
            z--;
        }

        if (face == 3) {
            z++;
        }

        if (face == 4) {
            x--;
        }

        if (face == 5) {
            x++;
        }

        if (this.getBlock(x, y, z) == Block.FIRE.id) {
            this.playSound(
                    x + 0.5F,
                    y + 0.5F,
                    z + 0.5F,
                    "random.fizz",
                    0.5F,
                    2.6F + (this.random.nextFloat() - this.random.nextFloat()) * 0.8F);
            this.setBlock(x, y, z, 0);
        }
    }

    public Entity getEntityOfSubtype(Class type) {
        return null;
    }

    public String getDebugInfo() {
        return "All: " + this.entities.size();
    }

    @Override
    public BlockEntity getBlockEntity(int x, int y, int z) {
        WorldChunk var4 = this.getChunkAt(x >> 4, z >> 4);
        return var4 != null ? var4.getBlockEntityAt(x & 15, y, z & 15) : null;
    }

    public void setBlockEntity(int x, int y, int z, BlockEntity blockEntity) {
        WorldChunk var5 = this.getChunkAt(x >> 4, z >> 4);
        if (var5 != null) {
            var5.setBlockEntityAt(x & 15, y, z & 15, blockEntity);
        }
    }

    public void removeBlockEntity(int x, int y, int z) {
        WorldChunk var4 = this.getChunkAt(x >> 4, z >> 4);
        if (var4 != null) {
            var4.removeBlockEntityAt(x & 15, y, z & 15);
        }
    }

    @Override
    public boolean isSolidBlock(int x, int y, int z) {
        Block var4 = Block.BY_ID[this.getBlock(x, y, z)];
        return var4 == null ? false : var4.isSolid();
    }

    public void forceSave(ProgressListener progressListener) {
        this.save(true, progressListener);
    }

    public boolean doLightUpdates() {
        int var1 = 1000;

        while (this.lightUpdates.size() > 0) {
            if (--var1 <= 0) {
                return true;
            }

            ((LightUpdate) this.lightUpdates.remove(this.lightUpdates.size() - 1)).run(this);
        }

        return false;
    }

    public void updateLight(
            LightType type, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.updateLight(type, minX, minY, minZ, maxX, maxY, maxZ, true);
    }

    public void updateLight(
            LightType type,
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ,
            boolean expand) {
        int var9 = (maxX + minX) / 2;
        int var10 = (maxZ + minZ) / 2;
        if (this.isChunkLoaded(var9, 64, var10)) {
            int var11 = this.lightUpdates.size();
            if (expand) {
                int var12 = 4;
                if (var12 > var11) {
                    var12 = var11;
                }

                for (int var13 = 0; var13 < var12; var13++) {
                    LightUpdate var14 =
                            (LightUpdate)
                                    this.lightUpdates.get(this.lightUpdates.size() - var13 - 1);
                    if (var14.type == type && var14.expand(minX, minY, minZ, maxX, maxY, maxZ)) {
                        return;
                    }
                }
            }

            this.lightUpdates.add(new LightUpdate(type, minX, minY, minZ, maxX, maxY, maxZ));
            if (this.lightUpdates.size() > 100000) {
                while (this.lightUpdates.size() > 50000) {
                    this.doLightUpdates();
                }
            }
        }
    }

    public void initAmbientDarkness() {
        int var1 = this.calculateAmbientDarkness(1.0F);
        if (var1 != this.ambientDarkness) {
            this.ambientDarkness = var1;
        }
    }

    public void tick() {
        this.chunkSource.tick();
        int var1 = this.calculateAmbientDarkness(1.0F);
        if (var1 != this.ambientDarkness) {
            this.ambientDarkness = var1;

            for (int var2 = 0; var2 < this.eventListeners.size(); var2++) {
                ((WorldEventListener) this.eventListeners.get(var2)).notifyAmbientDarknessChanged();
            }
        }

        this.ticks++;
        if (this.ticks % this.lastSaveTime == 0L) {
            this.save(false, null);
        }

        this.doScheduledTicks(false);
        this.tickChunks();
    }

    protected void tickChunks() {
        this.tickingChunks.clear();

        for (int var1 = 0; var1 < this.players.size(); var1++) {
            PlayerEntity var2 = (PlayerEntity) this.players.get(var1);
            int var3 = MathHelper.floor(var2.x / 16.0);
            int var4 = MathHelper.floor(var2.z / 16.0);
            byte var5 = 9;

            for (int var6 = -var5; var6 <= var5; var6++) {
                for (int var7 = -var5; var7 <= var5; var7++) {
                    this.tickingChunks.add(new ChunkPos(var6 + var3, var7 + var4));
                }
            }
        }

        if (this.ambientSoundCooldown > 0) {
            this.ambientSoundCooldown--;
        }

        for (ChunkPos var13 : this.tickingChunks) {
            int var14 = var13.x * 16;
            int var15 = var13.z * 16;
            WorldChunk var16 = this.getChunkAt(var13.x, var13.z);
            if (this.ambientSoundCooldown == 0) {
                this.randomTickLCG = this.randomTickLCG * 3 + this.randomTickLCGIncrement;
                int var17 = this.randomTickLCG >> 2;
                int var20 = var17 & 15;
                int var8 = var17 >> 8 & 15;
                int var9 = var17 >> 16 & 127;
                int var10 = var16.getBlockAt(var20, var9, var8);
                var20 += var14;
                var8 += var15;
                if (var10 == 0
                        && this.getRawBrightness(var20, var9, var8) <= this.random.nextInt(8)
                        && this.getLight(LightType.SKY, var20, var9, var8) <= 0) {
                    PlayerEntity var11 =
                            this.getNearestPlayer(var20 + 0.5, var9 + 0.5, var8 + 0.5, 8.0);
                    if (var11 != null
                            && var11.squaredDistanceTo(var20 + 0.5, var9 + 0.5, var8 + 0.5) > 4.0) {
                        this.playSound(
                                var20 + 0.5,
                                var9 + 0.5,
                                var8 + 0.5,
                                "ambient.cave.cave",
                                0.7F,
                                0.8F + this.random.nextFloat() * 0.2F);
                        this.ambientSoundCooldown = this.random.nextInt(12000) + 6000;
                    }
                }
            }

            if (this.snowCovered && this.random.nextInt(4) == 0) {
                this.randomTickLCG = this.randomTickLCG * 3 + this.randomTickLCGIncrement;
                int var18 = this.randomTickLCG >> 2;
                int var22 = var18 & 15;
                int var25 = var18 >> 8 & 15;
                int var27 = this.getSurfaceHeight(var22 + var14, var25 + var15);
                if (var27 >= 0
                        && var27 < 128
                        && var16.getLightAt(LightType.BLOCK, var22, var27, var25) < 10) {
                    int var29 = var16.getBlockAt(var22, var27 - 1, var25);
                    if (var16.getBlockAt(var22, var27, var25) == 0
                            && Block.SNOW_LAYER.canBePlaced(
                                    this, var22 + var14, var27, var25 + var15)) {
                        this.setBlock(var22 + var14, var27, var25 + var15, Block.SNOW_LAYER.id);
                    }

                    if (var29 == Block.WATER.id
                            && var16.getBlockMetadataAt(var22, var27 - 1, var25) == 0) {
                        this.setBlock(var22 + var14, var27 - 1, var25 + var15, Block.ICE.id);
                    }
                }
            }

            for (int var19 = 0; var19 < 80; var19++) {
                this.randomTickLCG = this.randomTickLCG * 3 + this.randomTickLCGIncrement;
                int var23 = this.randomTickLCG >> 2;
                int var26 = var23 & 15;
                int var28 = var23 >> 8 & 15;
                int var30 = var23 >> 16 & 127;
                byte var31 = var16.blocks[var26 << 11 | var28 << 7 | var30];
                if (Block.TICKS_RANDOMLY[var31]) {
                    Block.BY_ID[var31].tick(this, var26 + var14, var30, var28 + var15, this.random);
                }
            }
        }
    }

    public boolean doScheduledTicks(boolean flush) {
        int var2 = this.scheduledTicksInOrder.size();
        if (var2 != this.scheduledTicks.size()) {
            throw new IllegalStateException("TickNextTick list out of synch");
        } else {
            if (var2 > 1000) {
                var2 = 1000;
            }

            for (int var3 = 0; var3 < var2; var3++) {
                ScheduledTick var4 = (ScheduledTick) this.scheduledTicksInOrder.first();
                if (!flush && var4.time > this.ticks) {
                    break;
                }

                this.scheduledTicksInOrder.remove(var4);
                this.scheduledTicks.remove(var4);
                byte var5 = 8;
                if (this.isAreaLoaded(
                        var4.x - var5,
                        var4.y - var5,
                        var4.z - var5,
                        var4.x + var5,
                        var4.y + var5,
                        var4.z + var5)) {
                    int var6 = this.getBlock(var4.x, var4.y, var4.z);
                    if (var6 == var4.block && var6 > 0) {
                        Block.BY_ID[var6].tick(this, var4.x, var4.y, var4.z, this.random);
                    }
                }
            }

            return this.scheduledTicksInOrder.size() != 0;
        }
    }

    public void doRandomDisplayTicks(int x, int y, int z) {
        byte var4 = 16;
        Random var5 = new Random();

        for (int var6 = 0; var6 < 1000; var6++) {
            int var7 = x + this.random.nextInt(var4) - this.random.nextInt(var4);
            int var8 = y + this.random.nextInt(var4) - this.random.nextInt(var4);
            int var9 = z + this.random.nextInt(var4) - this.random.nextInt(var4);
            int var10 = this.getBlock(var7, var8, var9);
            if (var10 > 0) {
                Block.BY_ID[var10].randomDisplayTick(this, var7, var8, var9, var5);
            }
        }
    }

    public List getEntities(Entity exclude, Box bounds) {
        this.entitiesInArea.clear();
        int var3 = MathHelper.floor((bounds.minX - 2.0) / 16.0);
        int var4 = MathHelper.floor((bounds.maxX + 2.0) / 16.0);
        int var5 = MathHelper.floor((bounds.minZ - 2.0) / 16.0);
        int var6 = MathHelper.floor((bounds.maxZ + 2.0) / 16.0);

        for (int var7 = var3; var7 <= var4; var7++) {
            for (int var8 = var5; var8 <= var6; var8++) {
                if (this.isChunkLoadedAt(var7, var8)) {
                    this.getChunkAt(var7, var8).getEntities(exclude, bounds, this.entitiesInArea);
                }
            }
        }

        return this.entitiesInArea;
    }

    public List getEntitiesOfType(Class type, Box bounds) {
        int var3 = MathHelper.floor((bounds.minX - 2.0) / 16.0);
        int var4 = MathHelper.floor((bounds.maxX + 2.0) / 16.0);
        int var5 = MathHelper.floor((bounds.minZ - 2.0) / 16.0);
        int var6 = MathHelper.floor((bounds.maxZ + 2.0) / 16.0);
        ArrayList var7 = new ArrayList();

        for (int var8 = var3; var8 <= var4; var8++) {
            for (int var9 = var5; var9 <= var6; var9++) {
                if (this.isChunkLoadedAt(var8, var9)) {
                    this.getChunkAt(var8, var9).getEntitiesOfType(type, bounds, var7);
                }
            }
        }

        return var7;
    }

    public List getEntities() {
        return this.entities;
    }

    public void notifyBlockEntityChanged(int x, int y, int z, BlockEntity blockEntity) {
        if (this.isChunkLoaded(x, y, z)) {
            this.getChunk(x, z).markDirty();
        }

        for (int var5 = 0; var5 < this.eventListeners.size(); var5++) {
            ((WorldEventListener) this.eventListeners.get(var5))
                    .notifyBlockEntityChanged(x, y, z, blockEntity);
        }
    }

    public int getEntityCount(Class type) {
        int var2 = 0;

        for (int var3 = 0; var3 < this.entities.size(); var3++) {
            Entity var4 = (Entity) this.entities.get(var3);
            if (type.isAssignableFrom(var4.getClass())) {
                var2++;
            }
        }

        return var2;
    }

    public void loadEntities(List entities) {
        this.entities.addAll(entities);

        for (int var2 = 0; var2 < entities.size(); var2++) {
            this.notifyEntityAdded((Entity) entities.get(var2));
        }
    }

    public void unloadEntities(List entities) {
        this.entitiesToRemove.addAll(entities);
    }

    public void prepare() {
        while (this.chunkSource.tick()) {}
    }

    public boolean canPlace(int block, int x, int y, int z, boolean skipCollisionChecks) {
        int var6 = this.getBlock(x, y, z);
        Block var7 = Block.BY_ID[var6];
        Block var8 = Block.BY_ID[block];
        Box var9 = var8.getCollisionShape(this, x, y, z);
        if (skipCollisionChecks) {
            var9 = null;
        }

        if (var9 != null && !this.isUnobstructed(var9)) {
            return false;
        } else {
            return var7 == Block.FLOWING_WATER
                            || var7 == Block.WATER
                            || var7 == Block.FLOWING_LAVA
                            || var7 == Block.LAVA
                            || var7 == Block.FIRE
                            || var7 == Block.SNOW_LAYER
                    ? true
                    : block > 0 && var7 == null && var8.canBePlaced(this, x, y, z);
        }
    }

    public Path findPath(Entity entity, Entity target, float range) {
        int var4 = MathHelper.floor(entity.x);
        int var5 = MathHelper.floor(entity.y);
        int var6 = MathHelper.floor(entity.z);
        int var7 = (int) (range + 16.0F);
        int var8 = var4 - var7;
        int var9 = var5 - var7;
        int var10 = var6 - var7;
        int var11 = var4 + var7;
        int var12 = var5 + var7;
        int var13 = var6 + var7;
        WorldRegion var14 = new WorldRegion(this, var8, var9, var10, var11, var12, var13);
        return new PathFinder(var14).findPath(entity, target, range);
    }

    public Path findPath(Entity entity, int x, int y, int z, float range) {
        int var6 = MathHelper.floor(entity.x);
        int var7 = MathHelper.floor(entity.y);
        int var8 = MathHelper.floor(entity.z);
        int var9 = (int) (range + 8.0F);
        int var10 = var6 - var9;
        int var11 = var7 - var9;
        int var12 = var8 - var9;
        int var13 = var6 + var9;
        int var14 = var7 + var9;
        int var15 = var8 + var9;
        WorldRegion var16 = new WorldRegion(this, var10, var11, var12, var13, var14, var15);
        return new PathFinder(var16).findPath(entity, x, y, z, range);
    }

    public boolean hasDirectSignal(int x, int y, int z, int dir) {
        int var5 = this.getBlock(x, y, z);
        return var5 == 0 ? false : Block.BY_ID[var5].hasDirectSignal(this, x, y, z, dir);
    }

    public boolean hasDirectNeighborSignal(int x, int y, int z) {
        if (this.hasDirectSignal(x, y - 1, z, 0)) {
            return true;
        } else if (this.hasDirectSignal(x, y + 1, z, 1)) {
            return true;
        } else if (this.hasDirectSignal(x, y, z - 1, 2)) {
            return true;
        } else if (this.hasDirectSignal(x, y, z + 1, 3)) {
            return true;
        } else {
            return this.hasDirectSignal(x - 1, y, z, 4)
                    ? true
                    : this.hasDirectSignal(x + 1, y, z, 5);
        }
    }

    public boolean hasSignal(int x, int y, int z, int dir) {
        if (this.isSolidBlock(x, y, z)) {
            return this.hasDirectNeighborSignal(x, y, z);
        } else {
            int var5 = this.getBlock(x, y, z);
            return var5 == 0 ? false : Block.BY_ID[var5].hasSignal(this, x, y, z, dir);
        }
    }

    public boolean hasNeighborSignal(int x, int y, int z) {
        if (this.hasSignal(x, y - 1, z, 0)) {
            return true;
        } else if (this.hasSignal(x, y + 1, z, 1)) {
            return true;
        } else if (this.hasSignal(x, y, z - 1, 2)) {
            return true;
        } else if (this.hasSignal(x, y, z + 1, 3)) {
            return true;
        } else {
            return this.hasSignal(x - 1, y, z, 4) ? true : this.hasSignal(x + 1, y, z, 5);
        }
    }

    public PlayerEntity getNearestPlayer(Entity entity, double range) {
        return this.getNearestPlayer(entity.x, entity.y, entity.z, range);
    }

    public PlayerEntity getNearestPlayer(double x, double y, double z, double range) {
        double var9 = -1.0;
        PlayerEntity var11 = null;

        for (int var12 = 0; var12 < this.players.size(); var12++) {
            PlayerEntity var13 = (PlayerEntity) this.players.get(var12);
            double var14 = var13.squaredDistanceTo(x, y, z);
            if ((range < 0.0 || var14 < range * range) && (var9 == -1.0 || var14 < var9)) {
                var9 = var14;
                var11 = var13;
            }
        }

        return var11;
    }

    public void unpackChunkData(
            int minX, int minY, int minZ, int widthX, int height, int widthZ, byte[] data) {
        int var8 = minX >> 4;
        int var9 = minZ >> 4;
        int var10 = minX + widthX - 1 >> 4;
        int var11 = minZ + widthZ - 1 >> 4;
        int var12 = 0;
        int var13 = minY;
        int var14 = minY + height;
        if (minY < 0) {
            var13 = 0;
        }

        if (var14 > 128) {
            var14 = 128;
        }

        for (int var15 = var8; var15 <= var10; var15++) {
            int var16 = minX - var15 * 16;
            int var17 = minX + widthX - var15 * 16;
            if (var16 < 0) {
                var16 = 0;
            }

            if (var17 > 16) {
                var17 = 16;
            }

            for (int var18 = var9; var18 <= var11; var18++) {
                int var19 = minZ - var18 * 16;
                int var20 = minZ + widthZ - var18 * 16;
                if (var19 < 0) {
                    var19 = 0;
                }

                if (var20 > 16) {
                    var20 = 16;
                }

                var12 =
                        this.getChunkAt(var15, var18)
                                .unpackChunkData(
                                        data, var16, var13, var19, var17, var14, var20, var12);
                this.notifyRegionChanged(
                        var15 * 16 + var16,
                        var13,
                        var18 * 16 + var19,
                        var15 * 16 + var17,
                        var14,
                        var18 * 16 + var20);
            }
        }
    }

    public void disconnect() {}

    public void checkSessionLock() {
        try {
            File var1 = new File(this.saveDir, "session.lock");
            DataInputStream var2 = new DataInputStream(new FileInputStream(var1));

            try {
                if (var2.readLong() != this.initTimeMillis) {
                    throw new SessionLockException(
                            "The save is being accessed from another location, aborting");
                }
            } finally {
                var2.close();
            }
        } catch (IOException var7) {
            throw new SessionLockException("Failed to check session lock, aborting");
        }
    }

    public void setTime(long time) {
        this.ticks = time;
    }

    public void addEntityAlways(Entity entity) {
        int var2 = MathHelper.floor(entity.x / 16.0);
        int var3 = MathHelper.floor(entity.z / 16.0);
        byte var4 = 2;

        for (int var5 = var2 - var4; var5 <= var2 + var4; var5++) {
            for (int var6 = var3 - var4; var6 <= var3 + var4; var6++) {
                this.getChunkAt(var5, var6);
            }
        }

        if (!this.entities.contains(entity)) {
            System.out.println("REINSERTING PLAYER!");
            this.entities.add(entity);
        }
    }

    static {
        float var0 = 0.05F;

        for (int var1 = 0; var1 <= 15; var1++) {
            float var2 = 1.0F - var1 / 15.0F;
            brightnessTable[var1] = (1.0F - var2) / (var2 * 3.0F + 1.0F) * (1.0F - var0) + var0;
        }
    }
}
