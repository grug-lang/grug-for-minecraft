package net.minecraft.src;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;

/**
 * Throwaway diagnostic for #capture-light: prints, for one capture, the light the world holds and
 * the lightmap the frame was drawn with, so a run can tell a wrong light field from a wrong
 * lightmap or a mesh the frame read before its rebuild.
 */
public final class GrugLightProbe {
    private static Field colorsField;
    private static int captures;

    private GrugLightProbe() {}

    public static void report(Minecraft minecraft, String rect, String pending) {
        try {
            report0(minecraft, rect, pending);
        } catch (RuntimeException e) {
            System.out.println("[GRUG DIAG] cap=" + captures + " probe failed: " + e);
        }
    }

    private static void report0(Minecraft minecraft, String rect, String pending) {
        captures++;
        World world = minecraft.theWorld;
        if (world == null || minecraft.thePlayer == null) {
            System.out.println(
                    "[GRUG DIAG] cap=" + captures + " rect=" + rect + " " + pending + " no world");
            return;
        }
        EntityPlayer player = minecraft.thePlayer;
        int px = MathHelper.floor_double(player.posX);
        int py = MathHelper.floor_double(player.posY);
        int pz = MathHelper.floor_double(player.posZ);
        EntityRenderer renderer = minecraft.entityRenderer;
        StringBuilder b = new StringBuilder("[GRUG DIAG] cap=").append(captures);
        b.append(" rect=").append(rect);
        b.append(' ').append(pending);
        b.append(" t=").append(world.getWorldTime());
        b.append(" day=").append(f(world.func_35464_b(1.0F)));
        b.append(" flick=").append(f(renderer.torchFlickerX));
        b.append(" gamma=").append(f(minecraft.gameSettings.gammaSetting));
        b.append(" type=").append(world.worldProvider.worldType);
        b.append(" feet=").append(px).append(',').append(py).append(',').append(pz);

        // The cells a capture looks at: the air above the torch floor, the stand block, the head,
        // the far floor and the far wall, and the upper room that a stale height map would call
        // open to the sky.
        String[] names = {"floor", "stand", "head", "up6", "far6", "far12", "wall12", "high"};
        int[][] cells = {
            {px, py - 3, pz},
            {px, py - 1, pz},
            {px, py + 1, pz},
            {px, py + 6, pz},
            {px, py - 3, pz + 6},
            {px, py - 3, pz + 12},
            {px, py + 2, pz + 12},
            {px, py + 14, pz}
        };
        for (int i = 0; i < cells.length; i++) {
            int[] c = cells[i];
            b.append(' ').append(names[i]).append('=');
            b.append(world.getSavedLightValue(EnumSkyBlock.Block, c[0], c[1], c[2]));
            b.append('/').append(world.getSavedLightValue(EnumSkyBlock.Sky, c[0], c[1], c[2]));
        }
        b.append(" seesSky=").append(world.canBlockSeeTheSky(px, py + 5, pz) ? 1 : 0);
        b.append('/').append(world.canBlockSeeTheSky(px, py - 3, pz) ? 1 : 0);

        // The room's interior, radius 13, from the torch floor to well above the ceiling.
        int blockMax = 0;
        int skyMax = 0;
        int skyCells = 0;
        int cells_ = 0;
        for (int y = py - 4; y <= py + 20; y++) {
            for (int z = pz - 13; z <= pz + 13; z++) {
                for (int x = px - 13; x <= px + 13; x++) {
                    int block = world.getSavedLightValue(EnumSkyBlock.Block, x, y, z);
                    int sky = world.getSavedLightValue(EnumSkyBlock.Sky, x, y, z);
                    if (block > blockMax) blockMax = block;
                    if (sky > skyMax) skyMax = sky;
                    if (sky > 0) skyCells++;
                    cells_++;
                }
            }
        }
        b.append(" blockMax=").append(blockMax);
        b.append(" skyMax=").append(skyMax);
        b.append(" skyCells=").append(skyCells).append('/').append(cells_);

        int[] colors = colors(renderer);
        if (colors == null || colors.length < 256) {
            b.append(" lightmap=unreadable");
        } else {
            b.append(" lm=");
            // The lightmap is 16 by 16, the sky light down the rows and the block light along each
            // row: index = sky * 16 + block.
            appendColor(b, colors, 0, 0);
            appendColor(b, colors, 0, 4);
            appendColor(b, colors, 0, 8);
            appendColor(b, colors, 0, 12);
            appendColor(b, colors, 0, 15);
            appendColor(b, colors, 15, 0);
        }
        System.out.println(b.toString());
    }

    private static void appendColor(StringBuilder b, int[] colors, int sky, int block) {
        int c = colors[sky * 16 + block];
        b.append(' ').append(sky).append('_').append(block).append('=');
        b.append(String.format("%02x%02x%02x", (c >> 16) & 255, (c >> 8) & 255, c & 255));
    }

    private static int[] colors(EntityRenderer renderer) {
        try {
            if (colorsField == null) {
                Field field = EntityRenderer.class.getDeclaredField("lightmapColors");
                field.setAccessible(true);
                colorsField = field;
            }
            return (int[]) colorsField.get(renderer);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static String f(float value) {
        return String.format("%.2f", value);
    }
}
