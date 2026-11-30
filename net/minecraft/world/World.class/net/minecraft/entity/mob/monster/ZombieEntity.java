package net.minecraft.entity.mob.monster;

import net.minecraft.item.Item;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class ZombieEntity extends MonsterEntity {
    public ZombieEntity(World world) {
        super(world);
        this.texture = "/mob/zombie.png";
        this.walkSpeed = 0.5F;
        this.attackDamage = 5;
    }

    @Override
    public void mobTick() {
        if (this.world.isSunny()) {
            float var1 = this.getBrightness(1.0F);
            if (var1 > 0.5F
                    && this.world.hasSkyAccess(
                            MathHelper.floor(this.x),
                            MathHelper.floor(this.y),
                            MathHelper.floor(this.z))
                    && this.random.nextFloat() * 30.0F < (var1 - 0.4F) * 2.0F) {
                this.onFireTimer = 300;
            }
        }

        super.mobTick();
    }

    @Override
    protected String getAmbientSound() {
        return "mob.zombie";
    }

    @Override
    protected String getHurtSound() {
        return "mob.zombiehurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.zombiedeath";
    }

    @Override
    protected int getDropItem() {
        return Item.FEATHER.id;
    }
}
