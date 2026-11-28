package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Covers the host side of {@code String.translate}: the selected language's asset file, the
 * fallback to en_us, a key in neither, a key in another mod's file, a language code that names no
 * file, the refusal and failure paths a game run cannot reach, and the per-dispatch running mod
 * those entries read.
 *
 * <p>Every test uses its own mod name, so a file one test writes can never be the file another test
 * reads, whatever the cache holds. The parsed tables are kept per mod, language and version of the
 * files, which is what the test that rewrites a file in place pins.
 */
class StringTranslateTest {

    @TempDir Path tmp;

    private File mods;
    private File game;
    private Field adapterField;
    private Object savedAdapter;
    private final List<String> reported = new ArrayList<>();
    private String language = "en_us";

    @BeforeEach
    void installAnAdapterWithTheTwoDirectories() throws Exception {
        mods = Files.createDirectories(tmp.resolve("mods")).toFile();
        game = Files.createDirectories(tmp.resolve("game")).toFile();
        GrugTestState.testRunActive = false;
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
        reported.clear();
        adapterField = GrugCore.class.getDeclaredField("adapter");
        adapterField.setAccessible(true);
        savedAdapter = adapterField.get(null);
        adapterField.set(null, adapter());
    }

    @AfterEach
    void removeTheAdapterAndTheRunningMod() throws Exception {
        adapterField.set(null, savedAdapter);
        GrugScriptDispatch.end(null);
    }

    private Object adapter() {
        return Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] {ModLoaderAdapter.class},
                (proxy, method, args) -> {
                    // The name is read before isDefault, because languageCode is a default method
                    // this adapter answers itself.
                    switch (method.getName()) {
                        case "getGrugModsDirectory":
                            return mods;
                        case "getGameDirectory":
                            return game;
                        case "languageCode":
                            return language;
                        case "logError":
                            reported.add((String) args[0]);
                            return null;
                        default:
                            if (method.isDefault()) {
                                return InvocationHandler.invokeDefault(proxy, method, args);
                            }
                            throw new AssertionError("unexpected adapter call " + method.getName());
                    }
                });
    }

    private Path shipped(String mod, String file, String text) throws Exception {
        Path path = mods.toPath().resolve(mod).resolve("assets/grug/lang").resolve(file);
        Files.createDirectories(path.getParent());
        Files.write(path, text.getBytes(StandardCharsets.UTF_8));
        return path;
    }

    private static String translate(String mod, String key) {
        String previous = GrugScriptDispatch.begin(mod);
        try {
            return HostFunctions.String_translate(key);
        } finally {
            GrugScriptDispatch.end(previous);
        }
    }

    private static String translateWith(String mod, String key, String value) {
        String previous = GrugScriptDispatch.begin(mod);
        try {
            return HostFunctions.String_translate_with(key, value);
        } finally {
            GrugScriptDispatch.end(previous);
        }
    }

    @Test
    void theSelectedLanguagesTextIsAnswered() throws Exception {
        shipped("known", "en_us.json", "{\"a\": \"A\"}");
        shipped("known", "zh_cn.json", "{\"a\": \"甲\"}");
        language = "zh_cn";

        assertEquals("甲", translate("known", "a"), "The selected language's text should answer.");
        // The second call reads the cached tables, which is the path a screen's every frame takes.
        assertEquals("甲", translate("known", "a"), "The cached text should answer the same.");
    }

    @Test
    void aRewrittenAssetFileAnswersItsNewText() throws Exception {
        shipped("rewritten", "en_us.json", "{\"a\": \"Before\"}");
        assertEquals("Before", translate("rewritten", "a"), "The first call reads the file.");
        assertEquals(
                "Before",
                translate("rewritten", "a"),
                "The second call is the one served from the parsed tables.");

        // The file changes under the same name and with a different length, which is the change a
        // cache keyed by name alone could not see: a player who edits a language file reads the new
        // text on the next call.
        shipped("rewritten", "en_us.json", "{\"a\": \"After the rewrite\"}");
        assertEquals("After the rewrite", translate("rewritten", "a"));
    }

    @Test
    void anotherModsLanguageFileNeverAnswers() throws Exception {
        shipped("caller", "en_us.json", "{\"a\": \"Mine\", \"shared\": \"Mine too\"}");
        shipped("neighbour", "en_us.json", "{\"b\": \"Theirs\", \"shared\": \"Theirs too\"}");

        assertEquals("Mine", translate("caller", "a"), "The caller's own file should answer.");
        assertEquals(
                "Mine too",
                translate("caller", "shared"),
                "The caller's own text should win over another mod's.");
        assertEquals(
                "b",
                translate("caller", "b"),
                "A key only another mod ships should answer the key itself.");
    }

    @Test
    void aRewriteOfTheSameLengthIsStillSeen() throws Exception {
        // The stamp holds the modification time as well as the size, so a rewrite that keeps the
        // length is still a new file: a cache keyed by size alone would answer the old text.
        shipped("samelen", "en_us.json", "{\"a\": \"Before\"}");
        assertEquals("Before", translate("samelen", "a"));
        assertEquals("Before", translate("samelen", "a"), "The tables should be cached by now.");

        Path file = shipped("samelen", "en_us.json", "{\"a\": \"After!\"}");
        // A fixed later time, so the test pins the stamp's time rather than the clock's
        // resolution: the size did not change, so only the modification time tells them apart.
        Files.setLastModifiedTime(file, FileTime.fromMillis(4_000_000_000_000L));
        assertEquals("After!", translate("samelen", "a"));
    }

    @Test
    void aLanguageCodeThatNamesNoFileIsRefused() throws Exception {
        // Every one of these would leave the language directory if it were joined onto a path, so
        // each is refused before any file is read, as File.open refuses such a path.
        for (String code :
                new String[] {"../en_us", "zh_cn/../../secret", "/etc/passwd", "..", "zh-cn"}) {
            language = code;
            reported.clear();
            assertEquals("a", translate("unsafe", "a"), "No file should answer for " + code);
            assertTrue(
                    reported.stream().anyMatch(text -> text.contains("is not a file name")),
                    "The code " + code + " should be reported: " + reported);
        }
    }

    @Test
    void aSafeLanguageCodeIsAccepted() {
        assertNull(HostFunctions.languageCodeProblem("en_us"));
        assertNull(HostFunctions.languageCodeProblem("zh_cn"));
        assertNull(HostFunctions.languageCodeProblem("es_mx"));
        assertNull(HostFunctions.languageCodeProblem("en_gb"));
        assertNull(
                HostFunctions.languageCodeProblem(""),
                "An empty code names no file, but the host replaces one with en_us before the"
                        + " check, so the check itself has nothing to refuse.");
        assertNull(HostFunctions.languageCodeProblem("a1_b2"));
        assertNull(
                HostFunctions.languageCodeProblem("console"),
                "A name that merely starts like a device name is not one.");
        assertTrue(HostFunctions.languageCodeProblem("zh cn").contains("is not a file name"));
        assertTrue(HostFunctions.languageCodeProblem("a\\b").contains("is not a file name"));
        assertTrue(HostFunctions.languageCodeProblem("a.b").contains("is not a file name"));
        // Characters beside the ends of the two accepted ranges: above z and between 9 and a.
        assertTrue(HostFunctions.languageCodeProblem("\u00e9").contains("is not a file name"));
        assertTrue(HostFunctions.languageCodeProblem(":").contains("is not a file name"));
    }

    @Test
    void aDeviceNameWindowsReservesIsRefusedAsALanguageCode() {
        // Each builds a name Windows hands to a device rather than a file, which File.open refuses
        // the same way, so the shared check refuses them here too.
        for (String code : new String[] {"con", "prn", "aux", "nul", "com1", "lpt9"}) {
            assertTrue(
                    HostFunctions.languageCodeProblem(code).contains("device name"),
                    code + " should be refused as a device name.");
        }
    }

    @Test
    void aLanguageCodeInUppercaseReadsItsLowercaseFile() throws Exception {
        // The host lowercases the loader's code before the check, so a loader that reports EN_US
        // reads en_us.json rather than being refused.
        shipped("upper", "en_us.json", "{\"a\": \"A\"}");
        language = "EN_US";

        assertEquals("A", translate("upper", "a"));
        assertEquals(
                "EN_US",
                ((ModLoaderAdapter) adapterField.get(null)).languageCode(),
                "The test should pin the loader's own casing, which the host lowercases.");
    }

    @Test
    void aSelectedFileWithoutEnUsStillAnswersItsOwnText() throws Exception {
        shipped("onlyselected", "zh_cn.json", "{\"a\": \"甲\"}");
        language = "zh_cn";

        assertEquals("甲", translate("onlyselected", "a"), "The selected file alone should answer.");
        assertEquals(
                "b",
                translate("onlyselected", "b"),
                "A key the selected file lacks, with no en_us, answers the key itself.");
    }

    @Test
    void aDeletedFileStopsAnsweringItsOldText() throws Exception {
        Path file = shipped("deleted", "en_us.json", "{\"a\": \"A\"}");
        assertEquals("A", translate("deleted", "a"));
        assertEquals("A", translate("deleted", "a"), "The tables should be cached by now.");

        // The stamp of an absent file differs from the cached one, so the cache is skipped and the
        // old text stops answering rather than outliving the file.
        Files.delete(file);
        assertEquals("a", translate("deleted", "a"), "A deleted file should answer no old text.");
    }

    @Test
    void aKeyTheSelectedLanguageLacksFallsBackToEnUs() throws Exception {
        shipped("fallback", "en_us.json", "{\"a\": \"A\"}");
        shipped("fallback", "zh_cn.json", "{\"b\": \"乙\"}");
        language = "zh_cn";

        assertEquals("A", translate("fallback", "a"), "en_us should answer a key zh_cn lacks.");
        assertEquals("乙", translate("fallback", "b"), "zh_cn's own key should still answer.");
    }

    @Test
    void anAbsentLanguageFileFallsBackToEnUs() throws Exception {
        shipped("absent", "en_us.json", "{\"a\": \"A\"}");
        language = "fr_fr";

        assertEquals("A", translate("absent", "a"));
    }

    @Test
    void aKeyInNeitherFileAnswersTheKey() throws Exception {
        shipped("neither", "en_us.json", "{\"a\": \"A\"}");

        assertEquals("b", translate("neither", "b"));
    }

    @Test
    void aModWithNoLanguageFileAtAllAnswersTheKey() throws Exception {
        // No file is shipped, so the selected language and the fallback are both absent.
        assertEquals("a", translate("nofile", "a"));
    }

    @Test
    void aBrokenSelectedFileIsReportedAndFallsBack() throws Exception {
        shipped("broken", "en_us.json", "{\"a\": \"A\"}");
        shipped("broken", "zh_cn.json", "not json");
        language = "zh_cn";

        assertEquals("A", translate("broken", "a"));
        assertTrue(
                reported.stream().anyMatch(text -> text.contains("zh_cn.json")),
                "The broken file should be reported: " + reported);

        // A file that is fixed answers its new text on the next call, because a broken read is not
        // cached.
        shipped("broken", "zh_cn.json", "{\"a\": \"乙\"}");
        assertEquals("乙", translate("broken", "a"));
    }

    @Test
    void aBrokenFallbackFileStillAnswersTheSelectedLanguage() throws Exception {
        // The contract both files share: a file this host cannot read contributes no texts, is
        // reported on every call, and the other file still answers. Nothing is cached for the pair,
        // so fixing the broken file is seen on the next call rather than after a restart.
        shipped("brokenfallback", "en_us.json", "not json");
        shipped("brokenfallback", "zh_cn.json", "{\"a\": \"甲\"}");
        language = "zh_cn";

        assertEquals("甲", translate("brokenfallback", "a"));
        assertTrue(
                reported.stream().anyMatch(text -> text.contains("en_us.json")),
                "The broken fallback should be reported: " + reported);

        shipped("brokenfallback", "en_us.json", "{\"b\": \"B\"}");
        assertEquals(
                "B",
                translate("brokenfallback", "b"),
                "A fixed fallback should answer on the next call, because nothing was cached.");
    }

    @Test
    void anUnreadableFallbackStillAnswersTheSelectedLanguage() throws Exception {
        // The same contract through a path refused rather than parsed, and the pair is not cached
        // because the fallback's stamp cannot be read.
        shipped("dirfallback", "zh_cn.json", "{\"a\": \"甲\"}");
        Files.createDirectories(
                mods.toPath().resolve("dirfallback").resolve("assets/grug/lang/en_us.json"));
        language = "zh_cn";

        assertEquals("甲", translate("dirfallback", "a"));
        assertTrue(
                reported.stream().anyMatch(text -> text.contains("names a directory")),
                "The unreadable fallback should be reported: " + reported);
    }

    @Test
    void aNestedValueIsNotTextAndDoesNotHideTheStringsBesideIt() throws Exception {
        // A value that is not a string is skipped, and one that is not a primitive at all short
        // circuits the check, while the strings beside them still answer.
        shipped(
                "nested",
                "en_us.json",
                "{\"a\": \"A\", \"b\": 1, \"c\": {\"d\": \"D\"}, \"e\": \"E\"}");

        assertEquals("A", translate("nested", "a"));
        assertEquals("b", translate("nested", "b"), "A number should answer its key.");
        assertEquals("c", translate("nested", "c"), "An object should answer its key.");
        assertEquals("E", translate("nested", "e"));
    }

    @Test
    void aLoaderThatNamesNoLanguageReadsEnUs() throws Exception {
        // The interface's own answer, which a loader that has no language to name inherits.
        shipped("defaultlang", "en_us.json", "{\"a\": \"A\"}");
        adapterField.set(
                null,
                Proxy.newProxyInstance(
                        getClass().getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "getGrugModsDirectory":
                                    return mods;
                                case "getGameDirectory":
                                    return game;
                                case "logError":
                                    reported.add((String) args[0]);
                                    return null;
                                default:
                                    if (method.isDefault()) {
                                        return InvocationHandler.invokeDefault(proxy, method, args);
                                    }
                                    throw new AssertionError(
                                            "unexpected adapter call " + method.getName());
                            }
                        }));

        assertEquals("en_us", ((ModLoaderAdapter) adapterField.get(null)).languageCode());
        assertEquals("A", translate("defaultlang", "a"));
    }

    @Test
    void aLanguageFileThatIsNotAnObjectIsReported() throws Exception {
        shipped("array", "en_us.json", "[\"a\"]");

        assertEquals("a", translate("array", "a"));
        assertTrue(
                reported.stream().anyMatch(text -> text.contains("not a JSON object")),
                "A non-object file should be reported: " + reported);
    }

    @Test
    void aLanguageFileThatIsNotTextIsReported() throws Exception {
        Path file =
                mods.toPath().resolve("bytes").resolve("assets/grug/lang").resolve("en_us.json");
        Files.createDirectories(file.getParent());
        // A lone 0xFF is not UTF-8, which File.read_text also reports rather than replacing.
        Files.write(file, new byte[] {'{', '"', 'a', '"', ':', ' ', '"', (byte) 0xFF, '"', '}'});

        assertEquals("a", translate("bytes", "a"));
        assertTrue(
                reported.stream().anyMatch(text -> text.contains("not UTF-8")),
                "A file with bytes that are not UTF-8 should be reported: " + reported);
    }

    @Test
    void aDirectoryWhereTheFileBelongsIsReported() throws Exception {
        Path file =
                mods.toPath()
                        .resolve("directory")
                        .resolve("assets/grug/lang")
                        .resolve("en_us.json");
        Files.createDirectories(file);

        assertEquals("a", translate("directory", "a"));
        assertTrue(
                reported.stream().anyMatch(text -> text.contains("names a directory")),
                "A directory should be reported: " + reported);
    }

    @Test
    void aSymbolicLinkAtAnyComponentBelowTheModsDirectoryIsReported() throws Exception {
        Path outside = Files.createDirectories(tmp.resolve("outside"));
        Files.write(
                Files.createDirectories(outside.resolve("assets/grug/lang")).resolve("en_us.json"),
                "{\"a\": \"Outside\"}".getBytes(StandardCharsets.UTF_8));
        // Every component a read walks through: the mod's own directory and each directory below
        // it, and the file itself. A check on the leaf alone would follow a link at any of the
        // others out of the mod's directory.
        String[][] components = {
            {"moddir", ""},
            {"assets", "assets"},
            {"grug", "assets/grug"},
            {"lang", "assets/grug/lang"},
            {"leaf", "assets/grug/lang/en_us.json"},
        };
        for (String[] component : components) {
            String mod = "link_" + component[0];
            Path link = mods.toPath().resolve(mod);
            if (!component[1].isEmpty()) {
                link = link.resolve(component[1]);
            }
            Files.createDirectories(link.getParent());
            try {
                Files.createSymbolicLink(link, outside);
            } catch (UnsupportedOperationException | IOException e) {
                // A filesystem or account without symbolic links, where these arms cannot be
                // reached.
                return;
            }
            reported.clear();
            assertEquals(
                    "a",
                    translate(mod, "a"),
                    "A link at " + component[1] + " should answer no text.");
            assertTrue(
                    reported.stream().anyMatch(text -> text.contains("symbolic link")),
                    "A link at " + component[1] + " should be reported: " + reported);
        }
    }

    @Test
    void aFileThatCannotBeReadIsReported() throws Exception {
        shipped("unreadable", "en_us.json", "{\"a\": \"A\"}");
        File file =
                mods.toPath()
                        .resolve("unreadable")
                        .resolve("assets/grug/lang")
                        .resolve("en_us.json")
                        .toFile();
        // A file the process cannot read, which a root run ignores, so the arm below is skipped
        // there rather than asserted on a read that went through.
        file.setReadable(false, true);
        if (file.canRead()) return;
        try {
            assertEquals("a", translate("unreadable", "a"));
        } finally {
            file.setReadable(true, true);
        }
        assertTrue(
                reported.stream().anyMatch(text -> text.contains("en_us.json")),
                "An unreadable file should be reported: " + reported);
    }

    @Test
    void aCallWithNoRunningModIsRefused() {
        GrugScriptDispatch.begin(null);

        assertEquals("a", HostFunctions.String_translate("a"));
        assertTrue(
                reported.stream()
                        .anyMatch(
                                text ->
                                        text.contains("String.translate")
                                                && text.contains(
                                                        "no overlay, screen or test script")),
                "The refusal should name the entry and the reason: " + reported);
        assertEquals("a", HostFunctions.String_translate_with("a", "x"));
    }

    @Test
    void anEmptyOrAbsentLanguageCodeUsesEnUs() throws Exception {
        shipped("codeless", "en_us.json", "{\"a\": \"A\"}");
        language = "";
        assertEquals("A", translate("codeless", "a"), "An empty code should read en_us.");

        shipped("noCode", "en_us.json", "{\"a\": \"A\"}");
        language = null;
        assertEquals("A", translate("noCode", "a"), "A null code should read en_us.");
    }

    @Test
    void translateWithReadsTheSelectedLanguageAndTheFallback() throws Exception {
        shipped("withselected", "zh_cn.json", "{\"sel\": \"甲 %s\"}");
        shipped("withselected", "en_us.json", "{\"fb\": \"Fallback %s\"}");
        language = "zh_cn";

        assertEquals(
                "甲 X",
                translateWith("withselected", "sel", "X"),
                "The selected language's text should fill its placeholder.");
        assertEquals(
                "Fallback X",
                translateWith("withselected", "fb", "X"),
                "en_us should fill a text the selected language lacks.");
    }

    @Test
    void translateWithFillsTheOnePlaceholderOnce() throws Exception {
        shipped(
                "filled",
                "en_us.json",
                "{\"delta\": \"Delta %s\", \"two\": \"%s and %s\", \"plain\": \"Plain\"}");

        assertEquals("Delta X", translateWith("filled", "delta", "X"));
        assertEquals(
                "x and %s", translateWith("filled", "two", "x"), "Only the first %s is filled.");
        assertEquals(
                "Plain", translateWith("filled", "plain", "x"), "A text with no %s is unchanged.");
        assertEquals(
                "unknown", translateWith("filled", "unknown", "x"), "The key answers with no %s.");
        assertEquals(
                "Delta 50%",
                translateWith("filled", "delta", "50%"),
                "A percent in the value is not read as a format.");
    }

    @Test
    void theDispatchPutsBackTheModItFound() {
        assertNull(GrugScriptDispatch.runningMod());
        String outer = GrugScriptDispatch.begin("outer");
        assertNull(outer);
        assertEquals("outer", GrugScriptDispatch.runningMod());
        String inner = GrugScriptDispatch.begin("inner");
        assertEquals("outer", inner, "begin answers the mod that was running before it.");
        assertEquals("inner", GrugScriptDispatch.runningMod());
        GrugScriptDispatch.end(inner);
        assertEquals("outer", GrugScriptDispatch.runningMod(), "end puts the outer mod back.");
        GrugScriptDispatch.end(outer);
        assertNull(GrugScriptDispatch.runningMod());
    }
}
