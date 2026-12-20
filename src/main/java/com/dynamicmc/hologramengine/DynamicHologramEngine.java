package com.dynamicmc.hologramengine;

import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class DynamicHologramEngine extends JavaPlugin {

    private HologramManager manager;
    private GuiManager gui;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        manager = new HologramManager(this);
        manager.load();
        gui = new GuiManager(this);

        getServer().getPluginManager().registerEvents(new HologramListener(this), this);
        getServer().getPluginManager().registerEvents(gui, this);

        HologramCommand cmd = new HologramCommand(this);
        PluginCommand pc = getCommand("dhe");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }

        getServer().getScheduler().runTask(this, manager::spawnLoaded);
        long anim = Math.max(1, getConfig().getInt("animation.interval-ticks", 2));
        getServer().getScheduler().runTaskTimer(this, manager::tickAnimations, anim, anim);
        getLogger().info("DynamicHologramEngine v" + getDescription().getVersion() + " - creado por DynamicMC");
        long period = Math.max(5, getConfig().getInt("autosave-seconds", 30)) * 20L;
        getServer().getScheduler().runTaskTimer(this, manager::autosave, period, period);
    }

    @Override
    public void onDisable() {
        if (manager != null) manager.shutdown();
    }

    public HologramManager manager() {
        return manager;
    }

    public GuiManager gui() {
        return gui;
    }

    public void msg(CommandSender s, String text) {
        s.sendMessage(TextUtil.legacy(getConfig().getString("prefix", "&8[&bDynamicHologramEngine&8] &7") + text));
    }

    public void reloadAll() {
        reloadConfig();
        manager.reload();
    }
}
