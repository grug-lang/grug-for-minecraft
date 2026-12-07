package net.grug.minecraft.stationapi.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * How the random-tick freeze is wired into StationAPI's chunk tick (#2252).
 *
 * <p>Mixin is not applied in a unit-test JVM and the chunk tick needs a game, so the injected code
 * cannot be run here. What a unit test can read is the injector the compiled mixin declares, which
 * is the part an edit could silently weaken: the handler it patches and the sample count it
 * replaces. The decision and both its answers are unit-tested in {@code GrugRandomTicksTest}.
 */
class WorldRandomTicksMixinTest {

    @Test
    void theChunkTicksSampleCountIsReplacedInItsOwnHandler() throws NoSuchMethodException {
        ModifyConstant modify =
                WorldRandomTicksMixin.class
                        .getDeclaredMethod("grug$randomTickSamples", int.class)
                        .getAnnotation(ModifyConstant.class);

        assertNotNull(modify, "the mixin must declare the injection");
        assertEquals(1, modify.method().length, "the freeze patches one chunk-tick handler");
        assertEquals(
                "manageChunkUpdatesAndEvents",
                modify.method()[0],
                "StationAPI's Beta mapping names the chunk tick manageChunkUpdatesAndEvents");
        assertEquals(1, modify.constant().length, "one constant is the sample count");
        assertEquals(
                80,
                modify.constant()[0].intValue(),
                "Beta's chunk tick samples 80 blocks per chunk, so that is what the freeze zeroes");
    }
}
