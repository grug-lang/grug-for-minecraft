package net.grug.minecraft.forge1710.block;

import static org.junit.jupiter.api.Assertions.assertNull;

import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugDeclarations;
import net.minecraft.block.material.Material;
import net.minecraft.util.Vec3;

import org.junit.jupiter.api.Test;

/**
 * A ray trace against a grug liquid block (#3228). No 1.7.10 leg can ask the game for one from a
 * grug test yet, because the adapter has no block_ray_trace, so it is pinned here.
 */
class GrugBlockRayTraceTest {

    @Test
    void aLiquidBlockIsHitByNoRay() {
        long blockFileId = 3228L;
        GrugBlockData data = new GrugBlockData("grug:ray_trace_liquid");
        data.liquid = "grug:ray_trace_fluid";
        GrugDeclarations.blockDataByFileId.put(blockFileId, data);
        try {
            GrugBlock block = new GrugBlock(blockFileId, Material.water);
            // A liquid's shape is empty whatever the world holds, so the trace never reads one.
            assertNull(
                    block.collisionRayTrace(
                            null,
                            0,
                            0,
                            0,
                            Vec3.createVectorHelper(0.5, 2.0, 0.5),
                            Vec3.createVectorHelper(0.5, -1.0, 0.5)));
        } finally {
            GrugDeclarations.blockDataByFileId.remove(blockFileId);
        }
    }
}
