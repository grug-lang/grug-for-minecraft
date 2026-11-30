package net.minecraft.entity.decoration;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

public class PaintingEntity extends Entity {
    private int ticksSinceValidation = 0;
    public int dir = 0;
    private int blockX;
    private int blockY;
    private int blockZ;
    public PaintingEntity$Motive motive;

    public PaintingEntity(World world) {
        super(world);
        this.eyeHeight = 0.0F;
        this.setSize(0.5F, 0.5F);
    }

    public PaintingEntity(World world, int x, int y, int z, int dir) {
        this(world);
        this.blockX = x;
        this.blockY = y;
        this.blockZ = z;
        ArrayList var6 = new ArrayList();

        for (PaintingEntity$Motive var10 : PaintingEntity$Motive.values()) {
            this.motive = var10;
            this.setDirection(dir);
            if (this.canSurvive()) {
                var6.add(var10);
            }
        }

        if (var6.size() > 0) {
            this.motive = (PaintingEntity$Motive) var6.get(this.random.nextInt(var6.size()));
        }

        this.setDirection(dir);
    }

    public void setDirection(int dir) {
        this.dir = dir;
        this.lastYaw = this.yaw = dir * 90;
        float var2 = this.motive.width;
        float var3 = this.motive.height;
        float var4 = this.motive.width;
        if (dir != 0 && dir != 2) {
            var2 = 0.5F;
        } else {
            var4 = 0.5F;
        }

        var2 /= 32.0F;
        var3 /= 32.0F;
        var4 /= 32.0F;
        float var5 = this.blockX + 0.5F;
        float var6 = this.blockY + 0.5F;
        float var7 = this.blockZ + 0.5F;
        float var8 = 0.5625F;
        if (dir == 0) {
            var7 -= var8;
        }

        if (dir == 1) {
            var5 -= var8;
        }

        if (dir == 2) {
            var7 += var8;
        }

        if (dir == 3) {
            var5 += var8;
        }

        if (dir == 0) {
            var5 -= this.getPositionOffset(this.motive.width);
        }

        if (dir == 1) {
            var7 += this.getPositionOffset(this.motive.width);
        }

        if (dir == 2) {
            var5 += this.getPositionOffset(this.motive.width);
        }

        if (dir == 3) {
            var7 -= this.getPositionOffset(this.motive.width);
        }

        var6 += this.getPositionOffset(this.motive.height);
        this.setPosition(var5, var6, var7);
        float var9 = -0.00625F;
        this.shape.set(
                var5 - var2 - var9,
                var6 - var3 - var9,
                var7 - var4 - var9,
                var5 + var2 + var9,
                var6 + var3 + var9,
                var7 + var4 + var9);
    }

    private float getPositionOffset(int length) {
        if (length == 32) {
            return 0.5F;
        } else {
            return length == 64 ? 0.5F : 0.0F;
        }
    }

    @Override
    public void tick() {
        if (this.ticksSinceValidation++ == 100 && !this.canSurvive()) {
            this.ticksSinceValidation = 0;
            this.remove();
            this.world.addEntity(
                    new ItemEntity(
                            this.world, this.x, this.y, this.z, new ItemStack(Item.PAINTING)));
        }
    }

    public boolean canSurvive() {
        if (this.world.getCollisions(this, this.shape).size() > 0) {
            return false;
        } else {
            int var1 = this.motive.width / 16;
            int var2 = this.motive.height / 16;
            int var3 = this.blockX;
            int var4 = this.blockY;
            int var5 = this.blockZ;
            if (this.dir == 0) {
                var3 = MathHelper.floor(this.x - this.motive.width / 32.0F);
            }

            if (this.dir == 1) {
                var5 = MathHelper.floor(this.z - this.motive.width / 32.0F);
            }

            if (this.dir == 2) {
                var3 = MathHelper.floor(this.x - this.motive.width / 32.0F);
            }

            if (this.dir == 3) {
                var5 = MathHelper.floor(this.z - this.motive.width / 32.0F);
            }

            var4 = MathHelper.floor(this.y - this.motive.height / 32.0F);

            for (int var6 = 0; var6 < var1; var6++) {
                for (int var7 = 0; var7 < var2; var7++) {
                    Material var8;
                    if (this.dir != 0 && this.dir != 2) {
                        var8 = this.world.getMaterial(this.blockX, var4 + var7, var5 + var6);
                    } else {
                        var8 = this.world.getMaterial(var3 + var6, var4 + var7, this.blockZ);
                    }

                    if (!var8.isSolid()) {
                        return false;
                    }
                }
            }

            List var10 = this.world.getEntities(this, this.shape);

            for (int var11 = 0; var11 < var10.size(); var11++) {
                if (var10.get(var11) instanceof PaintingEntity) {
                    return false;
                }
            }

            return true;
        }
    }

    @Override
    public boolean hasCollision() {
        return true;
    }

    @Override
    public boolean takeDamage(Entity source, int amount) {
        this.remove();
        this.world.addEntity(
                new ItemEntity(this.world, this.x, this.y, this.z, new ItemStack(Item.PAINTING)));
        return true;
    }

    @Override
    public void writeCustomNbt(NbtCompound nbt) {
        nbt.putByte("Dir", (byte) this.dir);
        nbt.putString("Motive", this.motive.name);
        nbt.putInt("TileX", this.blockX);
        nbt.putInt("TileY", this.blockY);
        nbt.putInt("TileZ", this.blockZ);
    }

    @Override
    public void readCustomNbt(NbtCompound nbt) {
        this.dir = nbt.getByte("Dir");
        this.blockX = nbt.getInt("TileX");
        this.blockY = nbt.getInt("TileY");
        this.blockZ = nbt.getInt("TileZ");
        String var2 = nbt.getString("Motive");

        for (PaintingEntity$Motive var6 : PaintingEntity$Motive.values()) {
            if (var6.name.equals(var2)) {
                this.motive = var6;
            }
        }

        if (this.motive == null) {
            this.motive = PaintingEntity$Motive.KEBAB;
        }

        this.setDirection(this.dir);
    }
}
