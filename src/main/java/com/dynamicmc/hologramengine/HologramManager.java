package com.dynamicmc.hologramengine;

import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Gestiona los hologramas: datos, entidades TextDisplay, guardado en YAML.
 * Solo se usa desde el hilo principal (la escritura a disco va en segundo plano).
 */
public final class HologramManager {

    private final DynamicHologramEngine plugin;
    private final NamespacedKey markKey;
    private final Map<String, Hologram> map = new LinkedHashMap<>();
    private final Map<String, Set<Hologram>> chunks = new HashMap<>();
    private final Object fileLock = new Object();
    private boolean dirty;
    private final Set<Hologram> animated = new LinkedHashSet<>();
    private long animTicks;

    public HologramManager(DynamicHologramEngine plugin) {
        this.plugin = plugin;
        this.markKey = new NamespacedKey(plugin, "hologram");
    }

    // ------------------------------------------------------------------ acceso

    private static String key(String id) {
        return id.toLowerCase(Locale.ROOT);
    }

    private static String ck(String world, int cx, int cz) {
        return world + ";" + cx + ";" + cz;
    }

    private static String ck(Hologram h) {
        return ck(h.world, h.chunkX(), h.chunkZ());
    }

    public Hologram get(String id) {
        return id == null ? null : map.get(key(id));
    }

    public Collection<Hologram> all() {
        return Collections.unmodifiableCollection(map.values());
    }

    public int size() {
        return map.size();
    }

    public void markDirty() {
        dirty = true;
    }

    // ------------------------------------------------------------------ limites

    public int maxDistance() {
        return Math.max(8, plugin.getConfig().getInt("limits.max-distance", 1024));
    }

    public float maxScale() {
        return (float) Math.max(0.1, plugin.getConfig().getDouble("limits.max-scale", 20.0));
    }

    public int maxLines() {
        return Math.max(1, plugin.getConfig().getInt("limits.max-lines", 40));
    }

    public int clampDistance(int d) {
        return Math.max(8, Math.min(maxDistance(), d));
    }

    public static TextDisplay.TextAlignment parseAlign(String s) {
        try {
            return TextDisplay.TextAlignment.valueOf(s.toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            return TextDisplay.TextAlignment.CENTER;
        }
    }

    // ------------------------------------------------------------------ operaciones

    public Hologram create(String id, Location loc, String text) {
        FileConfiguration c = plugin.getConfig();
        Hologram h = new Hologram(id);
        h.world = loc.getWorld().getName();
        h.x = loc.getX();
        h.y = loc.getY();
        h.z = loc.getZ();
        h.yaw = loc.getYaw();
        h.scale = (float) c.getDouble("defaults.scale", 1.0);
        h.spacing = (float) c.getDouble("defaults.spacing", 0.28);
        h.distance = clampDistance(c.getInt("defaults.distance", 128));
        h.font = c.getString("defaults.font", "default");
        h.alignment = parseAlign(c.getString("defaults.alignment", "center"));
        h.lines.add(new Hologram.Line(text));
        map.put(key(id), h);
        index(h);
        spawn(h);
        markDirty();
        return h;
    }

    public void delete(Hologram h) {
        animated.remove(h);
        despawn(h);
        unindex(h);
        map.remove(key(h.id));
        markDirty();
    }

    /** Aplica los cambios de h a sus entidades (sin recrearlas) y marca para guardar. */
    public void update(Hologram h) {
        spawn(h);
        markDirty();
    }

    public void move(Hologram h, Location loc, float yaw) {
        unindex(h);
        String newWorld = loc.getWorld().getName();
        if (!h.world.equals(newWorld)) despawn(h);
        h.world = newWorld;
        h.x = loc.getX();
        h.y = loc.getY();
        h.z = loc.getZ();
        h.yaw = yaw;
        index(h);
        if (!loc.getWorld().isChunkLoaded(h.chunkX(), h.chunkZ())) despawn(h);
        else spawn(h);
        markDirty();
    }

    public void setColors(Hologram h, List<String> colors) {
        h.colors = new ArrayList<>(colors);
        for (Hologram.Line l : h.lines) l.colors.clear();
        update(h);
    }

    /** Donde debe ponerse un jugador para ver el holograma de frente. */
    public Location standLocation(Hologram h) {
        World w = Bukkit.getWorld(h.world);
        if (w == null) return null;
        double off = plugin.getConfig().getDouble("creation.y-offset", 1.8);
        return new Location(w, h.x, h.y - off, h.z);
    }

    private void index(Hologram h) {
        chunks.computeIfAbsent(ck(h), k -> new LinkedHashSet<>()).add(h);
    }

    private void unindex(Hologram h) {
        String k = ck(h);
        Set<Hologram> set = chunks.get(k);
        if (set != null) {
            set.remove(h);
            if (set.isEmpty()) chunks.remove(k);
        }
    }

    // ------------------------------------------------------------------ entidades

    public void spawn(Hologram h) {
        World w = Bukkit.getWorld(h.world);
        if (w == null || !w.isChunkLoaded(h.chunkX(), h.chunkZ())) return;
        trackAnim(h);
        int n = h.lines.size();

        while (h.entities.size() > n) {
            Display e = h.entities.remove(h.entities.size() - 1);
            if (e.isValid()) e.remove();
        }

        double[] ys = h.lineYs();
        for (int i = 0; i < n; i++) {
            Hologram.Line line = h.lines.get(i);
            boolean wantItem = line.isItem();
            Display d = i < h.entities.size() ? h.entities.get(i) : null;
            if (d != null && d.isValid() && (d instanceof ItemDisplay) != wantItem) {
                d.remove();
                d = null;
            }
            Location loc = h.lineLocation(w, i, ys);
            if (d == null || !d.isValid()) {
                if (wantItem) {
                    d = w.spawn(loc, ItemDisplay.class, (Consumer<ItemDisplay>) e -> initCommon(e, h));
                } else {
                    d = w.spawn(loc, TextDisplay.class, (Consumer<TextDisplay>) e -> initText(e, h));
                }
                if (i < h.entities.size()) h.entities.set(i, d);
                else h.entities.add(d);
            } else {
                Location cur = d.getLocation();
                if (cur.getWorld() != w || cur.distanceSquared(loc) > 1.0E-6 || cur.getYaw() != loc.getYaw()) {
                    d.teleport(loc);
                }
            }
            if (d instanceof TextDisplay td) applyText(h, td, line);
            else if (d instanceof ItemDisplay idp) applyItem(h, idp, line);
        }
    }

    public void despawn(Hologram h) {
        for (Display e : h.entities) {
            if (e.isValid()) e.remove();
        }
        h.entities.clear();
    }

    private void initCommon(Display e, Hologram h) {
        e.setPersistent(false);
        e.setInvulnerable(true);
        e.setGravity(false);
        e.setBillboard(Display.Billboard.FIXED);
        if (plugin.getConfig().getBoolean("render.fullbright", true)) {
            e.setBrightness(new Display.Brightness(15, 15));
        }
        e.setInterpolationDuration(0);
        e.getPersistentDataContainer().set(markKey, PersistentDataType.STRING, h.id);
    }

    private void initText(TextDisplay e, Hologram h) {
        FileConfiguration c = plugin.getConfig();
        initCommon(e, h);
        e.setLineWidth(10000);
        e.setShadowed(c.getBoolean("render.text-shadow", true));
        e.setSeeThrough(c.getBoolean("render.see-through", false));
        if (c.getBoolean("render.default-background", false)) {
            e.setDefaultBackground(true);
        } else {
            e.setDefaultBackground(false);
            e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        }
    }

    private void applyText(Hologram h, TextDisplay e, Hologram.Line line) {
        String font = "default".equalsIgnoreCase(h.font) ? null : h.font;
        e.text(TextUtil.parse(line.text, colorsFor(h, line), font));
        e.setAlignment(h.alignment);
        e.setViewRange(h.distance / 64f);
        e.setTransformation(new Transformation(
                new Vector3f(), new Quaternionf(),
                new Vector3f(h.scale, h.scale, h.scale), new Quaternionf()));
    }

    private void applyItem(Hologram h, ItemDisplay e, Hologram.Line line) {
        e.setItemStack(line.item);
        e.setItemDisplayTransform(line.mode);
        e.setViewRange(h.distance / 64f);
        float base = line.itemScale * h.scale;
        float box = Math.max(1f, base * 4f);
        e.setDisplayWidth(box);
        e.setDisplayHeight(box);
        if (line.anims.isEmpty()) {
            e.setInterpolationDuration(0);
            e.setTransformation(new Transformation(
                    new Vector3f(), new Quaternionf(), new Vector3f(base, base, base), new Quaternionf()));
        } else {
            animate(h, e, line, animTicks / 20f);
        }
    }

    private int animInterval() {
        return Math.max(1, plugin.getConfig().getInt("animation.interval-ticks", 2));
    }

    private void animate(Hologram h, ItemDisplay e, Hologram.Line line, float t) {
        Quaternionf rot = new Quaternionf();
        Vector3f tr = new Vector3f();
        float[] sm = {1f};
        Animations.compute(line.anims, t, line.speed, line.amplitude, h.scale, rot, tr, sm);
        float base = line.itemScale * h.scale * sm[0];
        e.setInterpolationDelay(0);
        e.setInterpolationDuration(animInterval());
        e.setTransformation(new Transformation(tr, rot, new Vector3f(base, base, base), new Quaternionf()));
    }

    private void trackAnim(Hologram h) {
        if (h.hasAnimation()) animated.add(h);
        else animated.remove(h);
    }

    /** Tarea periodica: mueve los items animados cercanos a algun jugador. */
    public void tickAnimations() {
        if (animated.isEmpty()) return;
        animTicks += animInterval();
        float t = animTicks / 20f;
        for (Hologram h : animated) {
            if (h.entities.isEmpty()) continue;
            World w = Bukkit.getWorld(h.world);
            if (w == null) continue;
            List<Player> players = w.getPlayers();
            if (players.isEmpty() || !playerNear(players, h)) continue;
            for (int i = 0; i < h.lines.size() && i < h.entities.size(); i++) {
                Hologram.Line line = h.lines.get(i);
                if (!line.isItem() || line.anims.isEmpty()) continue;
                Display d = h.entities.get(i);
                if (d instanceof ItemDisplay idp && idp.isValid()) animate(h, idp, line, t);
            }
        }
    }

    private boolean playerNear(List<Player> players, Hologram h) {
        double max = (double) h.distance * h.distance;
        for (Player p : players) {
            Location l = p.getLocation();
            double dx = l.getX() - h.x, dy = l.getY() - h.y, dz = l.getZ() - h.z;
            if (dx * dx + dy * dy + dz * dz <= max) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ lineas de item

    public static ItemDisplay.ItemDisplayTransform parseMode(String s) {
        try {
            return ItemDisplay.ItemDisplayTransform.valueOf(s.toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            return ItemDisplay.ItemDisplayTransform.FIXED;
        }
    }

    /** Crea una linea de item con los valores por defecto de config.yml. */
    public Hologram.Line itemLine(ItemStack stack) {
        FileConfiguration c = plugin.getConfig();
        Hologram.Line l = new Hologram.Line("");
        l.item = stack.clone();
        l.item.setAmount(1);
        l.itemScale = (float) c.getDouble("animation.default-item-scale", 0.6);
        l.speed = (float) c.getDouble("animation.default-speed", 1.0);
        l.mode = parseMode(c.getString("animation.default-mode", "FIXED"));
        String a = c.getString("animation.default-animation", "spin");
        if (a != null && !a.equalsIgnoreCase("none")) {
            for (String part : a.split("\\+")) {
                if (Animations.valid(part.trim())) l.anims.add(part.trim().toLowerCase(Locale.ROOT));
            }
        }
        return l;
    }

    private List<TextColor> colorsFor(Hologram h, Hologram.Line line) {
        List<String> src = line.colors.isEmpty() ? h.colors : line.colors;
        List<TextColor> out = new ArrayList<>();
        for (String s : src) {
            TextColor t = TextUtil.parseColor(s);
            if (t != null) out.add(t);
        }
        return out;
    }

    // ------------------------------------------------------------------ eventos de chunk / mundo

    /** Crea las entidades de todos los hologramas cuyo chunk ya esta cargado. */
    public void spawnLoaded() {
        Set<String> purged = new HashSet<>();
        for (Hologram h : new ArrayList<>(map.values())) {
            World w = Bukkit.getWorld(h.world);
            if (w == null || !w.isChunkLoaded(h.chunkX(), h.chunkZ())) continue;
            if (purged.add(ck(h))) {
                for (Entity e : w.getChunkAt(h.chunkX(), h.chunkZ()).getEntities()) purgeIfOrphan(e);
            }
            h.entities.clear();
            spawn(h);
        }
    }

    private void purgeIfOrphan(Entity e) {
        if (e instanceof Display && e.getPersistentDataContainer().has(markKey, PersistentDataType.STRING)) {
            e.remove();
        }
    }

    public void onEntitiesLoad(Chunk chunk, List<Entity> entities) {
        for (Entity e : entities) purgeIfOrphan(e);
        Set<Hologram> set = chunks.get(ck(chunk.getWorld().getName(), chunk.getX(), chunk.getZ()));
        if (set == null) return;
        List<Hologram> copy = new ArrayList<>(set);
        for (Hologram h : copy) h.entities.clear();
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Hologram h : copy) {
                if (map.get(key(h.id)) == h) spawn(h);
            }
        });
    }

    public void onEntitiesUnload(Chunk chunk) {
        Set<Hologram> set = chunks.get(ck(chunk.getWorld().getName(), chunk.getX(), chunk.getZ()));
        if (set == null) return;
        for (Hologram h : set) h.entities.clear();
    }

    public void onWorldUnload(World world) {
        for (Hologram h : map.values()) {
            if (h.world.equals(world.getName())) despawn(h);
        }
    }

    // ------------------------------------------------------------------ guardado

    public void load() {
        map.clear();
        chunks.clear();
        animated.clear();
        File file = new File(plugin.getDataFolder(), "holograms.yml");
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = y.getConfigurationSection("holograms");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(id);
            if (s == null) continue;
            Hologram h = new Hologram(id);
            h.world = s.getString("world", "world");
            h.x = s.getDouble("x");
            h.y = s.getDouble("y");
            h.z = s.getDouble("z");
            h.yaw = (float) s.getDouble("yaw", 0.0);
            h.scale = (float) s.getDouble("scale", 1.0);
            h.spacing = (float) s.getDouble("spacing", 0.28);
            h.distance = clampDistance(s.getInt("distance", 128));
            h.font = s.getString("font", "default");
            h.alignment = parseAlign(s.getString("alignment", "center"));
            h.colors = new ArrayList<>(s.getStringList("colors"));
            for (Map<?, ?> m : s.getMapList("lines")) {
                Object t = m.get("text");
                Hologram.Line line = new Hologram.Line(t == null ? "" : String.valueOf(t));
                Object c = m.get("colors");
                if (c instanceof List<?> l) {
                    for (Object o : l) line.colors.add(String.valueOf(o));
                }
                if (m.get("item") instanceof ItemStack is) {
                    line.item = is;
                    Object an = m.get("anims");
                    if (an instanceof List<?> al) {
                        for (Object o : al) {
                            if (Animations.valid(String.valueOf(o))) line.anims.add(String.valueOf(o).toLowerCase(Locale.ROOT));
                        }
                    }
                    if (m.get("speed") instanceof Number nn) line.speed = nn.floatValue();
                    if (m.get("amplitude") instanceof Number nn) line.amplitude = nn.floatValue();
                    if (m.get("item-scale") instanceof Number nn) line.itemScale = nn.floatValue();
                    if (m.get("mode") != null) line.mode = parseMode(String.valueOf(m.get("mode")));
                }
                h.lines.add(line);
            }
            if (h.lines.isEmpty()) h.lines.add(new Hologram.Line(""));
            map.put(key(id), h);
            index(h);
            trackAnim(h);
        }
        plugin.getLogger().info("Cargados " + map.size() + " hologramas.");
    }

    public void autosave() {
        if (dirty) save(true);
    }

    public void save(boolean async) {
        YamlConfiguration y = new YamlConfiguration();
        for (Hologram h : map.values()) {
            String p = "holograms." + h.id + ".";
            y.set(p + "world", h.world);
            y.set(p + "x", h.x);
            y.set(p + "y", h.y);
            y.set(p + "z", h.z);
            y.set(p + "yaw", (double) h.yaw);
            y.set(p + "scale", (double) h.scale);
            y.set(p + "spacing", (double) h.spacing);
            y.set(p + "distance", h.distance);
            y.set(p + "font", h.font);
            y.set(p + "alignment", h.alignment.name().toLowerCase(Locale.ROOT));
            y.set(p + "colors", new ArrayList<>(h.colors));
            List<Map<String, Object>> lines = new ArrayList<>();
            for (Hologram.Line l : h.lines) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("text", l.text);
                m.put("colors", new ArrayList<>(l.colors));
                if (l.isItem()) {
                    m.put("item", l.item);
                    m.put("anims", new ArrayList<>(l.anims));
                    m.put("speed", (double) l.speed);
                    m.put("amplitude", (double) l.amplitude);
                    m.put("item-scale", (double) l.itemScale);
                    m.put("mode", l.mode.name());
                }
                lines.add(m);
            }
            y.set(p + "lines", lines);
        }
        String data = y.saveToString();
        dirty = false;
        if (async) Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(data));
        else write(data);
    }

    private void write(String data) {
        synchronized (fileLock) {
            try {
                plugin.getDataFolder().mkdirs();
                Path target = new File(plugin.getDataFolder(), "holograms.yml").toPath();
                Path tmp = target.resolveSibling("holograms.yml.tmp");
                Files.writeString(tmp, data, StandardCharsets.UTF_8);
                try {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ex) {
                plugin.getLogger().severe("No se pudo guardar holograms.yml: " + ex.getMessage());
            }
        }
    }

    public void reload() {
        for (Hologram h : map.values()) despawn(h);
        load();
        spawnLoaded();
    }

    public void shutdown() {
        for (Hologram h : map.values()) despawn(h);
        save(false);
    }
}
