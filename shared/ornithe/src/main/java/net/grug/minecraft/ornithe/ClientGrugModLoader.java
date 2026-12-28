package net.grug.minecraft.ornithe;

import net.fabricmc.api.ClientModInitializer;
import net.grug.minecraft.core.GrugMissingClientMod;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugIdShortage;
import net.grug.minecraft.grug.GrugMissingTexture;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugSpriteSharing;
import net.grug.minecraft.grug.GrugSpriteSlots;
import net.grug.minecraft.ornithe.block.GrugBlocks;
import net.grug.minecraft.ornithe.client.GrugModelRenderer;
import net.grug.minecraft.ornithe.client.GrugOverlayHost;
import net.grug.minecraft.ornithe.client.GrugSheets;
import net.grug.minecraft.ornithe.resource.GrugResourcePackProvider;
import net.minecraft.client.Minecraft;
import net.minecraft.crafting.GrugRecipeHelper;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import net.ornithemc.osl.lifecycle.api.client.MinecraftInstance;
import net.ornithemc.osl.resource.loader.api.client.ClientResourceLoaderEvents;
import net.ornithemc.osl.resource.loader.api.resource.manager.ResourceManager;

import java.io.InputStream;
import java.util.Map;

public class ClientGrugModLoader implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        GrugOverlayHost.init(GrugModLoader.overlayFiles, GrugModLoader.overlayMods);

        // Alpha's fabric.mod.json cannot depend on osl-resource-loader, because its
        // dedicated server layer cannot load the module, so Fabric will not say that an Alpha
        // client lacks it. This does (#1113). Beta declares the module, so this catch is dead
        // there.
        try {
            registerResourceLoaderHooks();
        } catch (NoClassDefFoundError e) {
            throw GrugMissingClientMod.fatal("osl-resource-loader", OrnitheAdapter.CLIENT_NAME, e);
        }

        MinecraftClientEvents.READY.register(
                minecraft -> {
                    // A game short of ids or sprites registered none of what did not fit, so the
                    // recipes that give it would each fail, and the player cannot craft before
                    // turning mods off (#510).
                    if (!GrugIdShortage.all().isEmpty()) return;
                    GrugModLoader.LOGGER.info("Parsing JSON recipes...");
                    GrugRecipeHelper.registerAutoDiscoveredRecipes(
                            GrugModLoader.getActiveGrugModsDir());
                });
    }

    /**
     * Registers the two osl-resource-loader hooks: the generated resource pack, and the refresh of
     * the grug sprites after a reload. The module is not in every layer's dependencies, so this is
     * a method of its own, called behind the guard in {@link #onInitializeClient()}.
     */
    private void registerResourceLoaderHooks() {
        ClientResourceLoaderEvents.INIT_RESOURCE_PACK_REPOSITORY.register(
                repo -> {
                    repo.addSource(new GrugResourcePackProvider());
                });

        ClientResourceLoaderEvents.END_RESOURCE_RELOAD.register(
                (manager, ctx) -> {
                    Minecraft mc = MinecraftInstance.get();
                    if (mc != null && mc.textureManager != null) {
                        // Grug owns its sprite sheets, laid out like the game's atlases but
                        // uploaded beside them, so a grug sprite never paints a vanilla block
                        // (#3035). Every sprite is put again on each reload, because a hot reload
                        // of one texture has to reach the sheet it was already built into.
                        GrugSheets.beginReload();

                        // A slot whose texture no mod ships still needs its sheet to exist, so the
                        // face draws a blank tile there rather than sampling whatever the terrain
                        // atlas happens to hold at that index (#3035).
                        for (GrugSpriteSlots.Slot slot : GrugBlocks.BLOCK_SPRITES.values()) {
                            GrugSheets.blocks().reserve(slot.sheet());
                        }
                        for (GrugSpriteSlots.Slot slot : GrugBlocks.BLOCK_SPRITE_PATHS.keySet()) {
                            GrugSheets.blocks().reserve(slot.sheet());
                        }
                        for (GrugSpriteSlots.Slot slot : GrugBlocks.ITEM_SPRITES.values()) {
                            GrugSheets.items().reserve(slot.sheet());
                        }
                        for (GrugSpriteSlots.Slot slot : GrugBlocks.ITEM_SPRITE_PATHS.keySet()) {
                            GrugSheets.items().reserve(slot.sheet());
                        }

                        // Block Textures, from the flat assets/grug/textures/block tree. A block
                        // whose slot is the shared fallback is skipped: the slot was chosen at
                        // registration and already baked into the game's sprite, so a texture a
                        // pack adds under that block's name at reload time has no slot of its own,
                        // and putting it into the fallback would paint every other block with no
                        // texture of its own (#3035). The fallback draws the missing texture
                        // (#3270).
                        GrugSpriteSlots.Slot blockFallback = GrugBlocks.blockFallback();
                        GrugSpriteSlots.Slot blockBlank = GrugBlocks.blockBlank();
                        for (Map.Entry<String, GrugSpriteSlots.Slot> entry :
                                GrugBlocks.BLOCK_SPRITES.entrySet()) {
                            String name = entry.getKey();
                            GrugSpriteSlots.Slot slot = entry.getValue();
                            if (GrugSpriteSharing.isSharedFallback(slot, blockFallback)) {
                                GrugSheets.blocks().put(slot, GrugMissingTexture.image(), null);
                                continue;
                            }
                            // Reserved above, and left empty.
                            if (GrugSpriteSharing.isSharedFallback(slot, blockBlank)) continue;
                            String path = findTexture(manager, "block", name);
                            if (path == null) continue;
                            try (InputStream is = manager.getResource(path);
                                    InputStream mcmeta = findAnimation(manager, path)) {
                                GrugSheets.blocks().put(slot, is, mcmeta);
                            } catch (java.io.IOException e) {
                                throw Grug.fatal("Failed to read the block texture " + name, e);
                            }
                        }

                        // Per-face Block Textures (from model JSON)
                        for (Map.Entry<GrugSpriteSlots.Slot, String> entry :
                                GrugBlocks.BLOCK_SPRITE_PATHS.entrySet()) {
                            GrugSpriteSlots.Slot slot = entry.getKey();
                            String path = entry.getValue();
                            try (InputStream is = manager.getResource(path);
                                    InputStream mcmeta = findAnimation(manager, path)) {
                                if (is != null) {
                                    GrugSheets.blocks().put(slot, is, mcmeta);
                                }
                            } catch (java.io.FileNotFoundException missing) {
                                // The model named this texture, so a mod shipped the reference and
                                // not the file. Leaving the sheet's slot blank draws nothing there,
                                // where writing the game's atlas painted a vanilla block.
                                GrugModTreeDefect.report(
                                        "Block sprite "
                                                + slot
                                                + " has no texture: no mod ships "
                                                + path
                                                + ".");
                            } catch (Exception e) {
                                throw Grug.fatal("Failed to load the block texture " + path, e);
                            }
                        }

                        // Item Textures, from the flat assets/grug/textures/item tree. The same
                        // skip as the blocks, for the same reason: an item whose slot is the
                        // shared fallback would otherwise paint every other icon-less item with a
                        // texture a pack added under its name at reload time (#3035).
                        GrugSpriteSlots.Slot itemFallback = GrugBlocks.itemFallback();
                        for (Map.Entry<String, GrugSpriteSlots.Slot> entry :
                                GrugBlocks.ITEM_SPRITES.entrySet()) {
                            String name = entry.getKey();
                            GrugSpriteSlots.Slot slot = entry.getValue();
                            if (GrugSpriteSharing.isSharedFallback(slot, itemFallback)) continue;
                            String path = findTexture(manager, "item", name);
                            if (path == null) continue;
                            try (InputStream is = manager.getResource(path);
                                    InputStream mcmeta = findAnimation(manager, path)) {
                                GrugSheets.items().put(slot, is, mcmeta);
                            } catch (java.io.IOException e) {
                                throw Grug.fatal("Failed to read the item texture " + name, e);
                            }
                        }

                        // Per-model Item Textures (from model JSON)
                        for (Map.Entry<GrugSpriteSlots.Slot, String> entry :
                                GrugBlocks.ITEM_SPRITE_PATHS.entrySet()) {
                            GrugSpriteSlots.Slot slot = entry.getKey();
                            String path = entry.getValue();
                            String problem =
                                    "Item sprite "
                                            + slot
                                            + " has no texture: no mod ships "
                                            + path
                                            + ".";
                            try (InputStream is = manager.getResource(path);
                                    InputStream mcmeta = findAnimation(manager, path)) {
                                if (is == null) {
                                    GrugModTreeDefect.report(problem);
                                } else {
                                    GrugSheets.items().put(slot, is, mcmeta);
                                }
                            } catch (java.io.FileNotFoundException missing) {
                                GrugModTreeDefect.report(problem);
                            } catch (Exception e) {
                                throw Grug.fatal("Failed to load the item texture " + path, e);
                            }
                        }

                        // Upload every sheet outside any display list, so a chunk list that
                        // already refers to a sheet's texture id draws the new pixels.
                        GrugSheets.upload(mc.textureManager);

                        // The textures draw_model faces bind themselves, outside the atlases.
                        GrugModelRenderer.reload();
                    }
                });
    }

    /** The texture's {@code .png.mcmeta}, or null when the mod ships none beside it. */
    private InputStream findAnimation(ResourceManager manager, String path) {
        try {
            return manager.getResource(path + ".mcmeta");
        } catch (java.io.FileNotFoundException missing) {
            return null;
        } catch (Exception e) {
            throw Grug.fatal("Failed to read " + path + ".mcmeta", e);
        }
    }

    /**
     * The path of the texture a block or item with no model resolves to, or null when it ships
     * none.
     *
     * <p>A grug mod's assets are flat: {@code assets/grug/textures/<type>/<name>.png}, or one of
     * the {@code _top}, {@code _side} and {@code _front} variants beside it. Looking for those is a
     * search, so a name no mod ships is an answer rather than a failure, and nothing is reported: a
     * block whose model gives no per-face textures has this and nothing else to draw with, which is
     * a difference from a game that reads the model itself rather than a broken tree. What is not
     * swallowed is a failure that is not "not there", because a name no mod ships and a resource
     * manager that cannot answer are different things.
     */
    private String findTexture(ResourceManager manager, String type, String name) {
        for (String path : GrugSpriteSharing.ownTexturePaths(type, name)) {
            try {
                InputStream is = manager.getResource(path);
                if (is != null) {
                    is.close();
                    return path;
                }
            } catch (java.io.FileNotFoundException missing) {
                // The next name beside it may be the one this block ships.
            } catch (Exception e) {
                throw Grug.fatal("Failed to read " + path, e);
            }
        }
        return null;
    }
}
