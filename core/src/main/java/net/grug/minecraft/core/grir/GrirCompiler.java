package net.grug.minecraft.core.grir;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Compiles one {@code .grir} file to one class file with ASM.
 *
 * <p>One grug source file is one class: its module body becomes one {@code public static} method
 * ({@link GrirBody#GLOBALS_METHOD}, named so no grug function can collide with it), one {@code
 * public static} method per function, and one {@code public static} field per member. The class is
 * version 50 (Java 6), the lowest version whose specification includes the stack map frames {@link
 * ClassWriter#COMPUTE_FRAMES} writes, which both the Java 8 loader and the newer ones ran
 * correctly.
 *
 * <p>The caller supplies a {@link GrirHost} for the names the file does not declare, so this class
 * never names {@code HostFunctions} and can be tested without a game.
 */
public final class GrirCompiler {
    private GrirCompiler() {}

    /** Compiles {@code text}, a {@code .grir} file named {@code sourceName}, to a class file. */
    public static GrirCompiled compile(String sourceName, String text, GrirHost host) {
        GrirFile file = GrirParser.parse(sourceName, text);
        Map<String, GrirStorage> members = new LinkedHashMap<String, GrirStorage>();
        for (GrirInstr instruction : file.module) {
            // Only a store carries a destination and a declared class, so a member declaration is
            // one whose destination kind is MEMBER; the rest of the module body is init's code.
            if (instruction.store == GrirInstr.Store.MEMBER) {
                members.put(instruction.name, instruction.type);
            }
        }
        Map<String, GrirFunction> functions = new LinkedHashMap<String, GrirFunction>();
        for (GrirFunction function : file.functions) {
            functions.put(function.name, function);
        }

        String binaryName = binaryName(sourceName);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(
                Opcodes.V1_6,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER,
                binaryName,
                null,
                "java/lang/Object",
                null);
        writer.visitSource(sourceName, null);
        for (Map.Entry<String, GrirStorage> member : members.entrySet()) {
            writer.visitField(
                            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                            member.getKey(),
                            member.getValue().descriptor(),
                            null,
                            null)
                    .visitEnd();
        }

        GrirFunction init =
                new GrirFunction(
                        GrirBody.GLOBALS,
                        0,
                        java.util.Collections.<String>emptyList(),
                        java.util.Collections.<GrirStorage>emptyList(),
                        null);
        init.body.addAll(file.module);
        new GrirBody(writer, binaryName, sourceName, init, true, members, functions, host).emit();
        for (GrirFunction function : file.functions) {
            new GrirBody(writer, binaryName, sourceName, function, false, members, functions, host)
                    .emit();
        }
        writer.visitEnd();
        return new GrirCompiled(binaryName, writer.toByteArray());
    }

    /** The class's binary name, which is also its internal name because it has no package. */
    static String binaryName(String sourceName) {
        StringBuilder binaryName = new StringBuilder("grir_");
        for (int index = 0; index < sourceName.length(); index++) {
            char character = sourceName.charAt(index);
            binaryName.append(Character.isLetterOrDigit(character) ? character : '_');
        }
        return binaryName.toString();
    }

    /** The JVM descriptor of a method with these parameters and this return, which may be null. */
    static String descriptor(List<GrirStorage> parameters, GrirStorage returnType) {
        StringBuilder descriptor = new StringBuilder("(");
        for (GrirStorage parameter : parameters) {
            descriptor.append(parameter.descriptor());
        }
        descriptor.append(')').append(returnType == null ? "V" : returnType.descriptor());
        return descriptor.toString();
    }
}
