package net.grug.minecraft.forge125;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.grug.minecraft.gui.GrugGuiBuilder;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * The layout a 1.2.5 server sends with {@code GrugScreenPacket} has to reach the client complete,
 * because both sides build their container from it: a record the packet drops is a slot the client
 * does not have, and the game's window-items packet then writes past the container's end and
 * crashes the client.
 *
 * <p>This loader kept its own copy of the serializer, which listed the grids, results and labels
 * and missed the plain slots and the progress bars a GUI gained later. The steam engine's fuel slot
 * is exactly such a slot, and its dedicated leg crashed when the server sent 37 stacks into a
 * 36-slot client container. The test asserts the records survive a round trip, which the copy
 * cannot do.
 */
class GrugScreenPacketLayoutTest {

    @Test
    void everyLayoutRecordSurvivesTheRoundTrip() throws IOException {
        GrugGuiBuilder layout = new GrugGuiBuilder("buildcraft:gui/steam_engine");
        layout.hasPlayerInventory = true;
        layout.playerInvX = 8;
        layout.playerInvY = 84;
        layout.hotbarX = 8;
        layout.hotbarY = 142;
        layout.slots.add(new GrugGuiBuilder.SlotDef(0, 80, 41));
        layout.progressBars.add(new GrugGuiBuilder.ProgressBarDef("burn", 80, 24, 14, 14, 176, 0));
        layout.texts.add(new GrugGuiBuilder.TextDef("Steam Engine", 8, 6, 0x404040));

        GrugGuiBuilder received = roundTrip(layout);

        assertEquals(layout.hasPlayerInventory, received.hasPlayerInventory);
        assertEquals(layout.playerInvX, received.playerInvX);
        assertEquals(layout.playerInvY, received.playerInvY);
        assertEquals(1, received.slots.size(), "the fuel slot is what the crash was about");
        assertEquals(layout.slots.get(0), received.slots.get(0));
        assertEquals(1, received.progressBars.size(), "the burn bar is the layout's second record");
        assertEquals(layout.progressBars.get(0), received.progressBars.get(0));
        assertEquals(1, received.texts.size());
        assertEquals(layout.texts.get(0), received.texts.get(0));
    }

    /**
     * Writes the packet, reads it back into an empty one, and hands the layout to the client
     * handler, which is how a joining client receives it.
     */
    private static GrugGuiBuilder roundTrip(GrugGuiBuilder layout) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        new GrugScreenPacket(7, 1, 2, 3, layout).writePacketData(new DataOutputStream(bytes));

        GrugScreenPacket read = new GrugScreenPacket();
        read.readPacketData(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));

        GrugGuiBuilder[] received = new GrugGuiBuilder[1];
        GrugScreenPacket.Handler previous = GrugScreenPacket.clientHandler;
        GrugScreenPacket.clientHandler =
                (x, y, z, windowId, sentLayout) -> received[0] = sentLayout;
        try {
            read.processPacket(null);
        } finally {
            GrugScreenPacket.clientHandler = previous;
        }
        return received[0];
    }
}
