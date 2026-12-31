package net.grug.minecraft.forge1710;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemEntities;
import net.grug.minecraft.grug.GrugServerRoots;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;
import net.minecraftforge.event.world.ExplosionEvent;

import java.util.ArrayList;
import java.util.Iterator;

/** The server's own events that run a mod's root and item entity exports (#2439). */
@GrugGenerated("event glue: only a game's server posts these")
public final class GrugWorldHooks1710 {
    private GrugWorldHooks1710() {}

    static void install() {
        GrugWorldHooks1710 hooks = new GrugWorldHooks1710();
        FMLCommonHandler.instance().bus().register(hooks);
        MinecraftForge.EVENT_BUS.register(hooks);
        MinecraftForge.TERRAIN_GEN_BUS.register(hooks);
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = MinecraftServer.getServer();
        GrugServerRoots.tick(server);
        for (WorldServer world : server.worldServers) {
            tickItems(world);
        }
    }

    /** Runs the {@code entity_tick} export of every grug item lying in the world (#2625). */
    static void tickItems(World world) {
        for (Object entity : new ArrayList<Object>(world.loadedEntityList)) {
            if (!(entity instanceof EntityItem)) continue;
            EntityItem item = (EntityItem) entity;
            if (!item.isDead && item.getEntityItem() != null) {
                GrugItemEntities.run("entity_tick", world, item, item.getEntityItem());
            }
        }
    }

    /** An item whose {@code entity_exploded} export answers for it takes no blast damage. */
    @SubscribeEvent
    public void onDetonate(ExplosionEvent.Detonate event) {
        if (event.world.isRemote) return;
        for (Iterator<?> entities = event.getAffectedEntities().iterator(); entities.hasNext(); ) {
            Object entity = entities.next();
            if (!(entity instanceof EntityItem)) continue;
            EntityItem item = (EntityItem) entity;
            if (!item.isDead
                    && GrugItemEntities.run(
                            "entity_exploded", event.world, item, item.getEntityItem())) {
                entities.remove();
            }
        }
    }

    @SubscribeEvent
    public void onPopulate(PopulateChunkEvent.Post event) {
        if (!event.world.isRemote) {
            GrugServerRoots.naturalChunkGenerated(event.world, event.chunkX, event.chunkZ);
        }
    }
}
