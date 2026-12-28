package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

class GrugScreenHandoffTest {
    private final GrugScreenHandoff<String> screens = new GrugScreenHandoff<String>();
    private final List<String> done = new ArrayList<String>();

    private void client() {
        screens.openOnClient(screen -> done.add("open " + screen));
    }

    private void server() {
        screens.sendOnServer(screen -> done.add("send " + screen));
    }

    @Test
    void aRequestDoesNothingUntilTheClientOpensIt() {
        screens.request("a");
        server();
        assertEquals(Arrays.asList(), done);
    }

    @Test
    void aScreenIsOpenedOnceThenSentOnce() {
        client();
        screens.request("a");
        client();
        client();
        server();
        server();
        assertEquals(Arrays.asList("open a", "send a"), done);
    }

    @Test
    void aNewerRequestReplacesTheOneBeingOpened() {
        screens.request("a");
        screens.openOnClient(screen -> screens.request("b"));
        server();
        client();
        server();
        assertEquals(Arrays.asList("open b", "send b"), done);
    }
}
