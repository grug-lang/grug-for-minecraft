package net.grug.minecraft.grug;

import net.grug.minecraft.core.GrugCoverage;

import java.io.PrintStream;
import java.util.function.Function;
import java.util.function.IntConsumer;

/**
 * Lets CI end a run as soon as grug has loaded, for a platform that cannot be given what a whole
 * run needs, such as the OpenGL a window and the screenshot goldens call for.
 *
 * <p>When {@code GRUG_CI_BOOT_ONLY} is set to a non-empty value, the game stops with status 0 right
 * after the mods have compiled, having printed {@link #MESSAGE}, which run-loader.sh looks for. By
 * then the native has loaded, the VM has started and the mods directory has been read, which is
 * everything specific to grug on the platform, and it happens before the game opens a window. The
 * line is printed before the exit is attempted, and a platform that refuses the exit from a mod
 * constructor (Forge 1.7.10's FMLSecurityManager traps it and turns it into a fatal load error)
 * carries on instead, with the harness ending the game on the line. An empty value is not a
 * request: a workflow's {@code env:} cannot leave a variable out for one matrix entry, so every
 * other loader's job would otherwise stop before its suite (#2438).
 */
final class GrugBootOnly {
    /** The line run-loader.sh waits for in a boot-only run. */
    static final String MESSAGE = "[GRUG CI] GRUG LOADED";

    private GrugBootOnly() {}

    /** Ends the run if this one asked to be boot-only. */
    static void finish() {
        finish(System::getenv, System.out, System::exit);
    }

    static void finish(Function<String, String> env, PrintStream out, IntConsumer exit) {
        String requested = env.apply("GRUG_CI_BOOT_ONLY");
        if (requested == null || requested.isEmpty()) return;
        // The runner writes the boot segment when its first test starts, and a boot-only run never
        // reaches one, so this is its only chance to record what the boot itself executed. The
        // coverage gate then counts this loader's boot like every other loader's.
        GrugCoverage.recordBootIfConfigured();
        out.println(MESSAGE);
        out.flush();
        try {
            exit.accept(0);
        } catch (SecurityException vetoed) {
            // A platform may refuse System.exit from a mod constructor: Forge 1.7.10's
            // FMLSecurityManager traps it, and the exception becomes a fatal load error. The line
            // above is already printed, so the run's harness ends the game on it; carrying on is
            // what a boot-only run wants, and the trap must not turn the pass into a crash (#2438).
        }
    }
}
