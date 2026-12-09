package net.grug.minecraft.core.grir;

import java.util.ArrayList;
import java.util.List;

/**
 * One {@code export}, {@code helper} or {@code host} function of a {@code .grir} file: its header
 * and its body.
 *
 * <p>{@code export} marks the functions the game calls, and {@code helper} and {@code host} mark
 * ones only the file itself calls; all three become static methods, because grug-ir#45 makes the
 * callee's leading underscore, not its keyword, decide that a call stays inside the class. Only an
 * export is public: a helper or a host definition is private, so the generated class offers the
 * game nothing but the entry points the file declares. The header line is kept for a compile error
 * about the function as a whole.
 */
final class GrirFunction {
    final String name;
    final int headerLine;

    /** Whether the header says {@code export}, which is what makes the method public. */
    final boolean exported;

    final List<String> paramNames;
    final List<GrirStorage> paramTypes;

    /** The storage class the function returns, or null for one that returns nothing. */
    final GrirStorage returnType;

    final List<GrirInstr> body = new ArrayList<GrirInstr>();

    GrirFunction(
            String name,
            int headerLine,
            boolean exported,
            List<String> paramNames,
            List<GrirStorage> paramTypes,
            GrirStorage returnType) {
        this.name = name;
        this.headerLine = headerLine;
        this.exported = exported;
        this.paramNames = paramNames;
        this.paramTypes = paramTypes;
        this.returnType = returnType;
    }
}
