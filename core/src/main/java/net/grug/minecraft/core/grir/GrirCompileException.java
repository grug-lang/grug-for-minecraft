package net.grug.minecraft.core.grir;

/**
 * A {@code .grir} file the compiler cannot turn into a class: a malformed line, a name nothing
 * declares, or an instruction whose operands do not fit the storage classes it names.
 *
 * <p>It is a defect in the emitter or in a hand-written file rather than in a mod's behaviour, so
 * it fails the compilation instead of reaching the game as a {@link GrirRuntimeError}. The message
 * names the file and the line of the {@code .grir} text, which is what a reader of that text needs
 * to find the instruction; the grug positions are debug info and may be inherited from an earlier
 * line.
 */
public final class GrirCompileException extends IllegalArgumentException {
    private static final long serialVersionUID = 1L;

    GrirCompileException(String sourceName, int line, String message) {
        super(sourceName + ":" + line + ": " + message);
    }
}
