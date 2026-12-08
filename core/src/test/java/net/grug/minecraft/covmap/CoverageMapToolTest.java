package net.grug.minecraft.covmap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.jacoco.core.analysis.Analyzer;
import org.jacoco.core.analysis.CoverageBuilder;
import org.jacoco.core.analysis.IClassCoverage;
import org.jacoco.core.analysis.IMethodCoverage;
import org.jacoco.core.data.ExecutionData;
import org.jacoco.core.data.ExecutionDataReader;
import org.jacoco.core.data.ExecutionDataStore;
import org.jacoco.core.data.ExecutionDataWriter;
import org.jacoco.core.data.SessionInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Tests the coverage map tool against class files it writes itself (#786): the map records what
 * each test covered on each loader, keyed by class and probe, and reconstruct applies a recorded
 * map to a run's classes, failing the run when a class it names changed under it.
 */
class CoverageMapToolTest {

    private static final String SAMPLE = "net/grug/covmaptest/Sample";

    /** A synthetic class, the shape of the marker classes the core build holds. */
    private static final String SYNTHETIC = "net/grug/covmaptest/Sample$1";

    /** A class file holding one public method with a branch, so it has more than one probe. */
    private static byte[] classNamed(String name) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "hit", "(I)V", null, null);
        mv.visitCode();
        Label branch = new Label();
        Label merge = new Label();
        mv.visitVarInsn(Opcodes.ILOAD, 0);
        mv.visitJumpInsn(Opcodes.IFGT, branch);
        mv.visitInsn(Opcodes.ICONST_1);
        mv.visitJumpInsn(Opcodes.GOTO, merge);
        mv.visitLabel(branch);
        mv.visitInsn(Opcodes.ICONST_M1);
        mv.visitLabel(merge);
        mv.visitVarInsn(Opcodes.ISTORE, 1);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(2, 2);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** The same class with one more instruction, so a different id, for the changed-class case. */
    private static byte[] classChangedNamed(String name) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "hit", "(I)V", null, null);
        mv.visitCode();
        Label branch = new Label();
        Label merge = new Label();
        mv.visitVarInsn(Opcodes.ILOAD, 0);
        mv.visitJumpInsn(Opcodes.IFGT, branch);
        mv.visitInsn(Opcodes.ICONST_1);
        mv.visitJumpInsn(Opcodes.GOTO, merge);
        mv.visitLabel(branch);
        mv.visitInsn(Opcodes.ICONST_M1);
        mv.visitLabel(merge);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, name, "never", "()V", false);
        mv.visitVarInsn(Opcodes.ISTORE, 1);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(2, 2);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] sampleClass() {
        return classNamed(SAMPLE);
    }

    /**
     * A class with a static initializer and the branching method, so one probe belongs to {@code
     * <clinit>} and the rest to a test that ran: the shape of a core class whose initializer
     * another mod's test made run first (#897).
     */
    private static byte[] classWithInitializerNamed(String name) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "VALUE", "I", null, null).visitEnd();
        MethodVisitor clinit = cw.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.visitCode();
        clinit.visitInsn(Opcodes.ICONST_1);
        clinit.visitFieldInsn(Opcodes.PUTSTATIC, name, "VALUE", "I");
        clinit.visitInsn(Opcodes.RETURN);
        clinit.visitMaxs(1, 0);
        clinit.visitEnd();
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "hit", "(I)V", null, null);
        mv.visitCode();
        Label branch = new Label();
        Label merge = new Label();
        mv.visitVarInsn(Opcodes.ILOAD, 0);
        mv.visitJumpInsn(Opcodes.IFGT, branch);
        mv.visitInsn(Opcodes.ICONST_1);
        mv.visitJumpInsn(Opcodes.GOTO, merge);
        mv.visitLabel(branch);
        mv.visitInsn(Opcodes.ICONST_M1);
        mv.visitLabel(merge);
        mv.visitVarInsn(Opcodes.ISTORE, 1);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(2, 2);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /**
     * The probe that covers the class's initializer: the analysis assigns each probe to the
     * instructions it guards, so a probe set on its own shows which method it belongs to.
     */
    private static int initializerProbeOf(String name, byte[] classBytes, long id)
            throws Exception {
        int probeCount = probeCountOf(name, classBytes);
        for (int p = 0; p < probeCount; p++) {
            ExecutionDataStore store = new ExecutionDataStore();
            store.put(new ExecutionData(id, name, probes(probeCount, p)));
            CoverageBuilder coverage = new CoverageBuilder();
            new Analyzer(store, coverage).analyzeClass(classBytes, null);
            IClassCoverage cls = coverage.getClasses().iterator().next();
            for (IMethodCoverage method : cls.getMethods()) {
                if (method.getName().equals("<clinit>")
                        && method.getInstructionCounter().getCoveredCount() > 0) {
                    return p;
                }
            }
        }
        throw new AssertionError("no probe of " + name + " covers its initializer");
    }

    private static byte[] sampleClassChanged() {
        return classChangedNamed(SAMPLE);
    }

    /**
     * A synthetic class file with no members, the shape of the marker classes javac synthesizes
     * when a class calls a nested class's private constructor, and which the core build holds: the
     * analysis does not record it, so the map does not either.
     */
    private static byte[] syntheticClass() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(
                Opcodes.V1_8,
                Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                SYNTHETIC,
                null,
                "java/lang/Object",
                null);
        cw.visitEnd();
        return cw.toByteArray();
    }

    /**
     * How many probes JaCoCo's own flow analysis assigns to the class, the length every exec vector
     * of it has. The internal classes are JaCoCo core's own, the same ones the tool analyses with,
     * and the count is how the analysis is defined.
     */
    private static int probeCountOf(String name, byte[] classBytes) throws Exception {
        int[] total = {0};
        var coverage = new org.jacoco.core.internal.analysis.ClassCoverageImpl(name, 0L, false);
        var analyzer =
                new org.jacoco.core.internal.analysis.ClassAnalyzer(
                        coverage, null, new org.jacoco.core.internal.analysis.StringPool()) {
                    @Override
                    public void visitTotalProbeCount(int totalProbeCount) {
                        total[0] = totalProbeCount;
                    }
                };
        new ClassReader(classBytes)
                .accept(new org.jacoco.core.internal.flow.ClassProbesAdapter(analyzer, false), 0);
        return total[0];
    }

    /** Writes the class and returns the directory that holds it by class name. */
    private static Path classesDir(Path tmp, byte[] classBytes) throws Exception {
        return classesDir(tmp, SAMPLE, classBytes);
    }

    /** Writes the named class file under the shared classes directory and returns the directory. */
    private static Path classesDir(Path tmp, String name, byte[] classBytes) throws Exception {
        return underDir(tmp.resolve("classes"), name, classBytes);
    }

    /**
     * Writes a loader's own class under a directory of its own and returns it: a loader compiles
     * classes core does not hold, and two loaders may compile different code under one name.
     */
    private static Path loaderClassesDir(Path tmp, String dir, String name, byte[] classBytes)
            throws Exception {
        return underDir(tmp.resolve(dir), name, classBytes);
    }

    /** A loader's classes directory holding one class no exec of the test hits. */
    private static Path quietLoaderClasses(Path tmp, String dir) throws Exception {
        return loaderClassesDir(
                tmp, dir, "net/grug/covmaptest/Unused", classNamed("net/grug/covmaptest/Unused"));
    }

    private static Path underDir(Path root, String name, byte[] classBytes) throws Exception {
        Path file = root.resolve(name + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, classBytes);
        return root;
    }

    /** An exec file named for the flattened test path, holding one class's probes. */
    private static void writeExec(
            Path dir, String fileName, String class_, long id, boolean[] probes) throws Exception {
        Files.createDirectories(dir);
        ExecutionDataStore store = new ExecutionDataStore();
        store.put(new ExecutionData(id, class_, probes));
        try (var out = Files.newOutputStream(dir.resolve(fileName))) {
            ExecutionDataWriter writer = new ExecutionDataWriter(out);
            for (ExecutionData data : store.getContents()) {
                writer.visitClassExecution(data);
            }
            writer.flush();
        }
    }

    /**
     * The exec file as the agent's {@code getExecutionData} writes it: the session header first,
     * then the classes. Every per-test segment the runner cuts is such a file.
     */
    private static void writeAgentDump(
            Path dir, String fileName, String class_, long id, boolean[] probes) throws Exception {
        Files.createDirectories(dir);
        ExecutionDataStore store = new ExecutionDataStore();
        store.put(new ExecutionData(id, class_, probes));
        try (var out = Files.newOutputStream(dir.resolve(fileName))) {
            ExecutionDataWriter writer = new ExecutionDataWriter(out);
            writer.visitSessionInfo(new SessionInfo("the-test", 1L, 2L));
            for (ExecutionData data : store.getContents()) {
                writer.visitClassExecution(data);
            }
            writer.flush();
        }
    }

    /** An exec file the tool wrote, read back as the gate would. */
    private static ExecutionDataStore readExec(Path exec) throws Exception {
        ExecutionDataStore store = new ExecutionDataStore();
        try (InputStream in = Files.newInputStream(exec)) {
            ExecutionDataReader reader = new ExecutionDataReader(in);
            reader.setExecutionDataVisitor(store::put);
            while (reader.read()) {
                // the store took the entry
            }
        }
        return store;
    }

    /** The entry of one class in an exec the tool wrote. */
    private static ExecutionData dataNamed(ExecutionDataStore store, String name) {
        for (ExecutionData data : store.getContents()) {
            if (data.getName().equals(name)) {
                return data;
            }
        }
        throw new AssertionError("no exec data for " + name + ": " + store.getContents());
    }

    private static boolean[] probes(int count, int... hit) {
        boolean[] out = new boolean[count];
        for (int p : hit) {
            out[p] = true;
        }
        return out;
    }

    /** The build command: the core classes, then name/classes/execs per loader, in that order. */
    private static String[] buildArgs(Path coreClasses, Path map, String... loadersAndDirs) {
        List<String> args =
                new ArrayList<>(
                        List.of(
                                "build",
                                "--classes",
                                coreClasses.toString(),
                                "--commit",
                                "cafebabe",
                                "--out",
                                map.toString()));
        for (int i = 0; i < loadersAndDirs.length; i += 3) {
            args.add("--loader");
            args.add(loadersAndDirs[i]);
            args.add(loadersAndDirs[i + 1]);
            args.add(loadersAndDirs[i + 2]);
        }
        return args.toArray(String[]::new);
    }

    /** The reconstruct command: the core classes and the tests, then name/classes per loader. */
    private static String[] reconstructArgs(
            Path map, Path coreClasses, Path tests, Path out, String... loadersAndClasses) {
        List<String> args =
                new ArrayList<>(
                        List.of(
                                "reconstruct",
                                "--map",
                                map.toString(),
                                "--classes",
                                coreClasses.toString(),
                                "--tests",
                                tests.toString(),
                                "--out-dir",
                                out.toString(),
                                "--other-mods-dir",
                                otherModsDir(out).toString()));
        for (int i = 0; i < loadersAndClasses.length; i += 2) {
            args.add("--loader");
            args.add(loadersAndClasses[i]);
            args.add(loadersAndClasses[i + 1]);
        }
        return args.toArray(String[]::new);
    }

    /** The other mods' replay directory, the workflow's sibling of the carried execs' one. */
    private static Path otherModsDir(Path out) {
        return out.resolveSibling(out.getFileName() + "-dropped");
    }

    @Test
    void theTestPathFlatteningIsABijection() {
        assertEquals(
                "coverage/tests/a-Test.grug",
                CoverageMapTool.testPathOf("coverage.tests.a-Test.grug"));
        assertEquals(
                "coverage.tests.a-Test.grug",
                CoverageMapTool.flattenedOf("coverage/tests/a-Test.grug"));
    }

    @Test
    void buildRecordsWhatEachTestCoveredPerLoader(@TempDir Path tmp) throws Exception {
        byte[] classBytes = sampleClass();
        long id = CoverageMapTool.classId(classBytes);
        int probeCount = probeCountOf(SAMPLE, classBytes);
        Path coreClasses = classesDir(tmp, classBytes);

        // Loader A's own class, which only its run hits: a loader's classes are recorded under
        // that loader, never as core's, since each loader's report counts only its own classes.
        String loaderClass = "net/grug/covmaptest/LoaderA";
        byte[] loaderClassBytes = classNamed(loaderClass);
        long loaderId = CoverageMapTool.classId(loaderClassBytes);
        int loaderProbes = probeCountOf(loaderClass, loaderClassBytes);
        Path classesA = loaderClassesDir(tmp, "loader-a/classes", loaderClass, loaderClassBytes);
        Path classesB = quietLoaderClasses(tmp, "loader-b/classes");

        // Two segments of a-Test on A union, since a repeats dispatch cuts the suite more than
        // once, and B's own run keeps what B hit: the recorded coverage is per loader.
        Path execA = tmp.resolve("exec-a");
        Path execB = tmp.resolve("exec-b");
        writeExec(execA, "000-coverage.tests.a-Test.grug.exec", SAMPLE, id, probes(probeCount, 0));
        writeExec(execA, "001-coverage.tests.a-Test.grug.exec", SAMPLE, id, probes(probeCount, 1));
        writeExec(
                execA,
                "002-coverage.tests.b-Test.grug.exec",
                SAMPLE,
                id,
                probes(probeCount, 0, probeCount - 1));
        writeExec(
                execA,
                "003-coverage.tests.a-Test.grug.exec",
                loaderClass,
                loaderId,
                probes(loaderProbes, 0));
        writeExec(execA, "004-boot.exec", SAMPLE, id, probes(probeCount, 1));
        writeExec(execA, "005-jei.tests.a-Test.grug.dropped", SAMPLE, id, probes(probeCount, 2));
        writeExec(execB, "000-coverage.tests.a-Test.grug.exec", SAMPLE, id, probes(probeCount, 1));
        writeExec(
                execB, "001-loader.tests.a-Test.grug.exec", "loader/Other", 0x1234L, probes(2, 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "loader-a",
                                classesA.toString(),
                                execA.toString(),
                                "loader-b",
                                classesB.toString(),
                                execB.toString())));

        JsonObject tree = JsonParser.parseString(Files.readString(map)).getAsJsonObject();
        assertEquals(2L, tree.get("version").getAsLong());
        assertEquals("cafebabe", tree.get("commit").getAsString());
        JsonElement classInfo = tree.getAsJsonObject("classes").get(SAMPLE);
        assertEquals(
                Long.toUnsignedString(id), classInfo.getAsJsonObject().get("crc64").getAsString());
        assertEquals(probeCount, classInfo.getAsJsonObject().get("probes").getAsInt());
        // A loader's own class is in that loader's section, never in the core one.
        assertFalse(tree.getAsJsonObject("classes").has(loaderClass));
        JsonObject loaderA = tree.getAsJsonObject("loaders").getAsJsonObject("loader-a");
        assertEquals(
                Long.toUnsignedString(loaderId),
                loaderA.getAsJsonObject("classes")
                        .getAsJsonObject(loaderClass)
                        .get("crc64")
                        .getAsString());

        JsonObject aA =
                loaderA.getAsJsonObject("tests").getAsJsonObject("coverage/tests/a-Test.grug");
        assertEquals(
                List.of(0, 1),
                probeList(aA.get(SAMPLE).getAsJsonObject().get("probes").getAsJsonArray()));
        assertEquals(
                List.of(0),
                probeList(aA.get(loaderClass).getAsJsonObject().get("probes").getAsJsonArray()));
        assertTrue(
                aA.get(SAMPLE).getAsJsonObject().get("methods").toString().contains("hit"),
                "the executed method is recorded: " + aA);
        JsonObject bA =
                loaderA.getAsJsonObject("tests").getAsJsonObject("coverage/tests/b-Test.grug");
        assertEquals(
                List.of(0, probeCount - 1),
                probeList(bA.get(SAMPLE).getAsJsonObject().get("probes").getAsJsonArray()));

        JsonObject loaderB = tree.getAsJsonObject("loaders").getAsJsonObject("loader-b");
        JsonObject aB =
                loaderB.getAsJsonObject("tests").getAsJsonObject("coverage/tests/a-Test.grug");
        assertEquals(
                List.of(1),
                probeList(aB.get(SAMPLE).getAsJsonObject().get("probes").getAsJsonArray()));
        assertFalse(aB.has(loaderClass), "loader A's class is not in loader B's coverage");
        // The class the run's classes do not hold, and the boot segment, are not recorded as any
        // test's coverage; the other mod's dropped segment is recorded as the other-mods replay,
        // whose only counted part is a class initializer it made run (#897).
        assertFalse(loaderB.getAsJsonObject("tests").has("loader/tests/a-Test.grug"));
        assertFalse(loaderB.getAsJsonObject("tests").has("boot"));
        assertEquals(
                List.of(2),
                probeList(
                        loaderA.getAsJsonObject("otherMods")
                                .getAsJsonObject(SAMPLE)
                                .getAsJsonArray("probes")),
                "the other mod's segment's probes are recorded, but not as a test's");
    }

    @Test
    void buildAndReconstructReplayTheInitializerAnotherModsSegmentRan(@TempDir Path tmp)
            throws Exception {
        // #897: an initializer runs once per JVM, in the segment of whichever test first loaded
        // the class. When that is another mod's test, a run counts it from its dropped data, and a
        // carried-over test's base run has to hand that data on, or a pull request that runs no
        // test at all misses the initializer that only another mod's test made run.
        String name = "net/grug/covmaptest/WithInitializer";
        byte[] classBytes = classWithInitializerNamed(name);
        long id = CoverageMapTool.classId(classBytes);
        int probeCount = probeCountOf(name, classBytes);
        int initializer = initializerProbeOf(name, classBytes, id);
        int counted = (initializer + 1) % probeCount;
        Path coreClasses = classesDir(tmp, name, classBytes);
        Path classes = quietLoaderClasses(tmp, "loader/classes");
        Path execA = tmp.resolve("execA");
        writeExec(
                execA,
                "000-coverage.tests.a-Test.grug.exec",
                name,
                id,
                probes(probeCount, counted));
        writeExec(
                execA,
                "001-jei.tests.a-Test.grug.dropped",
                name,
                id,
                probes(probeCount, initializer));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "test-loader",
                                classes.toString(),
                                execA.toString())));

        JsonObject loader =
                JsonParser.parseString(Files.readString(map))
                        .getAsJsonObject()
                        .getAsJsonObject("loaders")
                        .getAsJsonObject("test-loader");
        // The other mod's segment is no test's coverage, and a core class only it named is still
        // in the map's classes section, or the replay could not be applied to this run's file.
        assertEquals(
                List.of(initializer),
                probeList(
                        loader.getAsJsonObject("otherMods")
                                .getAsJsonObject(name)
                                .getAsJsonArray("probes")));
        assertEquals(
                List.of(counted),
                probeList(
                        loader.getAsJsonObject("tests")
                                .getAsJsonObject("coverage/tests/a-Test.grug")
                                .getAsJsonObject(name)
                                .getAsJsonArray("probes")));
        assertEquals(
                probeCount,
                JsonParser.parseString(Files.readString(map))
                        .getAsJsonObject()
                        .getAsJsonObject("classes")
                        .getAsJsonObject(name)
                        .get("probes")
                        .getAsInt());

        Path outDir = tmp.resolve("carry-over");
        Path tests = tmp.resolve("tests.txt");
        Files.writeString(tests, "coverage/tests/a-Test.grug\n");
        assertEquals(
                0,
                CoverageMapTool.run(
                        reconstructArgs(
                                map,
                                coreClasses,
                                tests,
                                outDir,
                                "test-loader",
                                classes.toString())));

        ExecutionDataStore replayed = readExec(otherModsDir(outDir).resolve("test-loader.exec"));
        ExecutionData data = dataNamed(replayed, name);
        assertEquals(id, data.getId());
        assertTrue(data.getProbes()[initializer], "the initializer's probe is replayed");
        for (int p = 0; p < probeCount; p++) {
            if (p != initializer) {
                assertFalse(data.getProbes()[p], "only the initializer's probe is replayed");
            }
        }
    }

    @Test
    void reconstructSkipsOnlyAChangedClassInTheOtherModsReplay(@TempDir Path tmp) throws Exception {
        // The replay is no carried-over test: no selection proved the classes it touched
        // unaffected, so a class this run's build changed is skipped rather than failed on, or
        // any core change that a base run's other mods happened to touch would make the coverage
        // job red (#897). The class it did not change is still replayed, so one changed class does
        // not throw the whole replay away.
        String carried = "net/grug/covmaptest/Sample";
        String changedName = "net/grug/covmaptest/WithInitializerChanged";
        String keptName = "net/grug/covmaptest/WithInitializerKept";
        byte[] carriedBytes = classNamed(carried);
        byte[] changedBytes = classWithInitializerNamed(changedName);
        byte[] keptBytes = classWithInitializerNamed(keptName);
        long carriedId = CoverageMapTool.classId(carriedBytes);
        long changedId = CoverageMapTool.classId(changedBytes);
        long keptId = CoverageMapTool.classId(keptBytes);
        int carriedProbes = probeCountOf(carried, carriedBytes);
        int changedProbes = probeCountOf(changedName, changedBytes);
        int keptProbes = probeCountOf(keptName, keptBytes);
        int changedInitializer = initializerProbeOf(changedName, changedBytes, changedId);
        int keptInitializer = initializerProbeOf(keptName, keptBytes, keptId);
        Path coreClasses = classesDir(tmp, carried, carriedBytes);
        classesDir(tmp, changedName, changedBytes);
        classesDir(tmp, keptName, keptBytes);
        Path classes = quietLoaderClasses(tmp, "loader/classes");
        Path execA = tmp.resolve("execA");
        writeExec(
                execA,
                "000-coverage.tests.a-Test.grug.exec",
                carried,
                carriedId,
                probes(carriedProbes, 1));
        writeExec(
                execA,
                "001-jei.tests.a-Test.grug.dropped",
                changedName,
                changedId,
                probes(changedProbes, changedInitializer));
        writeExec(
                execA,
                "002-jei.tests.b-Test.grug.dropped",
                keptName,
                keptId,
                probes(keptProbes, keptInitializer));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "test-loader",
                                classes.toString(),
                                execA.toString())));

        // This run compiled one of the replayed classes differently, as a pull request that
        // changed it would: its recorded coverage is not evidence about this build's class.
        classesDir(tmp, changedName, classChangedNamed(changedName));
        Path outDir = tmp.resolve("carry-over");
        Path tests = tmp.resolve("tests.txt");
        Files.writeString(tests, "coverage/tests/a-Test.grug\n");
        assertEquals(
                0,
                CoverageMapTool.run(
                        reconstructArgs(
                                map,
                                coreClasses,
                                tests,
                                outDir,
                                "test-loader",
                                classes.toString())));

        assertTrue(
                Files.isRegularFile(
                        outDir.resolve("test-loader").resolve("coverage.tests.a-Test.grug.exec")),
                "a changed class in the replay does not stop the carried tests");
        ExecutionDataStore replayed = readExec(otherModsDir(outDir).resolve("test-loader.exec"));
        ExecutionData kept = dataNamed(replayed, keptName);
        assertTrue(
                kept.getProbes()[keptInitializer],
                "the unchanged class's initializer is still replayed");
        for (ExecutionData data : replayed.getContents()) {
            assertNotEquals(changedName, data.getName(), "the changed class is not replayed");
        }
    }

    private static List<Integer> probeList(JsonArray array) {
        List<Integer> out = new ArrayList<>();
        for (JsonElement p : array) {
            out.add(p.getAsInt());
        }
        return out;
    }

    @Test
    void buildRecordsASegmentNumberedAbove999(@TempDir Path tmp) throws Exception {
        // The segment number is written with %03d, which widens rather than truncating past 999:
        // a repeats dispatch writes 1000-... and later, and a reader that demanded three digits
        // would drop every test after the thousandth segment without saying so.
        byte[] classBytes = sampleClass();
        long id = CoverageMapTool.classId(classBytes);
        int probeCount = probeCountOf(SAMPLE, classBytes);
        Path coreClasses = classesDir(tmp, classBytes);
        Path classes = quietLoaderClasses(tmp, "loader/classes");
        Path execA = tmp.resolve("exec");
        writeExec(execA, "000-coverage.tests.a-Test.grug.exec", SAMPLE, id, probes(probeCount, 0));
        writeExec(execA, "1000-coverage.tests.b-Test.grug.exec", SAMPLE, id, probes(probeCount, 1));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "test-loader",
                                classes.toString(),
                                execA.toString())));

        JsonObject tests =
                JsonParser.parseString(Files.readString(map))
                        .getAsJsonObject()
                        .getAsJsonObject("loaders")
                        .getAsJsonObject("test-loader")
                        .getAsJsonObject("tests");
        assertTrue(tests.has("coverage/tests/a-Test.grug"), tests.toString());
        assertTrue(tests.has("coverage/tests/b-Test.grug"), tests.toString());
    }

    @Test
    void buildReadsTheSessionHeaderTheAgentStampsOnEveryDump(@TempDir Path tmp) throws Exception {
        byte[] classBytes = sampleClass();
        long id = CoverageMapTool.classId(classBytes);
        int probeCount = probeCountOf(SAMPLE, classBytes);
        Path coreClasses = classesDir(tmp, classBytes);
        Path classes = quietLoaderClasses(tmp, "loader/classes");
        Path execA = tmp.resolve("execA");
        writeAgentDump(
                execA, "000-coverage.tests.a-Test.grug.exec", SAMPLE, id, probes(probeCount, 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "test-loader",
                                classes.toString(),
                                execA.toString())));

        JsonElement a =
                JsonParser.parseString(Files.readString(map))
                        .getAsJsonObject()
                        .getAsJsonObject("loaders")
                        .getAsJsonObject("test-loader")
                        .getAsJsonObject("tests")
                        .get("coverage/tests/a-Test.grug");
        assertEquals(
                List.of(0),
                probeList(
                        a.getAsJsonObject()
                                .get(SAMPLE)
                                .getAsJsonObject()
                                .get("probes")
                                .getAsJsonArray()));
    }

    @Test
    void buildRecordsNothingForAClassTheAnalysisDoesNotRecord(@TempDir Path tmp) throws Exception {
        byte[] classBytes = sampleClass();
        long id = CoverageMapTool.classId(classBytes);
        int probeCount = probeCountOf(SAMPLE, classBytes);
        // The analysis records nothing for a synthetic class, and the id of one is the error
        // that says so: the map records only what the analysis records.
        assertNull(CoverageMapTool.classIdIfAnalyzed(syntheticClass()));
        assertThrows(IOException.class, () -> CoverageMapTool.classId(syntheticClass()));
        Path coreClasses = classesDir(tmp, classBytes);
        classesDir(tmp, SYNTHETIC, syntheticClass());
        Path classes = quietLoaderClasses(tmp, "loader/classes");
        Path execA = tmp.resolve("execA");
        writeExec(execA, "000-coverage.tests.a-Test.grug.exec", SAMPLE, id, probes(probeCount, 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "test-loader",
                                classes.toString(),
                                execA.toString())));

        // The synthetic class is among the run's classes, but not in the map: build used to die
        // on it before it learned the analysis records nothing for it.
        JsonObject tree = JsonParser.parseString(Files.readString(map)).getAsJsonObject();
        assertEquals(1, tree.getAsJsonObject("classes").size());
        assertFalse(tree.getAsJsonObject("classes").has(SYNTHETIC));
    }

    @Test
    void reconstructWritesTheRecordedProbesForTheNamedTest(@TempDir Path tmp) throws Exception {
        byte[] classBytes = sampleClass();
        long id = CoverageMapTool.classId(classBytes);
        int probeCount = probeCountOf(SAMPLE, classBytes);
        Path coreClasses = classesDir(tmp, classBytes);
        Path classes = quietLoaderClasses(tmp, "loader/classes");
        Path execA = tmp.resolve("execA");
        writeExec(execA, "000-coverage.tests.a-Test.grug.exec", SAMPLE, id, probes(probeCount, 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "test-loader",
                                classes.toString(),
                                execA.toString())));

        Path outDir = tmp.resolve("carry-over");
        Path tests = tmp.resolve("tests.txt");
        Files.writeString(tests, "coverage/tests/a-Test.grug\n");
        assertEquals(
                0,
                CoverageMapTool.run(
                        reconstructArgs(
                                map,
                                coreClasses,
                                tests,
                                outDir,
                                "test-loader",
                                classes.toString())));

        Path exec = outDir.resolve("test-loader").resolve("coverage.tests.a-Test.grug.exec");
        assertTrue(Files.isRegularFile(exec), "the carried-over test's exec was written");
        ExecutionDataStore store = readExec(exec);
        assertEquals(1, store.getContents().size());
        ExecutionData data = store.getContents().iterator().next();
        assertEquals(id, data.getId());
        assertEquals(SAMPLE, data.getName());
        assertEquals(probeCount, data.getProbes().length);
        // The one recorded probe is set, and every other probe the class has is not.
        assertTrue(data.getProbes()[0]);
        for (int p = 1; p < probeCount; p++) {
            assertTrue(!data.getProbes()[p]);
        }
    }

    @Test
    void reconstructSkipsAClassTheAnalysisDoesNotRecord(@TempDir Path tmp) throws Exception {
        byte[] classBytes = sampleClass();
        long id = CoverageMapTool.classId(classBytes);
        int probeCount = probeCountOf(SAMPLE, classBytes);
        // The map is built with the synthetic class among the run's classes, so it holds no
        // entry for it, and this run's classes hold it too.
        Path coreClasses = classesDir(tmp, classBytes);
        classesDir(tmp, SYNTHETIC, syntheticClass());
        Path classes = quietLoaderClasses(tmp, "loader/classes");
        Path execA = tmp.resolve("execA");
        writeExec(execA, "000-coverage.tests.a-Test.grug.exec", SAMPLE, id, probes(probeCount, 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "test-loader",
                                classes.toString(),
                                execA.toString())));

        Path outDir = tmp.resolve("carry-over");
        Path tests = tmp.resolve("tests.txt");
        Files.writeString(tests, "coverage/tests/a-Test.grug\n");
        assertEquals(
                0,
                CoverageMapTool.run(
                        reconstructArgs(
                                map,
                                coreClasses,
                                tests,
                                outDir,
                                "test-loader",
                                classes.toString())));

        // The carried-over exec holds the one recorded class with its recorded probe, and
        // nothing of the synthetic class the map does not record.
        ExecutionDataStore store =
                readExec(outDir.resolve("test-loader").resolve("coverage.tests.a-Test.grug.exec"));
        assertEquals(1, store.getContents().size());
        ExecutionData data = store.getContents().iterator().next();
        assertEquals(id, data.getId());
        assertEquals(SAMPLE, data.getName());
        assertTrue(data.getProbes()[0]);
        for (int p = 1; p < probeCount; p++) {
            assertTrue(!data.getProbes()[p]);
        }
    }

    @Test
    void reconstructRefusesAClassThatChangedUnderTheMap(@TempDir Path tmp) throws Exception {
        int probeCount = probeCountOf(SAMPLE, sampleClass());
        Path classesAtMapTime = classesDir(tmp.resolve("at-map-time"), sampleClass());
        Path classes = quietLoaderClasses(tmp, "loader/classes");
        Path execA = tmp.resolve("execA");
        writeExec(
                execA,
                "000-coverage.tests.a-Test.grug.exec",
                SAMPLE,
                CoverageMapTool.classId(sampleClass()),
                probes(probeCount, 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                classesAtMapTime,
                                map,
                                "test-loader",
                                classes.toString(),
                                execA.toString())));

        // This run's class is a changed one: the same method with more in it, a different id.
        Path classesAtRunTime = classesDir(tmp.resolve("at-run-time"), sampleClassChanged());
        Path outDir = tmp.resolve("carry-over");
        Path tests = tmp.resolve("tests.txt");
        Files.writeString(tests, "coverage/tests/a-Test.grug\n");
        assertEquals(
                1,
                CoverageMapTool.run(
                        reconstructArgs(
                                map,
                                classesAtRunTime,
                                tests,
                                outDir,
                                "test-loader",
                                classes.toString())));
    }

    @Test
    void reconstructRefusesAClassOfALoaderThatChangedUnderTheMap(@TempDir Path tmp)
            throws Exception {
        String adapter = "net/grug/covmaptest/Adapter";
        Path coreClasses = classesDir(tmp, sampleClass());
        Path classesAtMapTime =
                loaderClassesDir(tmp, "loader-at-map-time", adapter, classNamed(adapter));
        Path execA = tmp.resolve("execA");
        writeExec(
                execA,
                "000-coverage.tests.a-Test.grug.exec",
                adapter,
                CoverageMapTool.classId(classNamed(adapter)),
                probes(probeCountOf(adapter, classNamed(adapter)), 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "test-loader",
                                classesAtMapTime.toString(),
                                execA.toString())));

        // The loader recompiled that class, which the selection should have treated as a loader
        // change and run every coverage test: a map that cannot apply is a red run.
        Path classesAtRunTime =
                loaderClassesDir(tmp, "loader-at-run-time", adapter, classChangedNamed(adapter));
        Path outDir = tmp.resolve("carry-over");
        Path tests = tmp.resolve("tests.txt");
        Files.writeString(tests, "coverage/tests/a-Test.grug\n");
        assertEquals(
                1,
                CoverageMapTool.run(
                        reconstructArgs(
                                map,
                                coreClasses,
                                tests,
                                outDir,
                                "test-loader",
                                classesAtRunTime.toString())));
    }

    @Test
    void reconstructRefusesATestTheMapDoesNotHold(@TempDir Path tmp) throws Exception {
        byte[] classBytes = sampleClass();
        long id = CoverageMapTool.classId(classBytes);
        int probeCount = probeCountOf(SAMPLE, classBytes);
        Path coreClasses = classesDir(tmp, classBytes);
        Path classes = quietLoaderClasses(tmp, "loader/classes");
        Path execA = tmp.resolve("execA");
        writeExec(execA, "000-coverage.tests.a-Test.grug.exec", SAMPLE, id, probes(probeCount, 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "test-loader",
                                classes.toString(),
                                execA.toString())));

        Path outDir = tmp.resolve("carry-over");
        Path tests = tmp.resolve("tests.txt");
        // A test that ran on no loader of the recorded run holds nothing to carry over.
        Files.writeString(tests, "coverage/tests/never-ran-Test.grug\n");
        assertEquals(
                1,
                CoverageMapTool.run(
                        reconstructArgs(
                                map,
                                coreClasses,
                                tests,
                                outDir,
                                "test-loader",
                                classes.toString())));
    }

    @Test
    void reconstructRefusesALoaderTheMapDoesNotHold(@TempDir Path tmp) throws Exception {
        // A loader this run measured but the map's run did not has no recorded coverage, so
        // carrying a test over there would leave its classes uncounted: the run fails instead.
        byte[] classBytes = sampleClass();
        long id = CoverageMapTool.classId(classBytes);
        int probeCount = probeCountOf(SAMPLE, classBytes);
        Path coreClasses = classesDir(tmp, classBytes);
        Path classes = quietLoaderClasses(tmp, "loader/classes");
        Path execA = tmp.resolve("execA");
        writeExec(execA, "000-coverage.tests.a-Test.grug.exec", SAMPLE, id, probes(probeCount, 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "test-loader",
                                classes.toString(),
                                execA.toString())));

        Path tests = tmp.resolve("tests.txt");
        Files.writeString(tests, "coverage/tests/a-Test.grug\n");
        assertEquals(
                1,
                CoverageMapTool.run(
                        reconstructArgs(
                                map,
                                coreClasses,
                                tests,
                                tmp.resolve("carry-over"),
                                "another-loader",
                                classes.toString())));
    }

    @Test
    void reconstructSkipsABootOnlyLoaderThatRanNoTests(@TempDir Path tmp) throws Exception {
        // A boot-only loader's job uploads exec data, so its name reaches the reconstruct step even
        // though the loader runs no test: its map record holds the boot segment alone and no
        // per-test entry. A carry-over that named a test there used to fail the coverage job with
        // "the map has no recorded coverage of <test> on 1.7.10-forge" (#2477).
        byte[] classBytes = sampleClass();
        long id = CoverageMapTool.classId(classBytes);
        int probeCount = probeCountOf(SAMPLE, classBytes);
        Path coreClasses = classesDir(tmp, classBytes);
        Path classes = quietLoaderClasses(tmp, "loader/classes");
        Path execA = tmp.resolve("exec-a");
        writeExec(execA, "000-coverage.tests.a-Test.grug.exec", SAMPLE, id, probes(probeCount, 0));
        Path execBootOnly = tmp.resolve("exec-boot-only");
        writeExec(execBootOnly, "000-boot.exec", SAMPLE, id, probes(probeCount, 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "test-loader",
                                classes.toString(),
                                execA.toString(),
                                "1.7.10-forge",
                                classes.toString(),
                                execBootOnly.toString())));

        Path out = tmp.resolve("carry-over");
        Path tests = tmp.resolve("tests.txt");
        Files.writeString(tests, "coverage/tests/a-Test.grug\n");
        assertEquals(
                0,
                CoverageMapTool.run(
                        reconstructArgs(
                                map,
                                coreClasses,
                                tests,
                                out,
                                "test-loader",
                                classes.toString(),
                                "1.7.10-forge",
                                classes.toString())));

        // The loader that ran the test keeps its carried coverage, and nothing is written for the
        // boot-only loader, so the combine step has no exec of it to count.
        assertTrue(
                Files.isRegularFile(
                        out.resolve("test-loader").resolve("coverage.tests.a-Test.grug.exec")));
        assertFalse(
                Files.exists(out.resolve("1.7.10-forge")),
                "a loader that ran no tests gets no carried-over exec");
    }

    @Test
    void buildSkipsALoaderWhoseGameRewritesTheClassesItLoads(@TempDir Path tmp) throws Exception {
        // FML 1.7.10 rewrites every class of the mod jar as it loads, so the agent records ids of
        // bytes no class file in the tree holds (#2438). The map cannot replay those hits against
        // a later build, so a loader named as rewritten records no per-test coverage, and
        // reconstruct skips it the way it skips a boot-only leg (#2477). Without the name, a
        // mismatched id is still the "another build" failure every other loader's data must never
        // pass.
        byte[] classBytes = sampleClass();
        long id = CoverageMapTool.classId(classBytes);
        int probeCount = probeCountOf(SAMPLE, classBytes);
        Path coreClasses = classesDir(tmp, classBytes);
        Path plainClasses = quietLoaderClasses(tmp, "plain/classes");
        Path rewrittenClasses = quietLoaderClasses(tmp, "rewritten/classes");
        Path plainExecs = tmp.resolve("exec-plain");
        Path rewrittenExecs = tmp.resolve("exec-rewritten");
        writeExec(
                plainExecs,
                "001-coverage.tests.a-Test.grug.exec",
                SAMPLE,
                id,
                probes(probeCount, 0));
        writeExec(
                rewrittenExecs,
                "001-coverage.tests.a-Test.grug.exec",
                SAMPLE,
                id ^ 0x5a5aL,
                probes(probeCount, 0));

        Path map = tmp.resolve("map.json");
        String[] strict =
                buildArgs(
                        coreClasses,
                        map,
                        "plain",
                        plainClasses.toString(),
                        plainExecs.toString(),
                        "rewritten",
                        rewrittenClasses.toString(),
                        rewrittenExecs.toString());
        assertEquals(
                1, CoverageMapTool.run(strict), "a rewrite's id is refused unless it is named");

        List<String> rewrittenArgs = new ArrayList<>(List.of(strict));
        rewrittenArgs.add("--rewritten-loader");
        rewrittenArgs.add("rewritten");
        assertEquals(0, CoverageMapTool.run(rewrittenArgs.toArray(String[]::new)));

        JsonObject tree = JsonParser.parseString(Files.readString(map)).getAsJsonObject();
        assertTrue(
                tree.getAsJsonObject("loaders")
                        .getAsJsonObject("plain")
                        .getAsJsonObject("tests")
                        .has("coverage/tests/a-Test.grug"));
        JsonObject rewritten = tree.getAsJsonObject("loaders").getAsJsonObject("rewritten");
        assertTrue(
                rewritten.getAsJsonObject("tests").isEmpty(),
                "a loader the game rewrites records no per-test coverage: " + rewritten);

        Path out = tmp.resolve("carry-over");
        Path tests = tmp.resolve("tests.txt");
        Files.writeString(tests, "coverage/tests/a-Test.grug\n");
        assertEquals(
                0,
                CoverageMapTool.run(
                        reconstructArgs(
                                map,
                                coreClasses,
                                tests,
                                out,
                                "plain",
                                plainClasses.toString(),
                                "rewritten",
                                rewrittenClasses.toString())));
        assertTrue(
                Files.isRegularFile(
                        out.resolve("plain").resolve("coverage.tests.a-Test.grug.exec")));
        assertFalse(
                Files.exists(out.resolve("rewritten")),
                "a loader the map could not record gets no carried-over exec");
    }

    @Test
    void twoLoadersWithDifferentClassesKeepTheirOwnIds(@TempDir Path tmp) throws Exception {
        // Two loaders compile one class name with different code, which is why the map is per
        // loader: each loader's carried exec must hold its own class's id, or that loader's
        // report would count nothing.
        byte[] coreBytes = sampleClass();
        long coreId = CoverageMapTool.classId(coreBytes);
        int coreProbes = probeCountOf(SAMPLE, coreBytes);
        Path coreClasses = classesDir(tmp, coreBytes);

        String adapter = "net/grug/covmaptest/Adapter";
        byte[] adapterA = classNamed(adapter);
        byte[] adapterB = classChangedNamed(adapter);
        long idA = CoverageMapTool.classId(adapterA);
        long idB = CoverageMapTool.classId(adapterB);
        assertTrue(idA != idB, "the two loaders' classes differ");
        Path classesA = loaderClassesDir(tmp, "loader-a/classes", adapter, adapterA);
        Path classesB = loaderClassesDir(tmp, "loader-b/classes", adapter, adapterB);

        Path execA = tmp.resolve("exec-a");
        Path execB = tmp.resolve("exec-b");
        writeExec(
                execA,
                "000-coverage.tests.a-Test.grug.exec",
                SAMPLE,
                coreId,
                probes(coreProbes, 0));
        writeExec(
                execA,
                "001-coverage.tests.a-Test.grug.exec",
                adapter,
                idA,
                probes(probeCountOf(adapter, adapterA), 0));
        writeExec(
                execB,
                "000-coverage.tests.a-Test.grug.exec",
                SAMPLE,
                coreId,
                probes(coreProbes, 1));
        writeExec(
                execB,
                "001-coverage.tests.a-Test.grug.exec",
                adapter,
                idB,
                probes(probeCountOf(adapter, adapterB), 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "loader-a",
                                classesA.toString(),
                                execA.toString(),
                                "loader-b",
                                classesB.toString(),
                                execB.toString())));

        Path tests = tmp.resolve("tests.txt");
        Files.writeString(tests, "coverage/tests/a-Test.grug\n");
        Path out = tmp.resolve("carry-over");
        assertEquals(
                0,
                CoverageMapTool.run(
                        reconstructArgs(
                                map,
                                coreClasses,
                                tests,
                                out,
                                "loader-a",
                                classesA.toString(),
                                "loader-b",
                                classesB.toString())));

        ExecutionDataStore carriedA =
                readExec(out.resolve("loader-a").resolve("coverage.tests.a-Test.grug.exec"));
        ExecutionDataStore carriedB =
                readExec(out.resolve("loader-b").resolve("coverage.tests.a-Test.grug.exec"));
        assertEquals(idA, dataNamed(carriedA, adapter).getId());
        assertEquals(idB, dataNamed(carriedB, adapter).getId());
        // Core is one class in both runs, and each loader's exec holds it, so core's report
        // counts it from whichever loader ran the test.
        assertEquals(coreId, dataNamed(carriedA, SAMPLE).getId());
        assertEquals(coreId, dataNamed(carriedB, SAMPLE).getId());
    }

    @Test
    void reconstructCarriesASkippedLoadersCoreCoverageWithoutItsOwnClasses(@TempDir Path tmp)
            throws Exception {
        // #2062: a selection that runs one representative per loader family leaves the other
        // loaders' client legs unrun, and a core line only a skipped loader reached would read as
        // missed. The map holds that loader's tests, so its core probes are still this run's core
        // coverage, while its own classes have no bytes here to be counted against.
        byte[] classBytes = sampleClass();
        long id = CoverageMapTool.classId(classBytes);
        int probeCount = probeCountOf(SAMPLE, classBytes);
        Path coreClasses = classesDir(tmp, classBytes);

        String adapter = "net/grug/covmaptest/SkippedAdapter";
        byte[] adapterBytes = classNamed(adapter);
        long adapterId = CoverageMapTool.classId(adapterBytes);
        int adapterProbes = probeCountOf(adapter, adapterBytes);
        Path classesA = quietLoaderClasses(tmp, "loader-a/classes");
        Path classesB = loaderClassesDir(tmp, "loader-b/classes", adapter, adapterBytes);

        Path execA = tmp.resolve("exec-a");
        Path execB = tmp.resolve("exec-b");
        writeExec(execA, "000-coverage.tests.a-Test.grug.exec", SAMPLE, id, probes(probeCount, 0));
        writeExec(
                execB,
                "000-coverage.tests.a-Test.grug.exec",
                SAMPLE,
                id,
                probes(probeCount, probeCount - 1));
        writeExec(
                execB,
                "001-coverage.tests.a-Test.grug.exec",
                adapter,
                adapterId,
                probes(adapterProbes, 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "loader-a",
                                classesA.toString(),
                                execA.toString(),
                                "loader-b",
                                classesB.toString(),
                                execB.toString())));

        // This run measured loader-a alone, as one representative per family does.
        Path out = tmp.resolve("carry-over");
        Path tests = tmp.resolve("tests.txt");
        Files.writeString(tests, "coverage/tests/a-Test.grug\n");
        assertEquals(
                0,
                CoverageMapTool.run(
                        reconstructArgs(
                                map, coreClasses, tests, out, "loader-a", classesA.toString())));

        Path exec = out.resolve("loader-b").resolve("coverage.tests.a-Test.grug.exec");
        assertTrue(Files.isRegularFile(exec), "the skipped loader's test was carried for core");
        ExecutionDataStore store = readExec(exec);
        // Exactly its core-class probes: the loader class it compiled itself has no bytes in this
        // run, so it is dropped rather than counted.
        assertEquals(
                1,
                store.getContents().size(),
                "the skipped loader carries core alone: " + store.getContents());
        ExecutionData data = dataNamed(store, SAMPLE);
        assertEquals(id, data.getId());
        assertEquals(probeCount, data.getProbes().length);
        assertTrue(data.getProbes()[probeCount - 1]);
        for (int p = 0; p < probeCount - 1; p++) {
            assertFalse(data.getProbes()[p], "only the skipped loader's recorded probe is set");
        }
        // The named loader keeps its own both sections, which the skipped path does not change.
        ExecutionDataStore measured =
                readExec(out.resolve("loader-a").resolve("coverage.tests.a-Test.grug.exec"));
        assertEquals(1, measured.getContents().size());
        assertTrue(dataNamed(measured, SAMPLE).getProbes()[0]);
    }

    @Test
    void reconstructDropsAChangedCoreClassOfASkippedLoader(@TempDir Path tmp) throws Exception {
        // The carried class must still be this run's own class: a recorded core class the build
        // changed is dropped rather than counted, exactly as the other mods' replay does, while a
        // class this run still holds unchanged is carried.
        String changed = "net/grug/covmaptest/SkippedChanged";
        byte[] changedAtMapTime = classNamed(changed);
        long changedId = CoverageMapTool.classId(changedAtMapTime);
        int changedProbes = probeCountOf(changed, changedAtMapTime);
        byte[] sampleBytes = sampleClass();
        long sampleId = CoverageMapTool.classId(sampleBytes);
        int sampleProbes = probeCountOf(SAMPLE, sampleBytes);
        Path coreAtMapTime = classesDir(tmp, sampleBytes);
        classesDir(tmp, changed, changedAtMapTime);

        Path classesA = quietLoaderClasses(tmp, "loader-a/classes");
        Path classesB = quietLoaderClasses(tmp, "loader-b/classes");
        Path execA = tmp.resolve("exec-a");
        Path execB = tmp.resolve("exec-b");
        writeExec(
                execA,
                "000-coverage.tests.a-Test.grug.exec",
                SAMPLE,
                sampleId,
                probes(sampleProbes, 0));
        writeExec(
                execB,
                "000-coverage.tests.a-Test.grug.exec",
                SAMPLE,
                sampleId,
                probes(sampleProbes, 1));
        writeExec(
                execB,
                "001-coverage.tests.a-Test.grug.exec",
                changed,
                changedId,
                probes(changedProbes, 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreAtMapTime,
                                map,
                                "loader-a",
                                classesA.toString(),
                                execA.toString(),
                                "loader-b",
                                classesB.toString(),
                                execB.toString())));

        // This run's build changed that core class, so its recorded probes say nothing about the
        // class this run compiled.
        Path coreAtRunTime = tmp.resolve("at-run-time");
        underDir(coreAtRunTime, SAMPLE, sampleBytes);
        underDir(coreAtRunTime, changed, classChangedNamed(changed));

        Path out = tmp.resolve("carry-over");
        Path tests = tmp.resolve("tests.txt");
        Files.writeString(tests, "coverage/tests/a-Test.grug\n");
        assertEquals(
                0,
                CoverageMapTool.run(
                        reconstructArgs(
                                map, coreAtRunTime, tests, out, "loader-a", classesA.toString())));

        ExecutionDataStore store =
                readExec(out.resolve("loader-b").resolve("coverage.tests.a-Test.grug.exec"));
        assertEquals(
                1,
                store.getContents().size(),
                "the changed class is dropped: " + store.getContents());
        ExecutionData data = dataNamed(store, SAMPLE);
        assertEquals(sampleId, data.getId());
        assertTrue(data.getProbes()[1]);
        for (ExecutionData other : store.getContents()) {
            assertNotEquals(changed, other.getName(), "the changed class is not counted");
        }
    }

    @Test
    void buildRecordsAMapWithoutTestsWhenEveryTestWasCarriedOver(@TempDir Path tmp)
            throws Exception {
        // A selection that carries every coverage test over leaves no per-test exec data, and a
        // green run must not go red for a map its pull request never reads back.
        Path coreClasses = classesDir(tmp, sampleClass());
        Path classes = quietLoaderClasses(tmp, "loader/classes");
        Path execA = tmp.resolve("execA");
        writeExec(
                execA,
                "000-boot.exec",
                SAMPLE,
                CoverageMapTool.classId(sampleClass()),
                probes(probeCountOf(SAMPLE, sampleClass()), 0));

        Path map = tmp.resolve("map.json");
        assertEquals(
                0,
                CoverageMapTool.run(
                        buildArgs(
                                coreClasses,
                                map,
                                "test-loader",
                                classes.toString(),
                                execA.toString())));

        JsonObject tests =
                JsonParser.parseString(Files.readString(map))
                        .getAsJsonObject()
                        .getAsJsonObject("loaders")
                        .getAsJsonObject("test-loader")
                        .getAsJsonObject("tests");
        assertEquals(0, tests.size());
    }

    @Test
    void buildFailsOnAUsageErrorRatherThanReportingSuccess() {
        // A usage error must fail the step: exit 0 would let the coverage job carry on with no
        // map, which is exactly what the tool must never report as done (#786).
        assertEquals(2, CoverageMapTool.run(new String[] {"build", "--nope"}));
        assertEquals(2, CoverageMapTool.run(new String[] {"build"}));
        assertEquals(2, CoverageMapTool.run(new String[] {"build", "--classes", "."}));
        assertEquals(2, CoverageMapTool.run(new String[] {"build", "--loader", "x"}));
        // A loader named as rewritten must be one the run measured, or a typo would silently leave
        // its exec data out of the map.
        assertEquals(
                2,
                CoverageMapTool.run(
                        new String[] {
                            "build",
                            "--classes",
                            ".",
                            "--out",
                            "map.json",
                            "--loader",
                            "x",
                            ".",
                            ".",
                            "--rewritten-loader",
                            "y"
                        }));
    }

    @Test
    void reconstructFailsOnAUsageErrorRatherThanReportingSuccess() {
        assertEquals(2, CoverageMapTool.run(new String[] {"reconstruct", "--nope"}));
        assertEquals(2, CoverageMapTool.run(new String[] {"reconstruct"}));
        assertEquals(2, CoverageMapTool.run(new String[] {"reconstruct", "--map", "map.json"}));
        // A carry-over with no loader has no report to count it, so it is a usage error too.
        assertEquals(
                2,
                CoverageMapTool.run(
                        new String[] {
                            "reconstruct",
                            "--map",
                            "map.json",
                            "--classes",
                            ".",
                            "--tests",
                            "tests.txt",
                            "--out-dir",
                            "out"
                        }));
    }
}
