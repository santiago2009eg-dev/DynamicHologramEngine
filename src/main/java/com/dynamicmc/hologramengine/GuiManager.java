package com.dynamicmc.hologramengine;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Menu de administracion por inventarios. Los textos se piden por chat. */
public final class GuiManager implements Listener {

    private enum Type { LIST, EDIT, LINES, SCALE, FONT, COLOR, DISTANCE, CONFIRM }

    private static final class Holder implements InventoryHolder {
        final Type type;
        final String id;
        int page;
        Inventory inv;

        Holder(Type type, String id, int page) {
            this.type = type;
            this.id = id;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static final String[] NAMED = {"black", "dark_blue", "dark_green", "dark_aqua", "dark_red",
            "dark_purple", "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple",
            "yellow", "white"};
    private static final Material[] NAMED_MAT = {Material.BLACK_CONCRETE, Material.BLUE_CONCRETE,
            Material.GREEN_CONCRETE, Material.CYAN_CONCRETE, Material.RED_TERRACOTTA, Material.PURPLE_CONCRETE,
            Material.ORANGE_CONCRETE, Material.LIGHT_GRAY_CONCRETE, Material.GRAY_CONCRETE, Material.LAPIS_BLOCK,
            Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.RED_CONCRETE, Material.MAGENTA_CONCRETE,
            Material.YELLOW_CONCRETE, Material.WHITE_CONCRETE};
    private static final String[] GRAD_NAME = {"Fuego", "Oceano", "Atardecer", "Arcoiris", "Menta"};
    private static final String[][] GRAD = {
            {"#FF0000", "#FFFF00"},
            {"#00FFFF", "#0000FF"},
            {"#FF5500", "#FF00AA", "#5500FF"},
            {"#FF0000", "#FFAA00", "#FFFF00", "#00FF00", "#00AAFF", "#AA00FF"},
            {"#55FFAA", "#00AA55"}};
    private static final Material[] GRAD_MAT = {Material.FIRE_CHARGE, Material.HEART_OF_THE_SEA,
            Material.GLOWSTONE_DUST, Material.NETHER_STAR, Material.EMERALD};
    private static final int[] DIST = {32, 64, 128, 256, 512, 1024};
    private static final String[] FONT_NAMES = {"default", "uniform", "alt", "illageralt"};

    private final DynamicHologramEngine plugin;
    private final HologramManager mgr;
    private final Map<UUID, Consumer<String>> pending = new ConcurrentHashMap<>();

    public GuiManager(DynamicHologramEngine plugin) {
        this.plugin = plugin;
        this.mgr = plugin.manager();
    }

    // ------------------------------------------------------------------ utilidades

    private void later(Runnable r) {
        Bukkit.getScheduler().runTask(plugin, r);
    }

    private static String num(double v) {
        return String.format(Locale.US, "%.2f", v);
    }

    private ItemStack item(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(TextUtil.legacy(name).decoration(TextDecoration.ITALIC, false));
        if (lore.length > 0) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(TextUtil.legacy(s).decoration(TextDecoration.ITALIC, false));
            meta.lore(l);
        }
        it.setItemMeta(meta);
        return it;
    }

    private void prompt(Player p, String message, Consumer<String> callback) {
        pending.put(p.getUniqueId(), callback);
        later(p::closeInventory);
        plugin.msg(p, message + " &8(escribe &fcancelar&8 para cancelar)");
    }

    private Hologram live(String id) {
        return id == null ? null : mgr.get(id);
    }

    // ------------------------------------------------------------------ abrir

    public void openList(Player p) {
        open(p, Type.LIST, null, 0);
    }

    public void openEdit(Player p, Hologram h) {
        open(p, Type.EDIT, h.id, 0);
    }

    private void open(Player p, Type t, String id, int page) {
        if (t != Type.LIST && live(id) == null) {
            openList(p);
            return;
        }
        Holder hd = new Holder(t, id, page);
        String title = switch (t) {
            case LIST -> "&8Hologramas";
            case EDIT -> "&8Editar: " + id;
            case LINES -> "&8Lineas: " + id;
            case SCALE -> "&8Tamano: " + id;
            case FONT -> "&8Fuente: " + id;
            case COLOR -> "&8Color: " + id;
            case DISTANCE -> "&8Distancia: " + id;
            case CONFIRM -> "&8Eliminar " + id + "?";
        };
        hd.inv = Bukkit.createInventory(hd, 54, TextUtil.legacy(title));
        render(hd);
        p.openInventory(hd.inv);
    }

    // ------------------------------------------------------------------ dibujar

    private void render(Holder hd) {
        Inventory inv = hd.inv;
        inv.clear();
        Hologram h = live(hd.id);
        if (hd.type == Type.LIST) {
            renderList(hd);
        } else if (h != null) {
            switch (hd.type) {
                case EDIT -> renderEdit(inv, h);
                case LINES -> renderLines(inv, h);
                case SCALE -> renderScale(inv, h);
                case FONT -> renderFont(inv, h);
                case COLOR -> renderColor(inv, h);
                case DISTANCE -> renderDistance(inv, h);
                case CONFIRM -> renderConfirm(inv, h);
                default -> { }
            }
        }
        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) inv.setItem(i, filler);
        }
    }

    private void renderList(Holder hd) {
        Inventory inv = hd.inv;
        List<Hologram> all = new ArrayList<>(mgr.all());
        int pages = Math.max(1, (all.size() + 44) / 45);
        hd.page = Math.max(0, Math.min(hd.page, pages - 1));
        for (int s = 0; s < 45; s++) {
            int idx = hd.page * 45 + s;
            if (idx >= all.size()) break;
            Hologram h = all.get(idx);
            inv.setItem(s, item(Material.NAME_TAG, "&b" + h.id,
                    "&7Mundo: &f" + h.world,
                    "&7Pos: &f" + String.format(Locale.US, "%.1f %.1f %.1f", h.x, h.y, h.z),
                    "&7Lineas: &f" + h.lines.size() + "&7  Tamano: &f" + h.scale,
                    "&7Distancia: &f" + h.distance,
                    "",
                    "&eClic izq: &7editar",
                    "&eClic der: &7teletransportarme"));
        }
        inv.setItem(45, item(Material.ARROW, "&7Pagina anterior"));
        inv.setItem(47, item(Material.PAPER, "&7Pagina &f" + (hd.page + 1) + "&7/&f" + pages));
        inv.setItem(49, item(Material.EMERALD, "&aCrear holograma", "&7Se crea en tu posicion"));
        inv.setItem(53, item(Material.ARROW, "&7Pagina siguiente"));
        inv.setItem(51, item(Material.NETHER_STAR, "&bDynamicHologramEngine", "&7Creado por &fDynamicMC"));
    }

    private void renderEdit(Inventory inv, Hologram h) {
        inv.setItem(4, item(Material.NAME_TAG, "&b" + h.id, "&7Mundo: &f" + h.world,
                "&7Pos: &f" + String.format(Locale.US, "%.1f %.1f %.1f", h.x, h.y, h.z)));
        inv.setItem(10, item(Material.BOOK, "&eLineas", "&7Total: &f" + h.lines.size(), "", "&eClic: &7editar lineas"));
        inv.setItem(11, item(Material.SPYGLASS, "&eTamano", "&7Actual: &f" + h.scale, "", "&eClic: &7cambiar"));
        inv.setItem(12, item(Material.FEATHER, "&eFuente", "&7Actual: &f" + h.font, "", "&eClic: &7cambiar"));
        inv.setItem(13, item(Material.RED_DYE, "&eColor",
                "&7Actual: &f" + (h.colors.isEmpty() ? "ninguno" : String.join(" ", h.colors)), "", "&eClic: &7cambiar"));
        inv.setItem(14, item(Material.ENDER_EYE, "&eDistancia", "&7Actual: &f" + h.distance + " bloques", "", "&eClic: &7cambiar"));
        inv.setItem(15, item(Material.COMPARATOR, "&eAlineacion",
                "&7Actual: &f" + h.alignment.name().toLowerCase(Locale.ROOT), "", "&eClic: &7cambiar"));
        inv.setItem(16, item(Material.HOPPER, "&eEspaciado", "&7Actual: &f" + num(h.spacing), "",
                "&eClic izq: &7-0.02", "&eClic der: &7+0.02"));
        inv.setItem(29, item(Material.ENDER_PEARL, "&aMover a mi posicion"));
        inv.setItem(31, item(Material.COMPASS, "&aTeletransportarme"));
        inv.setItem(33, item(Material.BARRIER, "&cEliminar holograma"));
        inv.setItem(45, item(Material.ARROW, "&7Volver"));
    }

    private void renderLines(Inventory inv, Hologram h) {
        for (int i = 0; i < h.lines.size() && i < 45; i++) {
            Hologram.Line l = h.lines.get(i);
            ItemStack it = l.isItem() ? item(l.item.getType(), "&eLinea " + (i + 1) + " &7(item)")
                    : item(Material.NAME_TAG, "&eLinea " + (i + 1));
            ItemMeta meta = it.getItemMeta();
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text(l.isItem() ? l.item.getType().name().toLowerCase(Locale.ROOT) + " | anim: "
                            + (l.anims.isEmpty() ? "none" : String.join("+", l.anims))
                            : (l.text.isEmpty() ? "(vacia)" : l.text), NamedTextColor.GRAY)
                    .decoration(TextDecoration.ITALIC, false));
            lore.add(Component.empty());
            for (String s : new String[]{l.isItem() ? "&eClic izq: &7cambiar animaciones" : "&eClic izq: &7editar texto", "&eClic der: &7eliminar",
                    "&eShift+izq: &7subir", "&eShift+der: &7bajar"}) {
                lore.add(TextUtil.legacy(s).decoration(TextDecoration.ITALIC, false));
            }
            meta.lore(lore);
            it.setItemMeta(meta);
            inv.setItem(i, it);
        }
        inv.setItem(45, item(Material.ARROW, "&7Volver"));
        inv.setItem(48, item(Material.DIAMOND, "&bAnadir item (el de tu mano)"));
        inv.setItem(49, item(Material.EMERALD, "&aAnadir linea de texto"));
        inv.setItem(50, item(Material.CHEST, "&bAnadir item por nombre"));
    }

    private void renderScale(Inventory inv, Hologram h) {
        inv.setItem(10, item(Material.IRON_NUGGET, "&ePequeno", "&7Escala: &f0.5"));
        inv.setItem(11, item(Material.IRON_INGOT, "&eMediano", "&7Escala: &f1"));
        inv.setItem(12, item(Material.IRON_BLOCK, "&eGrande", "&7Escala: &f2"));
        inv.setItem(13, item(Material.NETHERITE_BLOCK, "&eEnorme", "&7Escala: &f4"));
        inv.setItem(14, item(Material.WRITABLE_BOOK, "&ePersonalizado", "&7Escribe el valor en el chat"));
        inv.setItem(15, item(Material.RED_CONCRETE, "&c-0.25"));
        inv.setItem(16, item(Material.LIME_CONCRETE, "&a+0.25"));
        inv.setItem(22, item(Material.PAPER, "&7Actual: &f" + num(h.scale)));
        inv.setItem(45, item(Material.ARROW, "&7Volver"));
    }

    private void renderFont(Inventory inv, Hologram h) {
        String[] desc = {"Fuente normal de Minecraft", "Fuente uniforme (sin bordes)", "Alfabeto encantamientos",
                "Alfabeto illager"};
        for (int i = 0; i < FONT_NAMES.length; i++) {
            inv.setItem(10 + i, item(Material.FEATHER, "&e" + FONT_NAMES[i], "&7" + desc[i],
                    FONT_NAMES[i].equalsIgnoreCase(h.font) ? "&aSeleccionada" : "&eClic: &7usar"));
        }
        inv.setItem(14, item(Material.WRITABLE_BOOK, "&ePersonalizada", "&7namespace:clave (resource pack)"));
        inv.setItem(22, item(Material.PAPER, "&7Actual: &f" + h.font));
        inv.setItem(45, item(Material.ARROW, "&7Volver"));
    }

    private static int colorSlot(int idx) {
        return idx < 8 ? idx : idx + 1;
    }

    private void renderColor(Inventory inv, Hologram h) {
        for (int i = 0; i < NAMED.length; i++) {
            inv.setItem(colorSlot(i), item(NAMED_MAT[i], "&7Color: &f" + NAMED[i], "&eClic: &7aplicar a todas las lineas"));
        }
        for (int i = 0; i < GRAD_NAME.length; i++) {
            inv.setItem(27 + i, item(GRAD_MAT[i], "&dDegradado: &f" + GRAD_NAME[i],
                    "&7" + String.join(" > ", GRAD[i]), "&eClic: &7aplicar a todas las lineas"));
        }
        inv.setItem(38, item(Material.WRITABLE_BOOK, "&ePersonalizado", "&7Colores separados por espacio",
                "&7Ej: &f#FF0000 #0000FF"));
        inv.setItem(40, item(Material.BARRIER, "&cQuitar color"));
        inv.setItem(22, item(Material.PAPER, "&7Actual: &f" + (h.colors.isEmpty() ? "ninguno" : String.join(" ", h.colors)),
                "&7Tambien puedes usar &f&#RRGGBB&7 y", "&f<gradient:#A:#B>texto</gradient>&7 en cada linea"));
        inv.setItem(45, item(Material.ARROW, "&7Volver"));
    }

    private void renderDistance(Inventory inv, Hologram h) {
        for (int i = 0; i < DIST.length; i++) {
            inv.setItem(10 + i, item(Material.ENDER_EYE, "&e" + DIST[i] + " bloques",
                    DIST[i] > mgr.maxDistance() ? "&cSupera el maximo (" + mgr.maxDistance() + ")" : "&eClic: &7usar"));
        }
        inv.setItem(16, item(Material.WRITABLE_BOOK, "&ePersonalizada", "&7Escribe el valor en el chat"));
        inv.setItem(22, item(Material.PAPER, "&7Actual: &f" + h.distance + " bloques",
                "&7Para ver mas alla de 128 sube", "&fentity-tracking-range.display", "&7en spigot.yml"));
        inv.setItem(45, item(Material.ARROW, "&7Volver"));
    }

    private void renderConfirm(Inventory inv, Hologram h) {
        inv.setItem(13, item(Material.NAME_TAG, "&b" + h.id, "&7Se eliminara para siempre"));
        inv.setItem(11, item(Material.LIME_CONCRETE, "&aSi, eliminar"));
        inv.setItem(15, item(Material.RED_CONCRETE, "&cCancelar"));
    }

    // ------------------------------------------------------------------ clics

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder hd)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (!p.hasPermission("dynamichologramengine.admin")) {
            later(p::closeInventory);
            return;
        }
        int slot = e.getRawSlot();
        if (hd.type == Type.LIST) {
            handleList(p, hd, e, slot);
            return;
        }
        Hologram h = live(hd.id);
        if (h == null) {
            later(() -> openList(p));
            return;
        }
        switch (hd.type) {
            case EDIT -> handleEdit(p, hd, h, e, slot);
            case LINES -> handleLines(p, hd, h, e, slot);
            case SCALE -> handleScale(p, hd, h, slot);
            case FONT -> handleFont(p, hd, h, slot);
            case COLOR -> handleColor(p, hd, h, slot);
            case DISTANCE -> handleDistance(p, hd, h, slot);
            case CONFIRM -> handleConfirm(p, h, slot);
            default -> { }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    private void back(Player p, Hologram h) {
        later(() -> openEdit(p, h));
    }

    private void handleList(Player p, Holder hd, InventoryClickEvent e, int slot) {
        if (slot >= 0 && slot < 45) {
            List<Hologram> all = new ArrayList<>(mgr.all());
            int idx = hd.page * 45 + slot;
            if (idx >= all.size()) return;
            Hologram h = all.get(idx);
            if (e.isRightClick()) {
                Location loc = mgr.standLocation(h);
                if (loc == null) {
                    plugin.msg(p, "&cEl mundo no esta cargado.");
                    return;
                }
                loc.setYaw(p.getLocation().getYaw());
                loc.setPitch(p.getLocation().getPitch());
                later(() -> p.teleport(loc));
            } else {
                later(() -> openEdit(p, h));
            }
        } else if (slot == 45) {
            hd.page--;
            render(hd);
        } else if (slot == 53) {
            hd.page++;
            render(hd);
        } else if (slot == 49) {
            prompt(p, "Escribe el &fID&7 del nuevo holograma (letras, numeros, _ y -).", in -> {
                String id = in.trim();
                if (!Hologram.VALID_ID.matcher(id).matches()) {
                    plugin.msg(p, "&cID invalido.");
                    return;
                }
                if (mgr.get(id) != null) {
                    plugin.msg(p, "&cYa existe ese ID.");
                    return;
                }
                Hologram nh = mgr.create(id, HologramCommand.creationLocation(plugin, p), "&fNuevo holograma");
                plugin.msg(p, "&aHolograma &f" + id + "&a creado.");
                openEdit(p, nh);
            });
        }
    }

    private void handleEdit(Player p, Holder hd, Hologram h, InventoryClickEvent e, int slot) {
        String id = h.id;
        switch (slot) {
            case 10 -> later(() -> open(p, Type.LINES, id, 0));
            case 11 -> later(() -> open(p, Type.SCALE, id, 0));
            case 12 -> later(() -> open(p, Type.FONT, id, 0));
            case 13 -> later(() -> open(p, Type.COLOR, id, 0));
            case 14 -> later(() -> open(p, Type.DISTANCE, id, 0));
            case 15 -> {
                TextDisplay.TextAlignment[] order = {TextDisplay.TextAlignment.LEFT,
                        TextDisplay.TextAlignment.CENTER, TextDisplay.TextAlignment.RIGHT};
                int cur = h.alignment == TextDisplay.TextAlignment.LEFT ? 0
                        : h.alignment == TextDisplay.TextAlignment.CENTER ? 1 : 2;
                h.alignment = order[(cur + 1) % 3];
                mgr.update(h);
                render(hd);
            }
            case 16 -> {
                float d = e.isRightClick() ? 0.02f : -0.02f;
                h.spacing = Math.round(Math.max(0.05f, Math.min(3f, h.spacing + d)) * 100f) / 100f;
                mgr.update(h);
                render(hd);
            }
            case 29 -> {
                Location loc = HologramCommand.creationLocation(plugin, p);
                mgr.move(h, loc, loc.getYaw());
                plugin.msg(p, "&aHolograma movido a tu posicion.");
                render(hd);
            }
            case 31 -> {
                Location loc = mgr.standLocation(h);
                if (loc == null) {
                    plugin.msg(p, "&cEl mundo no esta cargado.");
                    return;
                }
                loc.setYaw(p.getLocation().getYaw());
                loc.setPitch(p.getLocation().getPitch());
                later(() -> p.teleport(loc));
            }
            case 33 -> later(() -> open(p, Type.CONFIRM, id, 0));
            case 45 -> later(() -> openList(p));
            default -> { }
        }
    }

    private void handleLines(Player p, Holder hd, Hologram h, InventoryClickEvent e, int slot) {
        String id = h.id;
        if (slot == 45) {
            back(p, h);
            return;
        }
        if (slot == 48) {
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand.getType().isAir()) {
                plugin.msg(p, "&cSostén un item en la mano.");
                return;
            }
            if (h.lines.size() >= mgr.maxLines()) {
                plugin.msg(p, "&cMaximo de lineas alcanzado.");
                return;
            }
            h.lines.add(mgr.itemLine(hand));
            mgr.update(h);
            render(hd);
            return;
        }
        if (slot == 50) {
            prompt(p, "Escribe el nombre del item (ej: &fdiamond_sword&7).", in -> {
                Hologram cur = live(id);
                if (cur == null) return;
                Material m = Material.matchMaterial(in.trim());
                if (m == null || !m.isItem() || m.isAir()) {
                    plugin.msg(p, "&cItem invalido.");
                } else if (cur.lines.size() >= mgr.maxLines()) {
                    plugin.msg(p, "&cMaximo de lineas alcanzado.");
                } else {
                    cur.lines.add(mgr.itemLine(new ItemStack(m)));
                    mgr.update(cur);
                }
                open(p, Type.LINES, id, 0);
            });
            return;
        }
        if (slot == 49) {
            prompt(p, "Escribe el texto de la nueva linea.", in -> {
                Hologram cur = live(id);
                if (cur == null) return;
                if (cur.lines.size() >= mgr.maxLines()) {
                    plugin.msg(p, "&cMaximo de lineas alcanzado.");
                    return;
                }
                cur.lines.add(new Hologram.Line(in));
                mgr.update(cur);
                open(p, Type.LINES, id, 0);
            });
            return;
        }
        if (slot < 0 || slot >= 45 || slot >= h.lines.size()) return;
        int i = slot;
        if (e.isShiftClick() && e.isLeftClick()) {
            if (i > 0) {
                Collections.swap(h.lines, i, i - 1);
                mgr.update(h);
                render(hd);
            }
        } else if (e.isShiftClick() && e.isRightClick()) {
            if (i < h.lines.size() - 1) {
                Collections.swap(h.lines, i, i + 1);
                mgr.update(h);
                render(hd);
            }
        } else if (e.isRightClick()) {
            if (h.lines.size() <= 1) {
                plugin.msg(p, "&cNo puedes quitar la ultima linea.");
                return;
            }
            h.lines.remove(i);
            mgr.update(h);
            render(hd);
        } else if (h.lines.get(i).isItem()) {
            prompt(p, "Escribe las animaciones separadas por &f+&7 (ej: &fspin+bob&7) o &fnone&7. Validas: " + String.join(", ", Animations.NAMES), in -> {
                Hologram cur = live(id);
                if (cur == null || i >= cur.lines.size() || !cur.lines.get(i).isItem()) return;
                List<String> list = new ArrayList<>();
                if (!in.trim().equalsIgnoreCase("none")) {
                    for (String part : in.trim().split("[+,\\s]+")) {
                        if (!Animations.valid(part)) {
                            plugin.msg(p, "&cAnimacion invalida: &f" + part);
                            open(p, Type.LINES, id, 0);
                            return;
                        }
                        list.add(part.toLowerCase(Locale.ROOT));
                    }
                }
                cur.lines.get(i).anims = list;
                mgr.update(cur);
                open(p, Type.LINES, id, 0);
            });
        } else {
            prompt(p, "Escribe el nuevo texto de la linea &f" + (i + 1) + "&7 (admite &f&&7, &f&#RRGGBB&7 y degradados).", in -> {
                Hologram cur = live(id);
                if (cur == null || i >= cur.lines.size()) return;
                cur.lines.get(i).text = in;
                mgr.update(cur);
                open(p, Type.LINES, id, 0);
            });
        }
    }

    private void applyScale(Hologram h, float v) {
        v = Math.max(0.1f, Math.min(mgr.maxScale(), v));
        h.scale = Math.round(v * 100f) / 100f;
        mgr.update(h);
    }

    private void handleScale(Player p, Holder hd, Hologram h, int slot) {
        float[] presets = {0.5f, 1f, 2f, 4f};
        String id = h.id;
        if (slot >= 10 && slot <= 13) {
            applyScale(h, presets[slot - 10]);
            render(hd);
        } else if (slot == 14) {
            prompt(p, "Escribe el tamano (ej: &f1.5&7).", in -> {
                Hologram cur = live(id);
                if (cur == null) return;
                try {
                    applyScale(cur, Float.parseFloat(in.trim().replace(',', '.')));
                } catch (NumberFormatException ex) {
                    plugin.msg(p, "&cNumero invalido.");
                }
                open(p, Type.SCALE, id, 0);
            });
        } else if (slot == 15) {
            applyScale(h, h.scale - 0.25f);
            render(hd);
        } else if (slot == 16) {
            applyScale(h, h.scale + 0.25f);
            render(hd);
        } else if (slot == 45) {
            back(p, h);
        }
    }

    private void handleFont(Player p, Holder hd, Hologram h, int slot) {
        String id = h.id;
        if (slot >= 10 && slot < 10 + FONT_NAMES.length) {
            h.font = FONT_NAMES[slot - 10];
            mgr.update(h);
            render(hd);
        } else if (slot == 14) {
            prompt(p, "Escribe la fuente (ej: &fminecraft:uniform&7 o &fmipack:titulo&7).", in -> {
                Hologram cur = live(id);
                if (cur == null) return;
                String f = in.trim().toLowerCase(Locale.ROOT);
                if (f.matches("[a-z0-9_.-]+(:[a-z0-9_./-]+)?")) {
                    cur.font = f;
                    mgr.update(cur);
                } else {
                    plugin.msg(p, "&cFuente invalida.");
                }
                open(p, Type.FONT, id, 0);
            });
        } else if (slot == 45) {
            back(p, h);
        }
    }

    private void handleColor(Player p, Holder hd, Hologram h, int slot) {
        String id = h.id;
        int named = slot <= 7 ? slot : (slot >= 9 && slot <= 16 ? slot - 1 : -1);
        if (named >= 0 && named < NAMED.length && slot >= 0) {
            TextColor tc = NamedTextColor.NAMES.value(NAMED[named]);
            if (tc != null) {
                mgr.setColors(h, List.of(tc.asHexString().toUpperCase(Locale.ROOT)));
                render(hd);
            }
        } else if (slot >= 27 && slot < 27 + GRAD.length) {
            mgr.setColors(h, List.of(GRAD[slot - 27]));
            render(hd);
        } else if (slot == 38) {
            prompt(p, "Escribe uno o mas colores separados por espacio (ej: &f#FF0000 #0000FF&7 = degradado).", in -> {
                Hologram cur = live(id);
                if (cur == null) return;
                List<String> cols = new ArrayList<>();
                for (String part : in.trim().split("\\s+")) {
                    TextColor tc = TextUtil.parseColor(part);
                    if (tc == null) {
                        plugin.msg(p, "&cColor invalido: &f" + part);
                        open(p, Type.COLOR, id, 0);
                        return;
                    }
                    cols.add(tc.asHexString().toUpperCase(Locale.ROOT));
                }
                mgr.setColors(cur, cols);
                open(p, Type.COLOR, id, 0);
            });
        } else if (slot == 40) {
            mgr.setColors(h, new ArrayList<>());
            render(hd);
        } else if (slot == 45) {
            back(p, h);
        }
    }

    private void handleDistance(Player p, Holder hd, Hologram h, int slot) {
        String id = h.id;
        if (slot >= 10 && slot < 10 + DIST.length) {
            h.distance = mgr.clampDistance(DIST[slot - 10]);
            mgr.update(h);
            render(hd);
        } else if (slot == 16) {
            prompt(p, "Escribe la distancia en bloques (8 a " + mgr.maxDistance() + ").", in -> {
                Hologram cur = live(id);
                if (cur == null) return;
                try {
                    cur.distance = mgr.clampDistance(Integer.parseInt(in.trim()));
                    mgr.update(cur);
                } catch (NumberFormatException ex) {
                    plugin.msg(p, "&cNumero invalido.");
                }
                open(p, Type.DISTANCE, id, 0);
            });
        } else if (slot == 45) {
            back(p, h);
        }
    }

    private void handleConfirm(Player p, Hologram h, int slot) {
        if (slot == 11) {
            mgr.delete(h);
            plugin.msg(p, "&aHolograma &f" + h.id + "&a eliminado.");
            later(() -> openList(p));
        } else if (slot == 15) {
            back(p, h);
        }
    }

    // ------------------------------------------------------------------ entrada por chat

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        Consumer<String> cb = pending.remove(p.getUniqueId());
        if (cb == null) return;
        e.setCancelled(true);
        String msg = e.getMessage();
        later(() -> {
            if (!p.isOnline()) return;
            if (msg.equalsIgnoreCase("cancelar") || msg.equalsIgnoreCase("cancel")) {
                plugin.msg(p, "&7Cancelado.");
                return;
            }
            if (!p.hasPermission("dynamichologramengine.admin")) return;
            cb.accept(msg);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        pending.remove(e.getPlayer().getUniqueId());
    }
}
