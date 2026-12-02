package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/**
 * Covers every behaviour of {@link GrugJoinedLevel}: no CI variable, no joined client, a joined
 * client whose answer names no address, the first joined answer of a CI run, and a later one. The
 * three-argument overload takes the CI variable's value and the join's address themselves, so no
 * environment change is needed, and the two-argument one is exercised as the client adapters call
 * it, with this process's own environment.
 */
class GrugJoinedLevelTest {

    @Test
    void onlyTheFirstJoinedAnswerOfACiClientIsPrinted() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PrintStream saved = System.out;
        try {
            System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
            GrugJoinedLevel.observe("a local world", "");
            GrugJoinedLevel.observe("127.0.0.1:25565", "127.0.0.1:25565", null);
            GrugJoinedLevel.observe("127.0.0.1:25565", "127.0.0.1:25565", "");
            GrugJoinedLevel.observe("a local world", null, "127.0.0.1:25565");
            GrugJoinedLevel.observe("a local world", "", "127.0.0.1:25565");
            GrugJoinedLevel.observe("127.0.0.1:25565", "127.0.0.1:25565", "127.0.0.1:25565");
            GrugJoinedLevel.observe("a later answer", "127.0.0.1:25565", "127.0.0.1:25565");
        } finally {
            System.setOut(saved);
        }
        assertEquals(
                "[GRUG MULTIPLAYER] the joined client's first level name is 127.0.0.1:25565\n",
                out.toString(StandardCharsets.UTF_8));
    }
}
