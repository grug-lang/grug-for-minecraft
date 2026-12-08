package net.grug.minecraft.covmap;

import org.jacoco.core.analysis.Analyzer;
import org.jacoco.core.analysis.CoverageBuilder;
import org.jacoco.core.analysis.IClassCoverage;
import org.jacoco.core.analysis.ICounter;
import org.jacoco.core.analysis.IMethodCoverage;
import org.jacoco.core.data.ExecutionData;
import org.jacoco.core.data.ExecutionDataReader;
import org.jacoco.core.data.ExecutionDataStore;
import org.jacoco.core.data.ExecutionDataWriter;

import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Records, per coverage test and per loader, what the test covered, and applies a recorded map to a
 * run's classes so a later run can carry a test's coverage over instead of rerunning the test
 * (#786).
 *
 * <p>{@code build} analyses the per-test exec files the agent cut during a run against the run's
 * own core classes and the classes each loader compiled, in one JVM (one invocation over every
 * file, not one per file), and writes a map of what each test covered on each loader: the core
 * classes the test reached and the loader's own classes, and per class the executed methods (name,
 * descriptor) and the probes it hit. A probe is JaCoCo's marker of a basic block, so the keys are
 * class, method and block rather than line, and a body edit that keeps the flow keeps the keys. The
 * map is data from the commit it was built on, which is why it is a CI artefact and never a file of
 * the repository.
 *
 * <p>{@code reconstruct} takes a map from an earlier commit, the classes of the commit being built,
 * and the loaders that run measured, and writes one exec file per named test and loader, holding
 * the probes the map says that test hit on that loader. The gate then counts those exec files like
 * the exec files of the tests that ran, each loader's for that loader and all of them for core.
 * Every class the map names is resolved by name against the run's classes and its id checked: a
 * class the map cannot apply to is a class that changed under it, which means the change reached
 * core or a loader and the selection should have run those tests, so the tool fails the run rather
 * than carry over coverage that may not hold.
 *
 * <p>A loader the map holds but this run did not measure gets the named tests' coverage too, with
 * this run's core classes alone (#2062): a selection that runs one representative per loader family
 * leaves the other loaders' client legs unrun, and a core line only one of them reached would
 * otherwise read as missed. Such a loader has no report of its own this run, so core is the only
 * report it can count in, and the classes it compiled itself are skipped rather than applied: a
 * recorded class with no bytes here, or with a different id, is dropped and the rest is carried.
 *
 * <p>The exec format and the class analysis are the JaCoCo core library's own, so nothing here
 * reinterprets the data the gate itself will read.
 */
public final class CoverageMapTool {

    /** The mod whose tests the map records, matching GrugCoverage's counted mod. */
    static final String COUNTED_MOD = "coverage";

    /**
     * The per-test exec files, named <counter>-<flattened test path>.exec, where the counter is the
     * segment's number, zero-padded to at least three digits and widening past 999, so
     * coverage/tests/a-Test.grug is 001-coverage.tests.a-Test.grug.exec.
     */
    private static final Pattern PER_TEST_EXEC = Pattern.compile("(\\d+)-(.+)\\.exec");

    /**
     * The segment of a test of another mod, which the gate does not count: its coverage is recorded
     * as the run's other-mod data, of which only a class initializer is counted, since it runs once
     * per JVM and whichever test first used the class cannot make it run again (#626, #897).
     */
    private static final Pattern OTHER_MOD_EXEC = Pattern.compile("(\\d+)-(.+)\\.dropped");

    private CoverageMapTool() {}

    /** A failure the run must stop on, with the reason the log has to say. */
    static final class ToolError extends Exception {
        final int exit;

        ToolError(int exit, String message) {
            super(message);
            this.exit = exit;
        }

        int exit() {
            return exit;
        }
    }

    public static void main(String[] args) {
        System.exit(run(args));
    }

    /** Visible for tests: the command, as an exit code rather than a {@link System#exit} call. */
    static int run(String[] args) {
        if (args.length == 0) {
            System.err.println("usage: CoverageMapTool " + "build|reconstruct ...");
            return 2;
        }
        try {
            if (args[0].equals("build")) {
                build(args);
            } else if (args[0].equals("reconstruct")) {
                reconstruct(args);
            } else {
                System.err.println("usage: CoverageMapTool " + "build|reconstruct ...");
                return 2;
            }
            return 0;
        } catch (ToolError e) {
            System.err.println("coverage-map-tool: " + e.getMessage());
            return e.exit();
        } catch (IOException e) {
            System.err.println("coverage-map-tool: " + e);
            return 1;
        }
    }

    /** The JaCoCo id of a class file, the CRC64 of its bytes, which pins the class. */
    static long classId(byte[] classBytes) throws IOException {
        Long id = classIdIfAnalyzed(classBytes);
        if (id == null) {
            throw new IOException("the analysis records nothing for the class");
        }
        return id;
    }

    /**
     * The JaCoCo id of a class file, or nothing when the analysis records nothing for it: the
     * analysis does not count a synthetic class, such as the marker javac synthesizes for a nested
     * class's private constructor, or a module class, and neither does the gate, so the map records
     * nothing for one either.
     */
    static Long classIdIfAnalyzed(byte[] classBytes) throws IOException {
        CoverageBuilder builder = new CoverageBuilder();
        new Analyzer(new ExecutionDataStore(), builder)
                .analyzeClass(new ByteArrayInputStream(classBytes), null);
        if (builder.getClasses().isEmpty()) {
            return null;
        }
        return builder.getClasses().iterator().next().getId();
    }

    /** The id of every class the analysis records, keyed by class name. */
    static Map<String, Long> analyzedIds(Map<String, byte[]> classes) throws IOException {
        Map<String, Long> ids = new TreeMap<>();
        for (Map.Entry<String, byte[]> classFile : classes.entrySet()) {
            Long id = classIdIfAnalyzed(classFile.getValue());
            if (id != null) {
                ids.put(classFile.getKey(), id);
            }
        }
        return ids;
    }

    // The flattening is a bijection for the paths the runner hands over, which are exactly
    // mod/tests/name.grug, so the inverse is the first two dot groups as directories and the
    // rest as the file name.

    static String testPathOf(String flattened) {
        int first = flattened.indexOf('.');
        int second = flattened.indexOf('.', first + 1);
        if (first < 0 || second < 0) {
            throw new IllegalArgumentException("not a flattened test path: " + flattened);
        }
        return flattened.substring(0, first)
                + "/"
                + flattened.substring(first + 1, second)
                + "/"
                + flattened.substring(second + 1);
    }

    static String flattenedOf(String testPath) {
        return testPath.replace('/', '.');
    }

    /** The core classes under dir, by class name, with their files' bytes. */
    static Map<String, byte[]> readClasses(Path dir) throws ToolError {
        Map<String, byte[]> classes = new TreeMap<>();
        List<Path> files;
        try (Stream<Path> walk = Files.walk(dir)) {
            files =
                    walk.filter(
                                    p ->
                                            Files.isRegularFile(p)
                                                    && p.getFileName()
                                                            .toString()
                                                            .endsWith(".class"))
                            .toList();
        } catch (IOException e) {
            throw new ToolError(1, "could not read the class files under " + dir + ": " + e);
        }
        for (Path file : files) {
            String name = dir.relativize(file).toString().replace(java.io.File.separatorChar, '/');
            name = name.substring(0, name.length() - ".class".length());
            try {
                classes.put(name, Files.readAllBytes(file));
            } catch (IOException e) {
                throw new ToolError(1, "could not read the class file " + file + ": " + e);
            }
        }
        if (classes.isEmpty()) {
            throw new ToolError(1, "no class files under " + dir + " to analyse against");
        }
        return classes;
    }

    /**
     * The run of one loader: its name, the class files it compiled, and the directory its per-test
     * exec segments were cut into. A loader's own classes differ from every other loader's, so the
     * map records them per loader.
     */
    private record LoaderRun(String name, Path classes, Path execs) {}

    /** The classes of one loader this run measured, for reconstruct. */
    private record LoaderClasses(String name, Path classes) {}

    /** What the map records for one loader: its own classes, the tests' hits and their methods. */
    private record LoaderRecord(
            Map<String, Long> classIds,
            Map<String, Integer> probeCounts,
            Map<String, Map<String, Set<Integer>>> hits,
            Map<String, Map<String, List<String>>> methods,
            Map<String, Set<Integer>> otherModHits) {}

    static void build(String[] args) throws IOException, ToolError {
        Path coreClassesDir = null;
        List<LoaderRun> loaders = new ArrayList<>();
        Set<String> rewrittenLoaders = new TreeSet<>();
        String commit = "";
        Path out = null;
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--classes" -> coreClassesDir = Path.of(args[++i]);
                case "--commit" -> commit = args[++i];
                case "--out" -> out = Path.of(args[++i]);
                case "--rewritten-loader" -> rewrittenLoaders.add(args[++i]);
                case "--loader" -> {
                    if (i + 3 >= args.length) {
                        throw new ToolError(
                                2,
                                "build: --loader needs a name, its classes directory and its"
                                        + " execs directory");
                    }
                    loaders.add(
                            new LoaderRun(args[i + 1], Path.of(args[i + 2]), Path.of(args[i + 3])));
                    i += 3;
                }
                default -> throw new ToolError(2, "build: unknown argument " + args[i]);
            }
        }
        if (coreClassesDir == null || out == null) {
            throw new ToolError(
                    2,
                    "usage: CoverageMapTool build --classes <core directory> --commit <sha>"
                            + " --out <file> [--loader <name> <classes dir> <execs dir>]..."
                            + " [--rewritten-loader <name>]...");
        }
        Set<String> loaderNames = new TreeSet<>();
        for (LoaderRun loader : loaders) {
            loaderNames.add(loader.name());
        }
        for (String rewritten : rewrittenLoaders) {
            if (!loaderNames.contains(rewritten)) {
                throw new ToolError(
                        2,
                        "build: --rewritten-loader names "
                                + rewritten
                                + ", which no --loader names");
            }
        }

        Map<String, byte[]> coreClasses = readClasses(coreClassesDir);
        Map<String, Long> coreIds = analyzedIds(coreClasses);
        // Core classes are the same in every loader's run, so the map records them once, and each
        // loader's section records only the classes that loader compiled itself.
        Map<String, Integer> coreProbeCounts = new TreeMap<>();
        Map<String, LoaderRecord> records = new TreeMap<>();
        for (LoaderRun loader : loaders) {
            if (rewrittenLoaders.contains(loader.name())) {
                // The game rewrites every class of this loader's jar as it loads: FML 1.7.10's
                // deobfuscation tweaker renames the classes' members, so the agent records the
                // rewritten bytes, and their ids match no class file this run compiled (#2438).
                // The hits cannot be replayed against a later build, so the map records none of
                // them; a loader with no per-test entry is the shape reconstruct already skips,
                // the way it skips a boot-only leg (#2477).
                System.out.println(
                        "coverage-map-tool: not recording "
                                + loader.name()
                                + ", whose game rewrites the classes it loads, so the ids in its"
                                + " exec data name no class file this run compiled");
                records.put(
                        loader.name(),
                        new LoaderRecord(
                                new TreeMap<>(),
                                new TreeMap<>(),
                                new TreeMap<>(),
                                new TreeMap<>(),
                                new TreeMap<>()));
                continue;
            }
            Map<String, byte[]> loaderClasses = readClasses(loader.classes());
            Map<String, byte[]> classes = new TreeMap<>(coreClasses);
            classes.putAll(loaderClasses);
            Map<String, Long> classIds = new TreeMap<>(coreIds);
            classIds.putAll(analyzedIds(loaderClasses));
            Map<String, Integer> loaderProbeCounts = new TreeMap<>();
            SegmentHits segments =
                    readHits(
                            loader,
                            classIds,
                            loaderClasses.keySet(),
                            coreProbeCounts,
                            loaderProbeCounts);
            Map<String, Integer> probeCounts = new TreeMap<>(coreProbeCounts);
            probeCounts.putAll(loaderProbeCounts);
            Map<String, Long> loaderIds = new TreeMap<>();
            for (String class_ : loaderProbeCounts.keySet()) {
                loaderIds.put(class_, classIds.get(class_));
            }
            records.put(
                    loader.name(),
                    new LoaderRecord(
                            loaderIds,
                            loaderProbeCounts,
                            segments.tests(),
                            executedMethods(classes, classIds, probeCounts, segments.tests()),
                            segments.otherMod()));
        }

        out.toFile().getParentFile().mkdirs();
        try (BufferedWriter w = Files.newBufferedWriter(out)) {
            writeMap(w, commit, coreIds, coreProbeCounts, records);
        } catch (IOException e) {
            throw new ToolError(1, "could not write the map to " + out + ": " + e);
        }
        Set<String> tests = new TreeSet<>();
        int entries = 0;
        int loaderClassCount = 0;
        for (LoaderRecord record : records.values()) {
            tests.addAll(record.hits().keySet());
            for (Map<String, Set<Integer>> perClass : record.hits().values()) {
                entries += perClass.size();
            }
            loaderClassCount += record.probeCounts().size();
        }
        System.out.println(
                "coverage-map-tool: recorded "
                        + tests.size()
                        + " test(s) over "
                        + records.size()
                        + " loader(s), "
                        + coreProbeCounts.size()
                        + " core classes and "
                        + loaderClassCount
                        + " loader classes ("
                        + entries
                        + " test-class entries) in "
                        + out);
        if (tests.isEmpty()) {
            // The selection may carry every coverage test over, which leaves no per-test data to
            // record. That is not a failure: a pull request's map is never read back, and a green
            // run must not go red for a map it does not need.
            System.out.println(
                    "coverage-map-tool: the run recorded no per-test coverage, which is what"
                            + " carrying every coverage test over leaves: the map holds none to"
                            + " carry over from this commit");
        }
    }

    /** What one loader's segments recorded: the counted tests' hits, and the other mods' hits. */
    private record SegmentHits(
            Map<String, Map<String, Set<Integer>>> tests, Map<String, Set<Integer>> otherMod) {}

    /**
     * The probes each test hit under one loader's exec data, keyed by test and class, with the
     * probe count of every class the hits are against: a core class's in coreProbeCounts, since the
     * map records it once, and the loader's own in loaderProbeCounts.
     *
     * <p>The other mods' segments are read too, into one union per class: their coverage is not
     * counted, but a class initializer that ran in one is, so a carried-over test needs them to
     * count what a run counts through combine-coverage.py's rescue (#897).
     */
    static SegmentHits readHits(
            LoaderRun loader,
            Map<String, Long> classIds,
            Set<String> loaderClassNames,
            Map<String, Integer> coreProbeCounts,
            Map<String, Integer> loaderProbeCounts)
            throws ToolError {
        Map<String, Map<String, Set<Integer>>> tests = new TreeMap<>();
        Map<String, Set<Integer>> otherMod = new TreeMap<>();
        List<Path> execs;
        try (Stream<Path> walk = Files.list(loader.execs())) {
            execs = walk.filter(Files::isRegularFile).toList();
        } catch (IOException e) {
            throw new ToolError(
                    1, "could not read the exec files under " + loader.execs() + ": " + e);
        }
        for (Path exec : execs) {
            String fileName = exec.getFileName().toString();
            Matcher matcher = PER_TEST_EXEC.matcher(fileName);
            boolean counted = matcher.matches();
            if (counted) {
                counted = matcher.group(2).startsWith(COUNTED_MOD + ".");
            }
            Matcher otherModMatcher = OTHER_MOD_EXEC.matcher(fileName);
            if (!counted && !otherModMatcher.matches()) {
                continue; // the boot's exec, or no exec at all
            }
            String test = null;
            if (counted) {
                try {
                    test = testPathOf(matcher.group(2));
                } catch (IllegalArgumentException e) {
                    continue;
                }
            }
            ExecutionDataStore store = new ExecutionDataStore();
            try (InputStream in = Files.newInputStream(exec)) {
                ExecutionDataReader reader = new ExecutionDataReader(in);
                // The agent stamps every dump with its session header, which holds no coverage to
                // record, but the reader demands a visitor for it.
                reader.setSessionInfoVisitor(sessionInfo -> {});
                reader.setExecutionDataVisitor(store::put);
                while (reader.read()) {
                    // the store took the entry
                }
            } catch (IOException e) {
                throw new ToolError(1, "could not read the exec file " + exec + ": " + e);
            }
            for (ExecutionData data : store.getContents()) {
                String class_ = data.getName();
                Long id = classIds.get(class_);
                if (id == null) {
                    // A class the map does not record: vanilla's, or a synthetic one the analysis
                    // does not record and the gate does not count.
                    continue;
                }
                if (!id.equals(data.getId())) {
                    throw new ToolError(
                            1,
                            "the exec file "
                                    + exec
                                    + " holds "
                                    + class_
                                    + " with an id that is not the id of the run's own"
                                    + " classes: the data is from another build");
                }
                Map<String, Integer> counts =
                        loaderClassNames.contains(class_) ? loaderProbeCounts : coreProbeCounts;
                boolean[] probes = data.getProbes();
                if (!counted) {
                    // A class the other mods' segments never actually ran stays out of the map:
                    // its empty probe list would name it without anything to replay.
                    Set<Integer> classHits = otherMod.computeIfAbsent(class_, k -> new TreeSet<>());
                    for (int p = 0; p < probes.length; p++) {
                        if (probes[p]) {
                            classHits.add(p);
                        }
                    }
                    if (classHits.isEmpty()) {
                        otherMod.remove(class_);
                    } else {
                        counts.put(class_, probes.length);
                    }
                    continue;
                }
                counts.put(class_, probes.length);
                Set<Integer> hit =
                        tests.computeIfAbsent(test, k -> new TreeMap<>())
                                .computeIfAbsent(class_, k -> new TreeSet<>());
                for (int p = 0; p < probes.length; p++) {
                    if (probes[p]) {
                        hit.add(p);
                    }
                }
            }
        }
        return new SegmentHits(tests, otherMod);
    }

    /**
     * The executed methods, per test and class: the JaCoCo core library assigns each probe's hit to
     * the instructions it guards, and a method counts as executed when any of its instructions did.
     */
    static Map<String, Map<String, List<String>>> executedMethods(
            Map<String, byte[]> classes,
            Map<String, Long> classIds,
            Map<String, Integer> probeCounts,
            Map<String, Map<String, Set<Integer>>> hits)
            throws ToolError {
        Map<String, Map<String, List<String>>> executedMethods = new TreeMap<>();
        for (Map.Entry<String, Map<String, Set<Integer>>> test : hits.entrySet()) {
            for (Map.Entry<String, Set<Integer>> classEntry : test.getValue().entrySet()) {
                byte[] classBytes = classes.get(classEntry.getKey());
                int probeCount = probeCounts.get(classEntry.getKey());
                boolean[] hit = new boolean[probeCount];
                for (int p : classEntry.getValue()) {
                    hit[p] = true;
                }
                ExecutionDataStore store = new ExecutionDataStore();
                store.put(
                        new ExecutionData(
                                classIds.get(classEntry.getKey()), classEntry.getKey(), hit));
                CoverageBuilder coverage = new CoverageBuilder();
                try {
                    new Analyzer(store, coverage)
                            .analyzeClass(new ByteArrayInputStream(classBytes), null);
                } catch (IOException e) {
                    throw new ToolError(
                            1,
                            "could not analyse the run's own class "
                                    + classEntry.getKey()
                                    + " for "
                                    + test.getKey()
                                    + ": "
                                    + e);
                }
                IClassCoverage classCoverage = coverage.getClasses().iterator().next();
                List<String> methods = new ArrayList<>();
                for (IMethodCoverage method : classCoverage.getMethods()) {
                    ICounter counter = method.getInstructionCounter();
                    if (counter.getCoveredCount() > 0) {
                        methods.add(method.getName() + ":" + method.getDesc());
                    }
                }
                executedMethods
                        .computeIfAbsent(test.getKey(), k -> new TreeMap<>())
                        .put(classEntry.getKey(), methods);
            }
        }
        return executedMethods;
    }

    static void writeMap(
            BufferedWriter w,
            String commit,
            Map<String, Long> coreIds,
            Map<String, Integer> coreProbeCounts,
            Map<String, LoaderRecord> loaders)
            throws IOException {
        w.write("{");
        w.write("\"version\":2,");
        w.write("\"commit\":\"" + json(commit) + "\",");
        w.write("\"classes\":");
        writeClasses(w, coreIds, coreProbeCounts);
        w.write(",\"loaders\":{");
        boolean first = true;
        for (Map.Entry<String, LoaderRecord> loader : loaders.entrySet()) {
            if (!first) {
                w.write(",");
            }
            first = false;
            LoaderRecord record = loader.getValue();
            w.write("\"" + json(loader.getKey()) + "\":{");
            w.write("\"classes\":");
            writeClasses(w, record.classIds(), record.probeCounts());
            w.write(",\"tests\":");
            writeTests(w, record.hits(), record.methods());
            w.write(",\"otherMods\":");
            writeProbes(w, record.otherModHits());
            w.write("}");
        }
        w.write("}}");
    }

    /** Writes one class section: the class's id and the length of its probe vector. */
    static void writeClasses(
            BufferedWriter w, Map<String, Long> classIds, Map<String, Integer> probeCounts)
            throws IOException {
        w.write("{");
        boolean first = true;
        for (Map.Entry<String, Integer> probeCount : probeCounts.entrySet()) {
            if (!first) {
                w.write(",");
            }
            first = false;
            w.write("\"" + json(probeCount.getKey()) + "\":{");
            w.write(
                    "\"crc64\":\""
                            + Long.toUnsignedString(classIds.get(probeCount.getKey()))
                            + "\",");
            w.write("\"probes\":" + probeCount.getValue());
            w.write("}");
        }
        w.write("}");
    }

    /** Writes one tests section: per test, the classes it hit and their methods and probes. */
    static void writeTests(
            BufferedWriter w,
            Map<String, Map<String, Set<Integer>>> hits,
            Map<String, Map<String, List<String>>> executedMethods)
            throws IOException {
        w.write("{");
        boolean first = true;
        for (Map.Entry<String, Map<String, Set<Integer>>> test : hits.entrySet()) {
            if (!first) {
                w.write(",");
            }
            first = false;
            w.write("\"" + json(test.getKey()) + "\":{");
            boolean firstClass = true;
            for (Map.Entry<String, Set<Integer>> classHits : test.getValue().entrySet()) {
                if (!firstClass) {
                    w.write(",");
                }
                firstClass = false;
                w.write("\"" + json(classHits.getKey()) + "\":{");
                List<String> methods =
                        executedMethods
                                .getOrDefault(test.getKey(), Map.of())
                                .getOrDefault(classHits.getKey(), List.of());
                w.write("\"methods\":[");
                for (int i = 0; i < methods.size(); i++) {
                    if (i > 0) {
                        w.write(",");
                    }
                    w.write("\"" + json(methods.get(i)) + "\"");
                }
                w.write("],");
                w.write("\"probes\":[");
                List<Integer> sorted = new ArrayList<>(classHits.getValue());
                for (int i = 0; i < sorted.size(); i++) {
                    if (i > 0) {
                        w.write(",");
                    }
                    w.write(Integer.toString(sorted.get(i)));
                }
                w.write("]");
                w.write("}");
            }
            w.write("}");
        }
        w.write("}");
    }

    /** Writes one section of class to hit probes, for the other mods' segments' union. */
    static void writeProbes(BufferedWriter w, Map<String, Set<Integer>> hits) throws IOException {
        w.write("{");
        boolean first = true;
        for (Map.Entry<String, Set<Integer>> classHits : hits.entrySet()) {
            if (!first) {
                w.write(",");
            }
            first = false;
            // The same per-class shape a test's section has, so reconstruct reads both the same.
            w.write("\"" + json(classHits.getKey()) + "\":{\"probes\":[");
            List<Integer> sorted = new ArrayList<>(classHits.getValue());
            for (int i = 0; i < sorted.size(); i++) {
                if (i > 0) {
                    w.write(",");
                }
                w.write(Integer.toString(sorted.get(i)));
            }
            w.write("]}");
        }
        w.write("}");
    }

    static String json(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }

    static void reconstruct(String[] args) throws IOException, ToolError {
        Path mapPath = null;
        Path coreClassesDir = null;
        Path testsPath = null;
        Path outDir = null;
        Path otherModsDir = null;
        List<LoaderClasses> loaders = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--map" -> mapPath = Path.of(args[++i]);
                case "--classes" -> coreClassesDir = Path.of(args[++i]);
                case "--tests" -> testsPath = Path.of(args[++i]);
                case "--out-dir" -> outDir = Path.of(args[++i]);
                case "--other-mods-dir" -> otherModsDir = Path.of(args[++i]);
                case "--loader" -> {
                    if (i + 2 >= args.length) {
                        throw new ToolError(
                                2, "reconstruct: --loader needs a name and its classes directory");
                    }
                    loaders.add(new LoaderClasses(args[i + 1], Path.of(args[i + 2])));
                    i += 2;
                }
                default -> throw new ToolError(2, "reconstruct: unknown argument " + args[i]);
            }
        }
        if (mapPath == null
                || coreClassesDir == null
                || testsPath == null
                || outDir == null
                || otherModsDir == null) {
            throw new ToolError(
                    2,
                    "usage: CoverageMapTool reconstruct --map <file> --classes <core dir>"
                            + " --tests <file> --out-dir <dir> --other-mods-dir <dir>"
                            + " --loader <name> <classes dir> [--loader ...]...");
        }
        if (loaders.isEmpty()) {
            throw new ToolError(
                    2,
                    "reconstruct: no --loader named, so there is no runner to carry the tests"
                            + " over on");
        }

        Map<String, Object> map = readMap(Files.readString(mapPath));
        @SuppressWarnings("unchecked")
        Map<String, Map<String, Object>> coreClassInfo =
                (Map<String, Map<String, Object>>) map.get("classes");
        @SuppressWarnings("unchecked")
        Map<String, Map<String, Object>> mapLoaders =
                (Map<String, Map<String, Object>>) map.get("loaders");

        Map<String, byte[]> coreClasses = readClasses(coreClassesDir);
        Map<String, Long> coreIds = analyzedIds(coreClasses);
        Files.createDirectories(outDir);
        Files.createDirectories(otherModsDir);
        List<String> tests = Files.readAllLines(testsPath);
        Set<String> measured = new TreeSet<>();
        for (LoaderClasses loader : loaders) {
            measured.add(loader.name());
        }
        int written = 0;
        int otherModsWritten = 0;
        for (LoaderClasses loader : loaders) {
            Map<String, Object> record = mapLoaders.get(loader.name());
            if (record == null) {
                throw new ToolError(
                        1,
                        "the map has no recorded coverage of "
                                + loader.name()
                                + ", which this run measured, so the tests carried over there"
                                + " have no coverage to count; the selection must have run them");
            }
            @SuppressWarnings("unchecked")
            Map<String, Map<String, Object>> loaderClassInfo =
                    (Map<String, Map<String, Object>>) record.get("classes");
            @SuppressWarnings("unchecked")
            Map<String, Map<String, Map<String, Object>>> recorded =
                    (Map<String, Map<String, Map<String, Object>>>) record.get("tests");
            if (recorded == null || recorded.isEmpty()) {
                // A loader whose map record holds no per-test entry ran no test when the map was
                // built, which is the shape of a boot-only leg: its only exec data is the boot
                // segment, so any carried-over test is one it never ran and cannot apply to it.
                // Writing an exec for such a test would either claim coverage that does not exist
                // or, before this check, fail the run (#2477).
                System.out.println(
                        "coverage-map-tool: skipping "
                                + loader.name()
                                + ", whose map record holds no per-test coverage: it ran no"
                                + " tests, so no carried-over test applies there");
                continue;
            }
            Map<String, byte[]> loaderClasses = readClasses(loader.classes());
            Map<String, Long> loaderIds = analyzedIds(loaderClasses);
            Path loaderOut = outDir.resolve(loader.name());
            Files.createDirectories(loaderOut);
            for (String test : tests) {
                if (test.isBlank()) {
                    continue;
                }
                Map<String, Map<String, Object>> entry = recorded.get(test);
                if (entry == null || entry.isEmpty()) {
                    throw new ToolError(
                            1,
                            "the map has no recorded coverage of "
                                    + test
                                    + " on "
                                    + loader.name()
                                    + ", so it cannot be carried over; the selection must have"
                                    + " run it");
                }
                ExecutionDataStore store =
                        storeOf(
                                entry,
                                loaderClasses,
                                loaderClassInfo,
                                loaderIds,
                                coreClasses,
                                coreClassInfo,
                                coreIds,
                                "coverage of " + test,
                                "the selection must have run those tests",
                                true);
                Path exec = loaderOut.resolve(flattenedOf(test) + ".exec");
                writeExec(exec, store);
                written++;
                System.out.println(
                        "coverage-map-tool: carried over "
                                + test
                                + " on "
                                + loader.name()
                                + " from "
                                + store.getContents().size()
                                + " class(es)");
            }
            @SuppressWarnings("unchecked")
            Map<String, Map<String, Object>> otherMods =
                    (Map<String, Map<String, Object>>) record.get("otherMods");
            if (otherMods != null && !otherMods.isEmpty()) {
                // The other mods' segments are replayed as the gate's dropped data, never as a
                // counted test's: combine-coverage.py counts only the class initializers they
                // made run, which is what a run counts of them too (#897). No selection proved
                // anything about the classes these segments touched, so the replay takes what
                // this run's build still has unchanged and skips the rest: a class this run
                // changed is not evidence about the class this run compiled.
                ExecutionDataStore store =
                        storeOf(
                                otherMods,
                                loaderClasses,
                                loaderClassInfo,
                                loaderIds,
                                coreClasses,
                                coreClassInfo,
                                coreIds,
                                "coverage of another mod's tests",
                                "this run's classes differ from the map's",
                                false);
                int skipped = otherMods.size() - store.getContents().size();
                if (skipped > 0) {
                    System.out.println(
                            "coverage-map-tool: skipped "
                                    + skipped
                                    + " class(es) of the other mods' recorded coverage of "
                                    + loader.name()
                                    + " that this run's build changed or no longer has");
                }
                if (store.getContents().isEmpty()) {
                    System.out.println(
                            "coverage-map-tool: nothing of the other mods' recorded coverage of "
                                    + loader.name()
                                    + " still applies to this run's build, so nothing was"
                                    + " replayed");
                } else {
                    Path exec = otherModsDir.resolve(loader.name() + ".exec");
                    writeExec(exec, store);
                    otherModsWritten++;
                    System.out.println(
                            "coverage-map-tool: replayed the other mods' recorded coverage of "
                                    + loader.name()
                                    + " from "
                                    + store.getContents().size()
                                    + " class(es) to "
                                    + exec);
                }
            }
        }
        // A loader in the map that this run did not measure still contributes the named tests'
        // core coverage, and only that: its own classes have no bytes here, so storeOf resolves
        // against this run's core classes with no loader maps and drops what it cannot apply
        // (#2062). Writing the execs under the same layout lets the workflow's existing
        // coverage/carry-over/*/ glob hand them to combine-coverage.py, where core is the only
        // report they can count in.
        for (Map.Entry<String, Map<String, Object>> mapLoader : mapLoaders.entrySet()) {
            String name = mapLoader.getKey();
            if (measured.contains(name)) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Map<String, Map<String, Object>>> recorded =
                    (Map<String, Map<String, Map<String, Object>>>)
                            mapLoader.getValue().get("tests");
            Map<String, Map<String, Map<String, Object>>> recordedOrEmpty =
                    recorded == null ? Map.of() : recorded;
            Path loaderOut = outDir.resolve(name);
            Files.createDirectories(loaderOut);
            int testCount = 0;
            int classCount = 0;
            for (String test : tests) {
                if (test.isBlank()) {
                    continue;
                }
                // A test the map holds nothing of on this loader writes an empty exec, which
                // counts nothing: the layout stays one exec per named test and loader, and the
                // combine step logs no missing file for a test that never ran there.
                ExecutionDataStore store =
                        storeOf(
                                recordedOrEmpty.getOrDefault(test, Map.of()),
                                Map.of(),
                                Map.of(),
                                Map.of(),
                                coreClasses,
                                coreClassInfo,
                                coreIds,
                                "coverage of " + test,
                                "this run's core classes differ from the map's",
                                false);
                writeExec(loaderOut.resolve(flattenedOf(test) + ".exec"), store);
                testCount++;
                classCount += store.getContents().size();
                written++;
            }
            System.out.println(
                    "coverage-map-tool: carried over the core coverage of "
                            + testCount
                            + " test(s) of "
                            + name
                            + " without that loader's own classes, which this run did not"
                            + " measure ("
                            + classCount
                            + " class(es))");
        }
        if (written == 0) {
            throw new ToolError(1, "no test named to carry over, so nothing was carried over");
        }
        System.out.println(
                "coverage-map-tool: wrote "
                        + written
                        + " exec file(s) to "
                        + outDir
                        + " and "
                        + otherModsWritten
                        + " other-mod exec file(s) to "
                        + otherModsDir);
    }

    /**
     * One recorded section's classes as exec data, resolved against this run's own classes and
     * checked: a class the map names that changed under it fails the run, because the coverage
     * recorded for it may not hold.
     *
     * @param what the recorded coverage the section is, for the failure messages
     * @param hint what to do about a class that changed under the map
     * @param required whether a class this run does not hold, or holds changed, fails the run: true
     *     for a carried-over test, which the selection proved unaffected, and false for the other
     *     mods' replay, which no selection proved anything about, so a class that changed since the
     *     map was recorded is skipped rather than counted or failed on
     */
    static ExecutionDataStore storeOf(
            Map<String, Map<String, Object>> entry,
            Map<String, byte[]> loaderClasses,
            Map<String, Map<String, Object>> loaderClassInfo,
            Map<String, Long> loaderIds,
            Map<String, byte[]> coreClasses,
            Map<String, Map<String, Object>> coreClassInfo,
            Map<String, Long> coreIds,
            String what,
            String hint,
            boolean required)
            throws ToolError {
        ExecutionDataStore store = new ExecutionDataStore();
        for (Map.Entry<String, Map<String, Object>> classEntry : entry.entrySet()) {
            String class_ = classEntry.getKey();
            // The loader's own classes come first: a name both dirs held would be the loader's
            // class as far as its own report is concerned.
            byte[] classBytes = loaderClasses.get(class_);
            Map<String, Object> classInfo = loaderClassInfo.get(class_);
            Long headId = loaderIds.get(class_);
            if (classBytes == null) {
                classBytes = coreClasses.get(class_);
                classInfo = coreClassInfo.get(class_);
                headId = coreIds.get(class_);
            }
            if (classBytes == null) {
                if (!required) {
                    continue;
                }
                throw new ToolError(
                        1,
                        "the recorded "
                                + what
                                + " holds the class "
                                + class_
                                + ", which is not among this run's classes");
            }
            if (classInfo == null) {
                if (!required) {
                    continue;
                }
                throw new ToolError(
                        1,
                        "the map has no class entry for "
                                + class_
                                + ", which "
                                + what
                                + " covered");
            }
            long storedId = Long.parseUnsignedLong((String) classInfo.get("crc64"));
            int probeCount = (int) ((Number) classInfo.get("probes")).longValue();
            // The map names only classes the analysis records, so a class without an id here is
            // one that changed between the map's commit and this run.
            if (headId == null || headId != storedId) {
                if (!required) {
                    continue;
                }
                throw new ToolError(
                        1,
                        "the class "
                                + class_
                                + " changed between the commit the map was recorded on and this"
                                + " run, so the recorded "
                                + what
                                + " cannot be applied; "
                                + hint);
            }
            boolean[] probes = new boolean[probeCount];
            @SuppressWarnings("unchecked")
            List<Number> recordedProbes = (List<Number>) classEntry.getValue().get("probes");
            for (Number p : recordedProbes) {
                int probe = p.intValue();
                if (probe < 0 || probe >= probeCount) {
                    throw new ToolError(
                            1,
                            "the map's recorded probe "
                                    + probe
                                    + " of "
                                    + class_
                                    + " is out of range for the class's "
                                    + probeCount
                                    + " probes");
                }
                probes[probe] = true;
            }
            store.put(new ExecutionData(headId, class_, probes));
        }
        return store;
    }

    /** Writes the probes as the agent's own exec file, so the gate reads it like any other. */
    static void writeExec(Path exec, ExecutionDataStore store) throws IOException {
        try (OutputStream out = Files.newOutputStream(exec)) {
            ExecutionDataWriter writer = new ExecutionDataWriter(out);
            for (ExecutionData data : store.getContents()) {
                writer.visitClassExecution(data);
            }
            writer.flush();
        }
    }

    static Map<String, Object> readMap(String text) throws IOException {
        Object value = new JsonReader(text).readValue();
        if (!(value instanceof Map)) {
            throw new IOException("the map is not a JSON object");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) value;
        if (!map.containsKey("version")
                || !map.containsKey("classes")
                || !map.containsKey("loaders")) {
            throw new IOException("the map is missing version, classes or loaders");
        }
        Object version = map.get("version");
        if (!(version instanceof Number) || ((Number) version).intValue() != 2) {
            throw new IOException(
                    "the map is version " + version + ", and this tool reads version 2");
        }
        return map;
    }

    static final class JsonReader {
        private final String text;
        private int pos;

        JsonReader(String text) {
            this.text = text;
        }

        Object readValue() throws IOException {
            skipSpace();
            if (pos >= text.length()) {
                throw new IOException("the map ends before its value");
            }
            char c = text.charAt(pos);
            switch (c) {
                case '{' -> {
                    Map<String, Object> object = new LinkedHashMap<>();
                    pos++;
                    skipSpace();
                    if (peek() == '}') {
                        pos++;
                        return object;
                    }
                    while (true) {
                        String key = readString();
                        skipSpace();
                        if (!consume(':')) {
                            throw new IOException("the map's object holds no colon at " + pos);
                        }
                        object.put(key, readValue());
                        skipSpace();
                        if (consume(',')) {
                            continue;
                        }
                        if (consume('}')) {
                            return object;
                        }
                        throw new IOException("the map's object is unterminated at " + pos);
                    }
                }
                case '[' -> {
                    List<Object> array = new ArrayList<>();
                    pos++;
                    skipSpace();
                    if (peek() == ']') {
                        pos++;
                        return array;
                    }
                    while (true) {
                        array.add(readValue());
                        skipSpace();
                        if (consume(',')) {
                            continue;
                        }
                        if (consume(']')) {
                            return array;
                        }
                        throw new IOException("the map's array is unterminated at " + pos);
                    }
                }
                case '"' -> {
                    return readString();
                }
                case 't' -> {
                    if (text.startsWith("true", pos)) {
                        pos += 4;
                        return Boolean.TRUE;
                    }
                    throw new IOException("the map holds a bare true at " + pos);
                }
                case 'f' -> {
                    if (text.startsWith("false", pos)) {
                        pos += 5;
                        return Boolean.FALSE;
                    }
                    throw new IOException("the map holds a bare false at " + pos);
                }
                case 'n' -> {
                    if (text.startsWith("null", pos)) {
                        pos += 4;
                        return null;
                    }
                    throw new IOException("the map holds a bare null at " + pos);
                }
                default -> {
                    if (c == '-' || (c >= '0' && c <= '9')) {
                        int start = pos;
                        while (pos < text.length()
                                && (text.charAt(pos) == '-'
                                        || text.charAt(pos) == '.'
                                        || (text.charAt(pos) >= '0' && text.charAt(pos) <= '9'))) {
                            pos++;
                        }
                        return Long.parseLong(text.substring(start, pos));
                    }
                    throw new IOException("the map holds an unknown value at " + pos + ": " + c);
                }
            }
        }

        private char peek() throws IOException {
            if (pos >= text.length()) {
                throw new IOException("the map ends inside a value");
            }
            return text.charAt(pos);
        }

        private boolean consume(char expected) throws IOException {
            if (pos < text.length() && text.charAt(pos) == expected) {
                pos++;
                return true;
            }
            return false;
        }

        private void skipSpace() {
            while (pos < text.length() && text.charAt(pos) <= ' ') {
                pos++;
            }
        }

        private String readString() throws IOException {
            if (peek() != '"') {
                throw new IOException("the map holds a string marker out of place at " + pos);
            }
            pos++;
            StringBuilder out = new StringBuilder();
            while (true) {
                if (pos >= text.length()) {
                    throw new IOException("the map's string is unterminated");
                }
                char c = text.charAt(pos++);
                switch (c) {
                    case '"' -> {
                        return out.toString();
                    }
                    case '\\' -> {
                        char escape = text.charAt(pos++);
                        switch (escape) {
                            case '"' -> out.append('"');
                            case '\\' -> out.append('\\');
                            case '/' -> out.append('/');
                            case 'n' -> out.append('\n');
                            case 'r' -> out.append('\r');
                            case 't' -> out.append('\t');
                            case 'b' -> out.append('\b');
                            case 'f' -> out.append('\f');
                            case 'u' -> {
                                out.append(
                                        Character.toChars(
                                                Integer.parseInt(
                                                        text.substring(pos, pos + 4), 16)));
                                pos += 4;
                            }
                            default -> {
                                throw new IOException(
                                        "the map's string holds an unknown escape at " + pos);
                            }
                        }
                    }
                    default -> out.append(c);
                }
            }
        }
    }
}
