package com.dynamicmc.hologramengine;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;

public final class HologramListener implements Listener {

    private final DynamicHologramEngine plugin;

    public HologramListener(DynamicHologramEngine plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        plugin.manager().onEntitiesLoad(e.getChunk(), e.getEntities());
    }

    @EventHandler
    public void onEntitiesUnload(EntitiesUnloadEvent e) {
        plugin.manager().onEntitiesUnload(e.getChunk());
    }

    @EventHandler
    public void onWorldUnload(WorldUnloadEvent e) {
        plugin.manager().onWorldUnload(e.getWorld());
    }
}
