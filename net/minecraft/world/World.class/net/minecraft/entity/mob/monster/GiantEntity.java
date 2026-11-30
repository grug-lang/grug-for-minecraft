package net.minecraft.entity.mob.monster;

import net.minecraft.world.World;

public class GiantEntity extends MonsterEntity {
    public GiantEntity(World world) {
        super(world);
        this.texture = "/mob/zombie.png";
        this.walkSpeed = 0.5F;
        this.attackDamage = 50;
        this.health *= 10;
        this.eyeHeight *= 6.0F;
        this.setSize(this.width * 6.0F, this.height * 6.0F);
    }

    @Override
    protected float getPathfindingFavor(int x, int y, int z) {
        return this.world.getBrightness(x, y, z) - 0.5F;
    }
}
