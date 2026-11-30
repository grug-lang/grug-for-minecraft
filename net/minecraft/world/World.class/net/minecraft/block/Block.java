package net.minecraft.block;

import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.ArrayList;
import java.util.Random;

public class Block {
    public static final Block$Sounds DEFAULT_SOUNDS = new Block$Sounds("stone", 1.0F, 1.0F);
    public static final Block$Sounds WOOD_SOUNDS = new Block$Sounds("wood", 1.0F, 1.0F);
    public static final Block$Sounds GRAVEL_SOUNDS = new Block$Sounds("gravel", 1.0F, 1.0F);
    public static final Block$Sounds GRASS_SOUNDS = new Block$Sounds("grass", 1.0F, 1.0F);
    public static final Block$Sounds STONE_SOUNDS = new Block$Sounds("stone", 1.0F, 1.0F);
    public static final Block$Sounds METAL_SOUNDS = new Block$Sounds("stone", 1.0F, 1.5F);
    public static final Block$Sounds GLASS_SOUNDS = new Block$96978149("stone", 1.0F, 1.0F);
    public static final Block$Sounds CLOTH_SOUNDS = new Block$Sounds("cloth", 1.0F, 1.0F);
    public static final Block$Sounds SAND_SOUNDS = new Block$48198598("sand", 1.0F, 1.0F);
    public static final Block[] BY_ID = new Block[256];
    public static final boolean[] TICKS_RANDOMLY = new boolean[256];
    public static final boolean[] IS_SOLID = new boolean[256];
    public static final boolean[] HAS_BLOCK_ENTITY = new boolean[256];
    public static final int[] OPACITIES = new int[256];
    public static final boolean[] IS_TRANSLUCENT = new boolean[256];
    public static final int[] LIGHT = new int[256];
    public static final Block STONE =
            new StoneBlock(1, 1)
                    .setStrength(1.5F)
                    .setBlastResistance(10.0F)
                    .setSounds(STONE_SOUNDS);
    public static final GrassBlock GRASS =
            (GrassBlock) new GrassBlock(2).setStrength(0.6F).setSounds(GRASS_SOUNDS);
    public static final Block DIRT = new DirtBlock(3, 2).setStrength(0.5F).setSounds(GRAVEL_SOUNDS);
    public static final Block COBBLESTONE =
            new Block(4, 16, Material.STONE)
                    .setStrength(2.0F)
                    .setBlastResistance(10.0F)
                    .setSounds(STONE_SOUNDS);
    public static final Block PLANKS =
            new Block(5, 4, Material.WOOD)
                    .setStrength(2.0F)
                    .setBlastResistance(5.0F)
                    .setSounds(WOOD_SOUNDS);
    public static final Block SAPLING =
            new SaplingBlock(6, 15).setStrength(0.0F).setSounds(GRASS_SOUNDS);
    public static final Block BEDROCK =
            new Block(7, 17, Material.STONE)
                    .setStrength(-1.0F)
                    .setBlastResistance(6000000.0F)
                    .setSounds(STONE_SOUNDS);
    public static final Block FLOWING_WATER =
            new FlowingLiquidBlock(8, Material.WATER).setStrength(100.0F).setOpacity(3);
    public static final Block WATER =
            new LiquidSourceBlock(9, Material.WATER).setStrength(100.0F).setOpacity(3);
    public static final Block FLOWING_LAVA =
            new FlowingLiquidBlock(10, Material.LAVA)
                    .setStrength(0.0F)
                    .setLight(1.0F)
                    .setOpacity(255);
    public static final Block LAVA =
            new LiquidSourceBlock(11, Material.LAVA)
                    .setStrength(100.0F)
                    .setLight(1.0F)
                    .setOpacity(255);
    public static final Block SAND =
            new FallingBlock(12, 18).setStrength(0.5F).setSounds(SAND_SOUNDS);
    public static final Block GRAVEL =
            new GravelBlock(13, 19).setStrength(0.6F).setSounds(GRAVEL_SOUNDS);
    public static final Block GOLD_ORE =
            new OreBlock(14, 32).setStrength(3.0F).setBlastResistance(5.0F).setSounds(STONE_SOUNDS);
    public static final Block IRON_ORE =
            new OreBlock(15, 33).setStrength(3.0F).setBlastResistance(5.0F).setSounds(STONE_SOUNDS);
    public static final Block COAL_ORE =
            new OreBlock(16, 34).setStrength(3.0F).setBlastResistance(5.0F).setSounds(STONE_SOUNDS);
    public static final Block LOG = new LogBlock(17).setStrength(2.0F).setSounds(WOOD_SOUNDS);
    public static final LeavesBlock LEAVES =
            (LeavesBlock)
                    new LeavesBlock(18, 52).setStrength(0.2F).setOpacity(1).setSounds(GRASS_SOUNDS);
    public static final Block SPONGE =
            new SpongeBlock(19).setStrength(0.6F).setSounds(GRASS_SOUNDS);
    public static final Block GLASS =
            new GlassBlock(20, 49, Material.GLASS, false).setStrength(0.3F).setSounds(GLASS_SOUNDS);
    public static final Block LAPIS_ORE = null;
    public static final Block LAPIS_BLOCK = null;
    public static final Block DISPENSER = null;
    public static final Block SANDSTONE = null;
    public static final Block NOTEBLOCK = null;
    public static final Block BED = null;
    public static final Block POWERED_RAIL = null;
    public static final Block DETECTOR_RAIL = null;
    public static final Block STICKY_PISTON = null;
    public static final Block WEB = null;
    public static final Block TALLGRASS = null;
    public static final Block DEADBUSH = null;
    public static final Block PISTON = null;
    public static final Block PISTON_HEAD = null;
    public static final Block WOOL =
            new Block(35, 64, Material.WOOL).setStrength(0.8F).setSounds(CLOTH_SOUNDS);
    public static final Block MOVING_BLOCK = null;
    public static final PlantBlock YELLOW_FLOWER =
            (PlantBlock) new PlantBlock(37, 13).setStrength(0.0F).setSounds(GRASS_SOUNDS);
    public static final PlantBlock RED_FLOWER =
            (PlantBlock) new PlantBlock(38, 12).setStrength(0.0F).setSounds(GRASS_SOUNDS);
    public static final PlantBlock BROWN_MUSHROOM =
            (PlantBlock)
                    new MushroomPlantBlock(39, 29)
                            .setStrength(0.0F)
                            .setSounds(GRASS_SOUNDS)
                            .setLight(0.125F);
    public static final PlantBlock RED_MUSHROOM =
            (PlantBlock) new MushroomPlantBlock(40, 28).setStrength(0.0F).setSounds(GRASS_SOUNDS);
    public static final Block GOLD_BLOCK =
            new MineralBlock(41, 39)
                    .setStrength(3.0F)
                    .setBlastResistance(10.0F)
                    .setSounds(METAL_SOUNDS);
    public static final Block IRON_BLOCK =
            new MineralBlock(42, 38)
                    .setStrength(5.0F)
                    .setBlastResistance(10.0F)
                    .setSounds(METAL_SOUNDS);
    public static final Block DOUBLE_STONE_SLAB =
            new StoneSlabBlock(43, true)
                    .setStrength(2.0F)
                    .setBlastResistance(10.0F)
                    .setSounds(STONE_SOUNDS);
    public static final Block STONE_SLAB =
            new StoneSlabBlock(44, false)
                    .setStrength(2.0F)
                    .setBlastResistance(10.0F)
                    .setSounds(STONE_SOUNDS);
    public static final Block BRICKS =
            new Block(45, 7, Material.STONE)
                    .setStrength(2.0F)
                    .setBlastResistance(10.0F)
                    .setSounds(STONE_SOUNDS);
    public static final Block TNT = new TntBlock(46, 8).setStrength(0.0F).setSounds(GRASS_SOUNDS);
    public static final Block BOOKSHELF =
            new BookshelfBlock(47, 35).setStrength(1.5F).setSounds(WOOD_SOUNDS);
    public static final Block MOSSY_COBBLESTONE =
            new Block(48, 36, Material.STONE)
                    .setStrength(2.0F)
                    .setBlastResistance(10.0F)
                    .setSounds(STONE_SOUNDS);
    public static final Block OBSIDIAN =
            new ObsidianBlock(49, 37)
                    .setStrength(10.0F)
                    .setBlastResistance(2000.0F)
                    .setSounds(STONE_SOUNDS);
    public static final Block TORCH =
            new TorchBlock(50, 80).setStrength(0.0F).setLight(0.9375F).setSounds(WOOD_SOUNDS);
    public static final FireBlock FIRE =
            (FireBlock)
                    new FireBlock(51, 31).setStrength(0.0F).setLight(1.0F).setSounds(WOOD_SOUNDS);
    public static final Block MOB_SPAWNER =
            new MobSpawnerBlock(52, 65).setStrength(5.0F).setSounds(METAL_SOUNDS);
    public static final Block OAK_STAIRS = new StairsBlock(53, PLANKS);
    public static final Block CHEST = new ChestBlock(54).setStrength(2.5F).setSounds(WOOD_SOUNDS);
    public static final Block REDSTONE_WIRE =
            new RedstoneWireBlock(55, 84).setStrength(0.0F).setSounds(DEFAULT_SOUNDS);
    public static final Block DIAMOND_ORE =
            new OreBlock(56, 50).setStrength(3.0F).setBlastResistance(5.0F).setSounds(STONE_SOUNDS);
    public static final Block DIAMOND_BLOCK =
            new MineralBlock(57, 40)
                    .setStrength(5.0F)
                    .setBlastResistance(10.0F)
                    .setSounds(METAL_SOUNDS);
    public static final Block CRAFTING_TABLE =
            new CraftingTableBlock(58).setStrength(2.5F).setSounds(WOOD_SOUNDS);
    public static final Block WHEAT =
            new WheatBlock(59, 88).setStrength(0.0F).setSounds(GRASS_SOUNDS);
    public static final Block FARMLAND =
            new FarmlandBlock(60).setStrength(0.6F).setSounds(GRAVEL_SOUNDS);
    public static final Block FURNACE =
            new FurnaceBlock(61, false).setStrength(3.5F).setSounds(STONE_SOUNDS);
    public static final Block LIT_FURNACE =
            new FurnaceBlock(62, true).setStrength(3.5F).setSounds(STONE_SOUNDS).setLight(0.875F);
    public static final Block STANDING_SIGN =
            new SignBlock(63, SignBlockEntity.class, true).setStrength(1.0F).setSounds(WOOD_SOUNDS);
    public static final Block WOODEN_DOOR =
            new DoorBlock(64, Material.WOOD).setStrength(3.0F).setSounds(WOOD_SOUNDS);
    public static final Block LADDER =
            new LadderBlock(65, 83).setStrength(0.4F).setSounds(WOOD_SOUNDS);
    public static final Block RAIL =
            new RailBlock(66, 128).setStrength(0.7F).setSounds(METAL_SOUNDS);
    public static final Block STONE_STAIRS = new StairsBlock(67, COBBLESTONE);
    public static final Block WALL_SIGN =
            new SignBlock(68, SignBlockEntity.class, false)
                    .setStrength(1.0F)
                    .setSounds(WOOD_SOUNDS);
    public static final Block LEVER =
            new LeverBlock(69, 96).setStrength(0.5F).setSounds(WOOD_SOUNDS);
    public static final Block STONE_PRESSURE_PLATE;
    public static final Block IRON_DOOR =
            new DoorBlock(71, Material.IRON).setStrength(5.0F).setSounds(METAL_SOUNDS);
    public static final Block WOODEN_PRESSURE_PLATE;
    public static final Block REDSTONE_ORE =
            new RedstoneOreBlock(73, 51, false)
                    .setStrength(3.0F)
                    .setBlastResistance(5.0F)
                    .setSounds(STONE_SOUNDS);
    public static final Block LIT_REDSTONE_ORE =
            new RedstoneOreBlock(74, 51, true)
                    .setLight(0.625F)
                    .setStrength(3.0F)
                    .setBlastResistance(5.0F)
                    .setSounds(STONE_SOUNDS);
    public static final Block UNLIT_REDSTONE_TORCH =
            new RedstoneTorchBlock(75, 115, false).setStrength(0.0F).setSounds(WOOD_SOUNDS);
    public static final Block REDSTONE_TORCH =
            new RedstoneTorchBlock(76, 99, true)
                    .setStrength(0.0F)
                    .setLight(0.5F)
                    .setSounds(WOOD_SOUNDS);
    public static final Block STONE_BUTTON;
    public static final Block SNOW_LAYER =
            new SnowLayerBlock(78, 66).setStrength(0.1F).setSounds(CLOTH_SOUNDS);
    public static final Block ICE =
            new IceBlock(79, 67).setStrength(0.5F).setOpacity(3).setSounds(GLASS_SOUNDS);
    public static final Block SNOW =
            new SnowBlock(80, 66).setStrength(0.2F).setSounds(CLOTH_SOUNDS);
    public static final Block CACTUS =
            new CactusBlock(81, 70).setStrength(0.4F).setSounds(CLOTH_SOUNDS);
    public static final Block CLAY =
            new ClayBlock(82, 72).setStrength(0.6F).setSounds(GRAVEL_SOUNDS);
    public static final Block REEDS =
            new SugarCaneBlock(83, 73).setStrength(0.0F).setSounds(GRASS_SOUNDS);
    public static final Block JUKEBOX =
            new JukeboxBlock(84, 74)
                    .setStrength(2.0F)
                    .setBlastResistance(10.0F)
                    .setSounds(STONE_SOUNDS);
    public static final Block FENCE =
            new FenceBlock(85, 4).setStrength(2.0F).setBlastResistance(5.0F).setSounds(WOOD_SOUNDS);
    public int sprite;
    public final int id;
    protected float miningTime;
    protected float blastResistance;
    public double minX;
    public double minY;
    public double minZ;
    public double maxX;
    public double maxY;
    public double maxZ;
    public Block$Sounds sounds = DEFAULT_SOUNDS;
    public float gravity = 1.0F;
    public final Material material;
    public float slipperiness = 0.6F;

    protected Block(int id, Material material) {
        if (BY_ID[id] != null) {
            throw new IllegalArgumentException(
                    "Slot " + id + " is already occupied by " + BY_ID[id] + " when adding " + this);
        } else {
            this.material = material;
            BY_ID[id] = this;
            this.id = id;
            this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            IS_SOLID[id] = this.isSolid();
            OPACITIES[id] = this.isSolid() ? 255 : 0;
            IS_TRANSLUCENT[id] = this.isTranslucent();
            HAS_BLOCK_ENTITY[id] = false;
        }
    }

    protected Block(int id, int sprite, Material material) {
        this(id, material);
        this.sprite = sprite;
    }

    protected Block setSounds(Block$Sounds sounds) {
        this.sounds = sounds;
        return this;
    }

    protected Block setOpacity(int opacity) {
        OPACITIES[this.id] = opacity;
        return this;
    }

    protected Block setLight(float light) {
        LIGHT[this.id] = (int) (15.0F * light);
        return this;
    }

    protected Block setBlastResistance(float blastResistance) {
        this.blastResistance = blastResistance * 3.0F;
        return this;
    }

    private boolean isTranslucent() {
        return false;
    }

    public boolean isCube() {
        return true;
    }

    public int getRenderType() {
        return 0;
    }

    protected Block setStrength(float strength) {
        this.miningTime = strength;
        if (this.blastResistance < strength * 5.0F) {
            this.blastResistance = strength * 5.0F;
        }

        return this;
    }

    protected void setTicksRandomly(boolean ticksRandomly) {
        TICKS_RANDOMLY[this.id] = ticksRandomly;
    }

    public void setShape(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
    }

    public float getBrightness(WorldView world, int x, int y, int z) {
        return world.getBrightness(x, y, z);
    }

    public boolean shouldRenderFace(WorldView world, int x, int y, int z, int face) {
        if (face == 0 && this.minY > 0.0) {
            return true;
        } else if (face == 1 && this.maxY < 1.0) {
            return true;
        } else if (face == 2 && this.minZ > 0.0) {
            return true;
        } else if (face == 3 && this.maxZ < 1.0) {
            return true;
        } else if (face == 4 && this.minX > 0.0) {
            return true;
        } else {
            return face == 5 && this.maxX < 1.0 ? true : !world.isSolidBlock(x, y, z);
        }
    }

    public int getSprite(WorldView world, int x, int y, int z, int face) {
        return this.getSprite(face, world.getBlockMetadata(x, y, z));
    }

    public int getSprite(int face, int metadata) {
        return this.getSprite(face);
    }

    public int getSprite(int face) {
        return this.sprite;
    }

    public Box getOutlineShape(World world, int x, int y, int z) {
        return Box.fromPool(
                x + this.minX,
                y + this.minY,
                z + this.minZ,
                x + this.maxX,
                y + this.maxY,
                z + this.maxZ);
    }

    public void addCollisions(World world, int x, int y, int z, Box shape, ArrayList collisions) {
        Box var7 = this.getCollisionShape(world, x, y, z);
        if (var7 != null && shape.intersects(var7)) {
            collisions.add(var7);
        }
    }

    public Box getCollisionShape(World world, int x, int y, int z) {
        return Box.fromPool(
                x + this.minX,
                y + this.minY,
                z + this.minZ,
                x + this.maxX,
                y + this.maxY,
                z + this.maxZ);
    }

    public boolean isSolid() {
        return true;
    }

    public boolean canRayTrace(int metadata, boolean allowLiquids) {
        return this.canRayTrace();
    }

    public boolean canRayTrace() {
        return true;
    }

    public void tick(World world, int x, int y, int z, Random random) {}

    public void randomDisplayTick(World world, int x, int y, int z, Random random) {}

    public void onBroken(World world, int x, int y, int z, int metadata) {}

    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {}

    public int getTickRate() {
        return 10;
    }

    public void onAdded(World world, int x, int y, int z) {}

    public void onRemoved(World world, int x, int y, int z) {}

    public int getBaseDropCount(Random random) {
        return 1;
    }

    public int getDropItem(int metadata, Random random) {
        return this.id;
    }

    public float getMiningSpeed(PlayerEntity player) {
        if (this.miningTime < 0.0F) {
            return 0.0F;
        } else {
            return !player.canMineBlock(this)
                    ? 1.0F / this.miningTime / 100.0F
                    : player.getMiningSpeed(this) / this.miningTime / 30.0F;
        }
    }

    public void dropItems(World world, int x, int y, int z, int metadata) {
        this.dropItems(world, x, y, z, metadata, 1.0F);
    }

    public void dropItems(World world, int x, int y, int z, int metadata, float luck) {
        if (!world.isMultiplayer) {
            int var7 = this.getBaseDropCount(world.random);

            for (int var8 = 0; var8 < var7; var8++) {
                if (!(world.random.nextFloat() > luck)) {
                    int var9 = this.getDropItem(metadata, world.random);
                    if (var9 > 0) {
                        float var10 = 0.7F;
                        double var11 = world.random.nextFloat() * var10 + (1.0F - var10) * 0.5;
                        double var13 = world.random.nextFloat() * var10 + (1.0F - var10) * 0.5;
                        double var15 = world.random.nextFloat() * var10 + (1.0F - var10) * 0.5;
                        ItemEntity var17 =
                                new ItemEntity(
                                        world,
                                        x + var11,
                                        y + var13,
                                        z + var15,
                                        new ItemStack(var9));
                        var17.pickUpDelay = 10;
                        world.addEntity(var17);
                    }
                }
            }
        }
    }

    public float getBlastResistance(Entity entity) {
        return this.blastResistance / 5.0F;
    }

    public HitResult rayTrace(World world, int x, int y, int z, Vec3d from, Vec3d to) {
        this.updateShape(world, x, y, z);
        from = from.add(-x, -y, -z);
        to = to.add(-x, -y, -z);
        Vec3d var7 = from.intermediateWithX(to, this.minX);
        Vec3d var8 = from.intermediateWithX(to, this.maxX);
        Vec3d var9 = from.intermediateWithY(to, this.minY);
        Vec3d var10 = from.intermediateWithY(to, this.maxY);
        Vec3d var11 = from.intermediateWithZ(to, this.minZ);
        Vec3d var12 = from.intermediateWithZ(to, this.maxZ);
        if (!this.containsX(var7)) {
            var7 = null;
        }

        if (!this.containsX(var8)) {
            var8 = null;
        }

        if (!this.containsY(var9)) {
            var9 = null;
        }

        if (!this.containsY(var10)) {
            var10 = null;
        }

        if (!this.containsZ(var11)) {
            var11 = null;
        }

        if (!this.containsZ(var12)) {
            var12 = null;
        }

        Vec3d var13 = null;
        if (var7 != null && (var13 == null || from.distanceTo(var7) < from.distanceTo(var13))) {
            var13 = var7;
        }

        if (var8 != null && (var13 == null || from.distanceTo(var8) < from.distanceTo(var13))) {
            var13 = var8;
        }

        if (var9 != null && (var13 == null || from.distanceTo(var9) < from.distanceTo(var13))) {
            var13 = var9;
        }

        if (var10 != null && (var13 == null || from.distanceTo(var10) < from.distanceTo(var13))) {
            var13 = var10;
        }

        if (var11 != null && (var13 == null || from.distanceTo(var11) < from.distanceTo(var13))) {
            var13 = var11;
        }

        if (var12 != null && (var13 == null || from.distanceTo(var12) < from.distanceTo(var13))) {
            var13 = var12;
        }

        if (var13 == null) {
            return null;
        } else {
            byte var14 = -1;
            if (var13 == var7) {
                var14 = 4;
            }

            if (var13 == var8) {
                var14 = 5;
            }

            if (var13 == var9) {
                var14 = 0;
            }

            if (var13 == var10) {
                var14 = 1;
            }

            if (var13 == var11) {
                var14 = 2;
            }

            if (var13 == var12) {
                var14 = 3;
            }

            return new HitResult(x, y, z, var14, var13.add(x, y, z));
        }
    }

    private boolean containsX(Vec3d pos) {
        return pos == null
                ? false
                : pos.y >= this.minY
                        && pos.y <= this.maxY
                        && pos.z >= this.minZ
                        && pos.z <= this.maxZ;
    }

    private boolean containsY(Vec3d pos) {
        return pos == null
                ? false
                : pos.x >= this.minX
                        && pos.x <= this.maxX
                        && pos.z >= this.minZ
                        && pos.z <= this.maxZ;
    }

    private boolean containsZ(Vec3d pos) {
        return pos == null
                ? false
                : pos.x >= this.minX
                        && pos.x <= this.maxX
                        && pos.y >= this.minY
                        && pos.y <= this.maxY;
    }

    public void onExploded(World world, int x, int y, int z) {}

    public int getRenderLayer() {
        return 0;
    }

    public boolean canBePlaced(World world, int x, int y, int z) {
        int var5 = world.getBlock(x, y, z);
        return var5 == 0 || BY_ID[var5].material.isLiquid();
    }

    public boolean use(World world, int x, int y, int z, PlayerEntity player) {
        return false;
    }

    public void onSteppedOn(World world, int x, int y, int z, Entity entity) {}

    public void updateMetadataOnPlaced(World world, int x, int y, int z, int face) {}

    public void startMining(World world, int x, int y, int z, PlayerEntity player) {}

    public void applyMaterialDrag(
            World world, int x, int y, int z, Entity entity, Vec3d velocity) {}

    public void updateShape(WorldView world, int x, int y, int z) {}

    public int getColor(WorldView world, int x, int y, int z) {
        return 16777215;
    }

    public boolean hasSignal(WorldView world, int x, int y, int z, int dir) {
        return false;
    }

    public boolean isSignalSource() {
        return false;
    }

    public void onEntityCollision(World world, int x, int y, int z, Entity entity) {}

    public boolean hasDirectSignal(World world, int x, int y, int z, int dir) {
        return false;
    }

    public void resetShape() {}

    public void afterMinedByPlayer(World world, int x, int y, int z, int metadata) {
        this.dropItems(world, x, y, z, metadata);
    }

    public boolean canSurvive(World world, int x, int y, int z) {
        return true;
    }

    static {
        STONE_PRESSURE_PLATE =
                new PressurePlateBlock(70, STONE.sprite, PressurePlateBlock$ActivationRule.MOBS)
                        .setStrength(0.5F)
                        .setSounds(STONE_SOUNDS);
        WOODEN_PRESSURE_PLATE =
                new PressurePlateBlock(
                                72, PLANKS.sprite, PressurePlateBlock$ActivationRule.EVERYTHING)
                        .setStrength(0.5F)
                        .setSounds(WOOD_SOUNDS);
        STONE_BUTTON = new ButtonBlock(77, STONE.sprite).setStrength(0.5F).setSounds(STONE_SOUNDS);

        for (int var0 = 0; var0 < 256; var0++) {
            if (BY_ID[var0] != null) {
                Item.BY_ID[var0] = new BlockItem(var0 - 256);
            }
        }
    }
}
