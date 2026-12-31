package net.grug.minecraft.forge1710.client;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.forge1710.block.GrugBlock;
import net.grug.minecraft.forge1710.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge1710.item.GrugItem1710;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.item.Item;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.common.MinecraftForge;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

/**
 * What the 1.7.10 layer does only on a client (#3085): the render id, the renderers and the
 * resource pack that carries the mods tree's textures into the stitched atlases. Split out so
 * {@code GrugModLoader} names no client type and a dedicated server can load it.
 *
 * <p>It runs while FML constructs the mods, after the blocks are registered. FML refreshes the
 * game's resources after that, which is what stitches the registered icons with this pack in place.
 */
@GrugGenerated("registration glue that only runs while a client's FML loads its mods")
public final class GrugClientSetup {

    @GrugGenerated("utility class: never instantiated")
    private GrugClientSetup() {}

    public static void init(Map<String, Long> overlayFiles, Map<String, String> overlayMods) {
        GrugOverlayHost.init(overlayFiles, overlayMods);

        int renderId = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new GrugBoxRenderer(renderId));
        GrugBlock.setGrugRenderId(renderId);

        ClientRegistry.bindTileEntitySpecialRenderer(
                GrugBlockEntity.class, new GrugFrameRenderer());

        GrugItemRenderer itemRenderer = new GrugItemRenderer();
        for (Object entry : Block.blockRegistry) {
            if (entry instanceof GrugBlock && ((GrugBlock) entry).drawsCustomGeometry()) {
                MinecraftForgeClient.registerItemRenderer(
                        Item.getItemFromBlock((Block) entry), itemRenderer);
            }
        }

        GrugItemViewDraw1710 itemViews = new GrugItemViewDraw1710();
        for (Object entry : Item.itemRegistry) {
            if (entry instanceof GrugItem1710) {
                MinecraftForgeClient.registerItemRenderer((Item) entry, itemViews);
            }
        }
        MinecraftForge.EVENT_BUS.register(itemViews);

        installResourcePack();
    }

    /**
     * Adds the mods tree's textures to the packs every resource reload starts from. The list is
     * private, and a pack added to the resource manager alone would be dropped by the next reload.
     */
    @SuppressWarnings("unchecked")
    private static void installResourcePack() {
        // The name this class compiled against, then the one a launched game carries.
        for (String name : new String[] {"defaultResourcePacks", "field_110449_ao"}) {
            try {
                Field field = Minecraft.class.getDeclaredField(name);
                field.setAccessible(true);
                ((List<IResourcePack>) field.get(Minecraft.getMinecraft()))
                        .add(new GrugResourcePack(GrugCore.getAdapter().getGrugModsDirectory()));
                return;
            } catch (NoSuchFieldException e) {
                // The other name.
            } catch (IllegalAccessException e) {
                throw Grug.fatal("Could not read the game's default resource packs: " + e);
            }
        }
        throw Grug.fatal("The game has no list of default resource packs under either name.");
    }
}
