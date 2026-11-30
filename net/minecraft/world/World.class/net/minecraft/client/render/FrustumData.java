package net.minecraft.client.render;

public class FrustumData {
    public float[][] frustum = new float[16][16];
    public float[] projectionMatrix = new float[16];
    public float[] modelMatrix = new float[16];
    public float[] clipMatrix = new float[16];

    public boolean intersects(
            double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        for (int var13 = 0; var13 < 6; var13++) {
            if (!(this.frustum[var13][0] * minX
                                    + this.frustum[var13][1] * minY
                                    + this.frustum[var13][2] * minZ
                                    + this.frustum[var13][3]
                            > 0.0)
                    && !(this.frustum[var13][0] * maxX
                                    + this.frustum[var13][1] * minY
                                    + this.frustum[var13][2] * minZ
                                    + this.frustum[var13][3]
                            > 0.0)
                    && !(this.frustum[var13][0] * minX
                                    + this.frustum[var13][1] * maxY
                                    + this.frustum[var13][2] * minZ
                                    + this.frustum[var13][3]
                            > 0.0)
                    && !(this.frustum[var13][0] * maxX
                                    + this.frustum[var13][1] * maxY
                                    + this.frustum[var13][2] * minZ
                                    + this.frustum[var13][3]
                            > 0.0)
                    && !(this.frustum[var13][0] * minX
                                    + this.frustum[var13][1] * minY
                                    + this.frustum[var13][2] * maxZ
                                    + this.frustum[var13][3]
                            > 0.0)
                    && !(this.frustum[var13][0] * maxX
                                    + this.frustum[var13][1] * minY
                                    + this.frustum[var13][2] * maxZ
                                    + this.frustum[var13][3]
                            > 0.0)
                    && !(this.frustum[var13][0] * minX
                                    + this.frustum[var13][1] * maxY
                                    + this.frustum[var13][2] * maxZ
                                    + this.frustum[var13][3]
                            > 0.0)
                    && !(this.frustum[var13][0] * maxX
                                    + this.frustum[var13][1] * maxY
                                    + this.frustum[var13][2] * maxZ
                                    + this.frustum[var13][3]
                            > 0.0)) {
                return false;
            }
        }

        return true;
    }
}
