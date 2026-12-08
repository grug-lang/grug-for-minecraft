package net.grug.minecraft.core.grir;

import java.util.ArrayList;
import java.util.List;

/**
 * One parsed {@code .grir} file: the module body, which becomes the method that initializes the
 * members, and the functions.
 *
 * <p>The module body holds the member declarations together with the instructions that compute
 * their initial values, in the order the file prints them. It runs from a method the host calls
 * rather than from a static initializer, because a member's initial value may come from a host
 * function and the host is not ready when the JVM initializes a class.
 */
final class GrirFile {
    final List<GrirInstr> module = new ArrayList<GrirInstr>();
    final List<GrirFunction> functions = new ArrayList<GrirFunction>();
}
