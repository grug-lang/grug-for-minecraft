package net.grug.minecraft.core.grir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The class file's debug information, which is what a stack trace or a debugger needs to name a
 * grug line: the {@code SourceFile} attribute and a {@code LineNumberTable} whose first entry sits
 * at the first instruction.
 *
 * <p>The test writes the fibonacci class under {@code build/} so the same bytes can be read with
 * {@code javap -c -l}, which is the check a person can repeat by hand.
 */
class GrirDebugInfoTest {
    @Test
    void theSourceFileNamesTheGrirFile() {
        ClassNode node =
                read(
                        GrirTestSupport.compile(
                                "ok/fibonacci/expected.grir",
                                GrirTestSupport.fixture("ok/fibonacci")));

        assertEquals("ok/fibonacci/expected.grir", node.sourceFile);
        assertEquals(Opcodes.V1_6, node.version);
    }

    @Test
    void theFirstLineNumberEntrySitsAtTheFirstInstruction() {
        MethodNode method =
                method(
                        read(
                                GrirTestSupport.compile(
                                        "ok/fibonacci/expected.grir",
                                        GrirTestSupport.fixture("ok/fibonacci"))),
                        "_fib");

        List<LineNumberNode> entries = lineNumbers(method);
        assertEquals(3, entries.size());
        assertEquals(
                Arrays.asList(Integer.valueOf(6), Integer.valueOf(7), Integer.valueOf(9)),
                Arrays.asList(
                        Integer.valueOf(entries.get(0).line),
                        Integer.valueOf(entries.get(1).line),
                        Integer.valueOf(entries.get(2).line)));
        assertTrue(method.instructions.get(0) instanceof org.objectweb.asm.tree.LabelNode);
        assertEquals(method.instructions.get(0), entries.get(0).start);
    }

    @Test
    void aLineNumberEntryIsWrittenOnlyWhereTheLineChanges() {
        String text =
                String.join(
                        "\n",
                        "export a()",
                        "    t1: number = 1 @4:5",
                        "    t2: number = 2",
                        "    t3: number = add t1 t2",
                        "    initialize(t3) @6:9");

        MethodNode method = method(read(GrirTestSupport.compile("micro.grir", text)), "a");
        List<LineNumberNode> entries = lineNumbers(method);

        assertEquals(2, entries.size());
        assertEquals(4, entries.get(0).line);
        assertEquals(6, entries.get(1).line);
        assertEquals(method.instructions.get(0), entries.get(0).start);
    }

    @Test
    void theFibonacciClassIsWrittenUnderBuildForJavap() throws IOException {
        String text = GrirTestSupport.fixture("ok/fibonacci");
        GrirCompiled compiled = GrirTestSupport.compile("ok/fibonacci/expected.grir", text);
        Path directory = Path.of("build", "grir-debug-info");
        Files.createDirectories(directory);
        Path file = directory.resolve(compiled.binaryName() + ".class");
        Files.write(file, compiled.bytes());

        assertTrue(Files.size(file) > 0);
        assertEquals("grir_ok_fibonacci_expected_grir_9ab6a086b960ecd3", compiled.binaryName());
        assertEquals(
                compiled.binaryName(), new ClassReader(Files.readAllBytes(file)).getClassName());
    }

    private static ClassNode read(GrirCompiled compiled) {
        ClassNode node = new ClassNode();
        new ClassReader(compiled.bytes()).accept(node, 0);
        return node;
    }

    private static MethodNode method(ClassNode node, String name) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name)) {
                return method;
            }
        }
        throw new AssertionError("no method named " + name);
    }

    private static List<LineNumberNode> lineNumbers(MethodNode method) {
        List<LineNumberNode> entries = new ArrayList<LineNumberNode>();
        for (AbstractInsnNode instruction : method.instructions) {
            if (instruction instanceof LineNumberNode) {
                entries.add((LineNumberNode) instruction);
            }
        }
        return entries;
    }
}
