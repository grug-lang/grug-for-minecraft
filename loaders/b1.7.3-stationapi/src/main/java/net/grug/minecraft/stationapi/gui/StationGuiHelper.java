package net.grug.minecraft.stationapi.gui;

import net.grug.minecraft.gui.GrugGuiBuilder;
import net.modificationstation.stationapi.api.network.packet.MessagePacket;

public class StationGuiHelper {

    public static void writeBuilderToPacket(
            GrugGuiBuilder builder, MessagePacket messagePacket, int syncId, int x, int y, int z) {
        String guiIdStr =
                (messagePacket.strings != null && messagePacket.strings.length > 0)
                        ? messagePacket.strings[0]
                        : "";

        // Add progress bar names, liquid gauge names and then texts to the strings array
        String[] strings =
                new String
                        [2
                                + builder.progressBars.size()
                                + builder.liquidGauges.size() * 2
                                + builder.texts.size()
                                + builder.labels.size()];
        strings[0] = guiIdStr;
        strings[1] = builder.texturePath;
        int stringIndex = 2;
        for (int i = 0; i < builder.progressBars.size(); i++) {
            strings[stringIndex++] = builder.progressBars.get(i).savedNumber();
        }
        for (int i = 0; i < builder.liquidGauges.size(); i++) {
            strings[stringIndex++] = builder.liquidGauges.get(i).savedNumber();
            strings[stringIndex++] = builder.liquidGauges.get(i).savedLiquid();
        }
        for (int i = 0; i < builder.texts.size(); i++) {
            strings[stringIndex++] = builder.texts.get(i).text();
        }
        for (int i = 0; i < builder.labels.size(); i++) {
            strings[stringIndex++] = builder.labels.get(i).text();
        }
        messagePacket.strings = strings;

        // 9 base ints, then one count for each of grids, results, slots, progress bars, liquid
        // gauges, images, texts, rectangles and labels, the panel size, then the entries themselves
        int numInts =
                20
                        + (builder.craftingGrids.size() * 3)
                        + (builder.craftingResults.size() * 2)
                        + (builder.slots.size() * 3)
                        + (builder.progressBars.size() * 6)
                        + (builder.liquidGauges.size() * 3)
                        + (builder.images.size() * 6)
                        + (builder.texts.size() * 3)
                        + (builder.rects.size() * 5)
                        + (builder.labels.size() * 6);
        int[] ints = new int[numInts];

        ints[0] = syncId;
        ints[1] = x;
        ints[2] = y;
        ints[3] = z;
        ints[4] = builder.hasPlayerInventory ? 1 : 0;
        ints[5] = builder.playerInvX;
        ints[6] = builder.playerInvY;
        ints[7] = builder.hotbarX;
        ints[8] = builder.hotbarY;

        int idx = 9;

        ints[idx++] = builder.craftingGrids.size();
        for (GrugGuiBuilder.CraftingGridDef grid : builder.craftingGrids) {
            ints[idx++] = grid.startSlot();
            ints[idx++] = grid.x();
            ints[idx++] = grid.y();
        }

        ints[idx++] = builder.craftingResults.size();
        for (GrugGuiBuilder.CraftingResultDef res : builder.craftingResults) {
            ints[idx++] = res.x();
            ints[idx++] = res.y();
        }

        ints[idx++] = builder.slots.size();
        for (GrugGuiBuilder.SlotDef slot : builder.slots) {
            ints[idx++] = slot.slot();
            ints[idx++] = slot.x();
            ints[idx++] = slot.y();
        }

        ints[idx++] = builder.progressBars.size();
        for (GrugGuiBuilder.ProgressBarDef bar : builder.progressBars) {
            ints[idx++] = bar.x();
            ints[idx++] = bar.y();
            ints[idx++] = bar.width();
            ints[idx++] = bar.height();
            ints[idx++] = bar.u();
            ints[idx++] = bar.v();
        }

        ints[idx++] = builder.liquidGauges.size();
        for (GrugGuiBuilder.LiquidGaugeDef gauge : builder.liquidGauges) {
            ints[idx++] = gauge.x();
            ints[idx++] = gauge.y();
            ints[idx++] = gauge.height();
        }

        ints[idx++] = builder.images.size();
        for (GrugGuiBuilder.ImageDef image : builder.images) {
            ints[idx++] = image.x();
            ints[idx++] = image.y();
            ints[idx++] = image.u();
            ints[idx++] = image.v();
            ints[idx++] = image.width();
            ints[idx++] = image.height();
        }

        ints[idx++] = builder.texts.size();
        for (GrugGuiBuilder.TextDef text : builder.texts) {
            ints[idx++] = text.x();
            ints[idx++] = text.y();
            ints[idx++] = text.color();
        }

        ints[idx++] = builder.width;
        ints[idx++] = builder.height;
        ints[idx++] = builder.rects.size();
        for (GrugGuiBuilder.RectDef rect : builder.rects) {
            ints[idx++] = rect.x();
            ints[idx++] = rect.y();
            ints[idx++] = rect.width();
            ints[idx++] = rect.height();
            ints[idx++] = rect.color();
        }
        ints[idx++] = builder.labels.size();
        for (GrugGuiBuilder.LabelDef label : builder.labels) {
            ints[idx++] = label.x();
            ints[idx++] = label.y();
            ints[idx++] = label.color();
            ints[idx++] = Float.floatToIntBits(label.align());
            ints[idx++] = Float.floatToIntBits(label.scale());
            ints[idx++] = label.maxWidth();
        }

        messagePacket.ints = ints;
    }

    public static GrugGuiBuilder readBuilderFromPacket(MessagePacket message) {
        GrugGuiBuilder builder = new GrugGuiBuilder(message.strings[1]);

        builder.hasPlayerInventory = message.ints[4] == 1;
        builder.playerInvX = message.ints[5];
        builder.playerInvY = message.ints[6];
        builder.hotbarX = message.ints[7];
        builder.hotbarY = message.ints[8];

        int idx = 9;

        int gridCount = message.ints[idx++];
        for (int i = 0; i < gridCount; i++) {
            builder.craftingGrids.add(
                    new GrugGuiBuilder.CraftingGridDef(
                            message.ints[idx++], message.ints[idx++], message.ints[idx++]));
        }

        int resultsCount = message.ints[idx++];
        for (int i = 0; i < resultsCount; i++) {
            builder.craftingResults.add(
                    new GrugGuiBuilder.CraftingResultDef(message.ints[idx++], message.ints[idx++]));
        }

        int slotCount = message.ints[idx++];
        for (int i = 0; i < slotCount; i++) {
            builder.slots.add(
                    new GrugGuiBuilder.SlotDef(
                            message.ints[idx++], message.ints[idx++], message.ints[idx++]));
        }

        int barCount = message.ints[idx++];
        for (int i = 0; i < barCount; i++) {
            builder.progressBars.add(
                    new GrugGuiBuilder.ProgressBarDef(
                            message.strings[2 + i],
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++]));
        }

        int gaugeCount = message.ints[idx++];
        for (int i = 0; i < gaugeCount; i++) {
            builder.liquidGauges.add(
                    new GrugGuiBuilder.LiquidGaugeDef(
                            message.strings[2 + barCount + i * 2],
                            message.strings[3 + barCount + i * 2],
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++]));
        }

        int imageCount = message.ints[idx++];
        for (int i = 0; i < imageCount; i++) {
            builder.images.add(
                    new GrugGuiBuilder.ImageDef(
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++]));
        }

        int textCount = message.ints[idx++];
        for (int i = 0; i < textCount; i++) {
            builder.texts.add(
                    new GrugGuiBuilder.TextDef(
                            message.strings[2 + barCount + gaugeCount * 2 + i],
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++]));
        }

        builder.width = message.ints[idx++];
        builder.height = message.ints[idx++];
        int rectCount = message.ints[idx++];
        for (int i = 0; i < rectCount; i++) {
            builder.rects.add(
                    new GrugGuiBuilder.RectDef(
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++]));
        }

        int labelCount = message.ints[idx++];
        for (int i = 0; i < labelCount; i++) {
            builder.labels.add(
                    new GrugGuiBuilder.LabelDef(
                            message.strings[2 + barCount + gaugeCount * 2 + textCount + i],
                            message.ints[idx++],
                            message.ints[idx++],
                            message.ints[idx++],
                            Float.intBitsToFloat(message.ints[idx++]),
                            Float.intBitsToFloat(message.ints[idx++]),
                            message.ints[idx++]));
        }

        return builder;
    }
}
