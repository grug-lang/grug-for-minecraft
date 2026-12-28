package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.forge1122.block.GrugBlock;
import net.grug.minecraft.forge1122.block.GrugBlocks1122;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugPngImage;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.util.List;

/**
 * Puts the mods tree among the game's resource packs and names each block item's model (#3168). It
 * runs while FML constructs the mods, and FML refreshes the game's resources after that.
 */
@GrugGenerated("registration glue that only runs while a client's FML loads its mods")
public final class GrugClientModels1122 {

    private GrugClientModels1122() {}

    public static void install() {
        installResourcePack();
        MinecraftForge.EVENT_BUS.register(GrugClientModels1122.class);
    }

    @SubscribeEvent
    public static void registerModels(ModelRegistryEvent event) {
        for (Block block : GrugBlocks1122.registered()) {
            ModelLoader.setCustomModelResourceLocation(
                    Item.getItemFromBlock(block),
                    0,
                    new ModelResourceLocation(block.getRegistryName(), "inventory"));
        }
        for (Item item : GrugBlocks1122.registeredItems()) {
            ModelLoader.setCustomModelResourceLocation(
                    item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
        }
    }

    /** A model face that {@code draw_model} draws into a chunk is a sprite of the block atlas. */
    @SubscribeEvent
    public static void stitchModelTextures(TextureStitchEvent.Pre event) {
        File[] mods = GrugCore.getAdapter().getGrugModsDirectory().listFiles();
        if (mods == null) return;
        for (File mod : mods) {
            File[] namespaces = new File(mod, "assets").listFiles();
            if (namespaces == null) continue;
            for (File namespace : namespaces) {
                stitch(
                        event.getMap(),
                        new File(namespace, "textures/block"),
                        namespace.getName() + ":block/");
            }
        }
        // A model that only draw_model reads may name a texture outside textures/block.
        File modsDir = GrugCore.getAdapter().getGrugModsDirectory();
        for (String reference : GrugResourceIndex.modelTextures(modsDir)) {
            ResourceLocation name = new ResourceLocation(reference);
            File file =
                    GrugResourceIndex.findDirectResource(
                            modsDir,
                            "assets/"
                                    + name.getNamespace()
                                    + "/textures/"
                                    + name.getPath()
                                    + ".png");
            if (file != null && stitchable(file, name.getPath().startsWith("block/"))) {
                event.getMap().registerSprite(name);
            }
        }
    }

    /**
     * The atlas of this version holds square textures, and strips of square frames that a {@code
     * .mcmeta} beside them animates. The resource pack stretches a still one to a square, so only a
     * strip of other frames is left out.
     */
    private static void stitch(TextureMap map, File directory, String prefix) {
        File[] files = directory.listFiles();
        if (files == null) return;
        for (File file : files) {
            String name = file.getName();
            if (file.isDirectory()) {
                stitch(map, file, prefix + name + "/");
            } else if (name.endsWith(".png") && stitchable(file, true)) {
                map.registerSprite(
                        new ResourceLocation(prefix + name.substring(0, name.length() - 4)));
            }
        }
    }

    private static boolean stitchable(File file, boolean squared) {
        if (!file.isFile()) return false;
        BufferedImage image = GrugPngImage.decode(file);
        if (image == null) return false;
        return new File(file.getPath() + ".mcmeta").isFile()
                ? image.getHeight() % image.getWidth() == 0
                : squared || image.getWidth() == image.getHeight();
    }

    @SubscribeEvent
    public static void wrapCustomModels(ModelBakeEvent event) {
        for (Block block : GrugBlocks1122.registered()) {
            if (((GrugBlock) block).drawsFlatLighting()) wrapFlatItem(event, block);
            if (!((GrugBlock) block).drawsCustomGeometry()) continue;
            ModelResourceLocation location =
                    new ModelResourceLocation(block.getRegistryName(), "normal");
            IBakedModel original = event.getModelRegistry().getObject(location);
            if (original != null) {
                event.getModelRegistry().putObject(location, new GrugBakedModel1122(original));
            }
        }
    }

    /** A block with flat lighting is unshaded as an item too, the one in a hand included. */
    private static void wrapFlatItem(ModelBakeEvent event, Block block) {
        ModelResourceLocation location =
                new ModelResourceLocation(block.getRegistryName(), "inventory");
        IBakedModel original = event.getModelRegistry().getObject(location);
        if (original == null) return;
        event.getModelRegistry().putObject(location, new GrugFlatItemModel1122(original));
        Item.getItemFromBlock(block)
                .setTileEntityItemStackRenderer(new GrugFlatItemRenderer1122(original));
    }

    /**
     * Adds the mods tree to the packs every resource reload starts from. The list is private, and a
     * pack added to the resource manager alone would be dropped by the next reload.
     */
    @SuppressWarnings("unchecked")
    private static void installResourcePack() {
        // The name this class compiled against, then the one a launched game carries.
        for (String name : new String[] {"defaultResourcePacks", "field_110449_ao"}) {
            try {
                Field field = Minecraft.class.getDeclaredField(name);
                field.setAccessible(true);
                ((List<IResourcePack>) field.get(Minecraft.getMinecraft()))
                        .add(
                                new GrugResourcePack1122(
                                        GrugCore.getAdapter().getGrugModsDirectory()));
                return;
            } catch (NoSuchFieldException e) {
                // The other name.
            } catch (IllegalAccessException e) {
                throw Grug.fatal("could not read the game's default resource packs", e);
            }
        }
        throw Grug.fatal("The game has no list of default resource packs under either name.");
    }
}
