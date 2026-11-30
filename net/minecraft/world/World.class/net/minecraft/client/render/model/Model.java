package net.minecraft.client.render.model;

public abstract class Model {
    public float attackAnimationProgress;
    public boolean riding = false;

    public void render(
            float walkAnimationProgress,
            float walkAnimationSpeed,
            float bob,
            float yaw,
            float pitch,
            float scale) {}

    public void setupAnimation(
            float walkAnimationProgress,
            float walkAnimationSpeed,
            float bob,
            float yaw,
            float pitch,
            float scale) {}
}
