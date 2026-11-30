package net.minecraft.block.entity;

import net.minecraft.entity.Entities;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.Box;

public class MobSpawnerBlockEntity extends BlockEntity {
    public int delay = -1;
    public String type;
    public double rotation;
    public double lastRotation = 0.0;

    public MobSpawnerBlockEntity() {
        this.type = "Pig";
        this.delay = 20;
    }

    public boolean isNearPlayer() {
        return this.world.getNearestPlayer(this.x + 0.5, this.y + 0.5, this.z + 0.5, 16.0) != null;
    }

    @Override
    public void tick() {
        this.lastRotation = this.rotation;
        if (this.isNearPlayer()) {
            double var1 = this.x + this.world.random.nextFloat();
            double var3 = this.y + this.world.random.nextFloat();
            double var5 = this.z + this.world.random.nextFloat();
            this.world.addParticle("smoke", var1, var3, var5, 0.0, 0.0, 0.0);
            this.world.addParticle("flame", var1, var3, var5, 0.0, 0.0, 0.0);

            for (this.rotation = this.rotation + 1000.0F / (this.delay + 200.0F);
                    this.rotation > 360.0;
                    this.lastRotation -= 360.0) {
                this.rotation -= 360.0;
            }

            if (this.delay == -1) {
                this.delay();
            }

            if (this.delay > 0) {
                this.delay--;
            } else {
                byte var7 = 4;

                for (int var8 = 0; var8 < var7; var8++) {
                    MobEntity var9 = (MobEntity) Entities.createSilently(this.type, this.world);
                    if (var9 == null) {
                        return;
                    }

                    int var10 =
                            this.world
                                    .getEntitiesOfType(
                                            var9.getClass(),
                                            Box.fromPool(
                                                            this.x,
                                                            this.y,
                                                            this.z,
                                                            this.x + 1,
                                                            this.y + 1,
                                                            this.z + 1)
                                                    .grown(8.0, 4.0, 8.0))
                                    .size();
                    if (var10 >= 6) {
                        this.delay();
                        return;
                    }

                    if (var9 != null) {
                        double var11 =
                                this.x
                                        + (this.world.random.nextDouble()
                                                        - this.world.random.nextDouble())
                                                * 4.0;
                        double var13 = this.y + this.world.random.nextInt(3) - 1;
                        double var15 =
                                this.z
                                        + (this.world.random.nextDouble()
                                                        - this.world.random.nextDouble())
                                                * 4.0;
                        var9.setPositionAndAngles(
                                var11, var13, var15, this.world.random.nextFloat() * 360.0F, 0.0F);
                        if (var9.canSpawn()) {
                            this.world.addEntity(var9);

                            for (int var17 = 0; var17 < 20; var17++) {
                                var1 = this.x + 0.5 + (this.world.random.nextFloat() - 0.5) * 2.0;
                                var3 = this.y + 0.5 + (this.world.random.nextFloat() - 0.5) * 2.0;
                                var5 = this.z + 0.5 + (this.world.random.nextFloat() - 0.5) * 2.0;
                                this.world.addParticle("smoke", var1, var3, var5, 0.0, 0.0, 0.0);
                                this.world.addParticle("flame", var1, var3, var5, 0.0, 0.0, 0.0);
                            }

                            var9.animateSpawn();
                            this.delay();
                        }
                    }
                }

                super.tick();
            }
        }
    }

    private void delay() {
        this.delay = 200 + this.world.random.nextInt(600);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        this.type = nbt.getString("EntityId");
        this.delay = nbt.getShort("Delay");
    }

    @Override
    public void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putString("EntityId", this.type);
        nbt.putShort("Delay", (short) this.delay);
    }
}
