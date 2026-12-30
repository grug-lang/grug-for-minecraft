package net.grug.minecraft.core;

import net.grug.minecraft.grug.Grug;

/** The report a loader's default makes for a host function it has not implemented (#2439). */
final class GrugMissing {
    private GrugMissing() {}

    static void report(String method) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, method + " is not implemented on this loader yet (#2439).");
    }
}
