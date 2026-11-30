package net.minecraft.world.gen.feature;

import net.minecraft.world.World;

import java.util.Random;

public abstract class Feature {
    public abstract boolean place(World world, Random random, int x, int y, int z);

    public void prepare(double d0, double d1, double d2) {}
}
