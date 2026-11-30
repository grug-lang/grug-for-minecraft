package net.minecraft.world;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;

public interface WorldEventListener {
    void notifyBlockChanged(int x, int y, int z);

    void notifyRegionChanged(int minX, int minY, int minZ, int maxX, int maxY, int maxZ);

    void playSound(String name, double x, double y, double z, float volume, float pitch);

    void addParticle(
            String type,
            double x,
            double y,
            double z,
            double velocityX,
            double velocityY,
            double velocityZ);

    void notifyEntityAdded(Entity entity);

    void notifyEntityRemoved(Entity entity);

    void notifyAmbientDarknessChanged();

    void playRecordMusic(String record, int x, int y, int z);

    void notifyBlockEntityChanged(int x, int y, int z, BlockEntity blockEntity);
}
