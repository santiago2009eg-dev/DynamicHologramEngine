package com.dynamicmc.hologramengine;

import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public final class HologramCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of("create", "delete", "list", "setline", "addline", "additem", "setitem", "anim", "itemscale", "itemmode", "about",
            "removeline", "moveline", "move", "scale", "font", "color", "distance", "spacing", "align",
            "rotate", "tp", "info", "gui", "reload", "help");
    private static final List<String> SIZES = List.of("small", "medium", "large", "huge", "0.5", "1", "2", "4");
    private static final List<String> FONTS = List.of("default", "uniform", "alt", "illageralt");
    private static final List<String> DISTS = List.of("32", "64", "128", "256", "512", "1024");
    private static final List<String> ALIGNS = List.of("left", "center", "right");
    private static final List<String> NEEDS_ID = List.of("delete", "additem", "setitem", "anim", "itemscale", "itemmode", "setline", "addline", "removeline", "moveline",
            "move", "scale", "font", "color", "distance", "spacing", "align", "rotate", "tp", "info");

    private final DynamicHologramEngine pl;
    private final HologramManager mgr;

    public HologramCommand(DynamicHologramEngine pl) {
        this.pl = pl;
        this.mgr = pl.manager();
    }

    // ------------------------------------------------------------------ utilidades estaticas

    public static float snapYaw(DynamicHologramEngine pl, float yaw) {
        double snap = pl.getConfig().getDouble("creation.snap-degrees", 45);
        float y = yaw;
        if (snap > 0) y = (float) (Math.round(yaw / snap) * snap);
        y %= 360f;
        if (y > 180f) y -= 360f;
        if (y <= -180f) y += 360f;
        return y;
    }

    /** Posicion para crear/mover: tus coordenadas + offset, mirando hacia ti. */
    public static Location creationLocation(DynamicHologramEngine pl, Player p) {
        Location l = p.getLocation().clone();
        l.setY(l.getY() + pl.getConfig().getDouble("creation.y-offset", 1.8));
        l.setYaw(snapYaw(pl, p.getLocation().getYaw() + 180f));
        l.setPitch(0f);
        return l;
    }

    // ------------------------------------------------------------------ ejecucion

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        boolean admin = s.hasPermission("dynamichologramengine.admin");
        boolean use = admin || s.hasPermission("dynamichologramengine.use");
        if (!use) {
            pl.msg(s, "&cNo tienes permiso.");
            return true;
        }
        String sub = a.length == 0 ? "help" : a[0].toLowerCase(Locale.ROOT);
        boolean readOnly = sub.equals("help") || sub.equals("list") || sub.equals("info")
                || sub.equals("tp") || sub.equals("teleport") || sub.equals("about");
        if (!readOnly && !admin) {
            pl.msg(s, "&cNo tienes permiso (&fdynamichologramengine.admin&c).");
            return true;
        }
        try {
            switch (sub) {
                case "help" -> help(s);
                case "create" -> create(s, a);
                case "delete", "remove" -> delete(s, a);
                case "list" -> list(s, a);
                case "setline" -> setLine(s, a);
                case "addline" -> addLine(s, a);
                case "removeline" -> removeLine(s, a);
                case "moveline" -> moveLine(s, a);
                case "move" -> move(s, a);
                case "scale" -> scale(s, a);
                case "font" -> font(s, a);
                case "color" -> color(s, a);
                case "distance" -> distance(s, a);
                case "spacing" -> spacing(s, a);
                case "align" -> align(s, a);
                case "rotate" -> rotate(s, a);
                case "tp", "teleport" -> tp(s, a);
                case "info" -> info(s, a);
                case "gui", "menu" -> gui(s);
                case "additem" -> addItem(s, a);
                case "setitem" -> setItem(s, a);
                case "anim" -> anim(s, a);
                case "itemscale" -> itemScale(s, a);
                case "itemmode" -> itemMode(s, a);
                case "about" -> about(s);
                case "reload" -> {
                    pl.reloadAll();
                    pl.msg(s, "&aConfiguracion y hologramas recargados.");
                }
                default -> pl.msg(s, "&cSubcomando desconocido. Usa &f/dhe help&c.");
            }
        } catch (NumberFormatException ex) {
            pl.msg(s, "&cNumero invalido.");
        }
        return true;
    }

    private void usage(CommandSender s, String u) {
        pl.msg(s, "&cUso: &f" + u);
    }

    private Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        pl.msg(s, "&cEste comando solo se puede usar dentro del juego.");
        return null;
    }

    private Hologram holo(CommandSender s, String id) {
        Hologram h = mgr.get(id);
        if (h == null) pl.msg(s, "&cNo existe el holograma &f" + id + "&c.");
        return h;
    }

    /** Convierte "n" (1..size) a indice 0-based o devuelve -1 con mensaje de error. */
    private int lineIndex(CommandSender s, Hologram h, String arg) {
        int n = Integer.parseInt(arg);
        if (n < 1 || n > h.lines.size()) {
            pl.msg(s, "&cLa linea debe estar entre 1 y " + h.lines.size() + ".");
            return -1;
        }
        return n - 1;
    }

    private static String join(String[] a, int from) {
        return String.join(" ", Arrays.copyOfRange(a, from, a.length));
    }

    // ------------------------------------------------------------------ subcomandos

    private void help(CommandSender s) {
        String[] l = {
                "&b/dhe create <id> [texto] &7- Crear holograma",
                "&b/dhe delete <id> &7- Eliminar",
                "&b/dhe list [pagina] &7- Listar",
                "&b/dhe setline <id> <linea> <texto> &7- Editar linea",
                "&b/dhe addline <id> <texto> &7- Anadir linea",
                "&b/dhe removeline <id> <linea> &7- Quitar linea",
                "&b/dhe moveline <id> <de> <a> &7- Cambiar orden de lineas",
                "&b/dhe move <id> &7- Mover a tu posicion",
                "&b/dhe scale <id> <small|medium|large|huge|numero> &7- Tamano",
                "&b/dhe font <id> <default|uniform|alt|illageralt|namespace:clave>",
                "&b/dhe color <id> <all|linea> <color...|reset> &7- Color/degradado",
                "&b/dhe distance <id> <32|64|128|256|512|numero> &7- Distancia",
                "&b/dhe spacing <id> <valor> &7- Espacio entre lineas",
                "&b/dhe align <id> <left|center|right> &7- Alineacion",
                "&b/dhe rotate <id> [yaw] &7- Orientacion fija",
                "&b/dhe additem <id> <material|hand> &7- Anadir un item (cualquiera del juego)",
                "&b/dhe setitem <id> <linea> <material|hand> &7- Cambiar el item de una linea",
                "&b/dhe anim <id> <linea> <anim+anim|none> [velocidad] [amplitud] &7- Movimientos",
                "&b/dhe itemscale <id> <linea> <valor> &7| &b/dhe itemmode <id> <linea> <modo>",
                "&b/dhe tp <id> &7| &b/dhe info <id> &7| &b/dhe gui &7| &b/dhe reload &7| &b/dhe about"
        };
        pl.msg(s, "&fComandos de DynamicHologramEngine &8(creado por &bDynamicMC&8):");
        for (String x : l) s.sendMessage(TextUtil.legacy("&8 - " + x));
    }

    private void create(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return;
        if (a.length < 2) {
            usage(s, "/dhe create <id> [texto]");
            return;
        }
        String id = a[1];
        if (!Hologram.VALID_ID.matcher(id).matches()) {
            pl.msg(s, "&cID invalido: usa letras, numeros, _ y - (maximo 32).");
            return;
        }
        if (mgr.get(id) != null) {
            pl.msg(s, "&cYa existe un holograma con ese ID.");
            return;
        }
        if (mgr.size() >= pl.getConfig().getInt("limits.max-holograms", 5000)) {
            pl.msg(s, "&cSe alcanzo el limite de hologramas.");
            return;
        }
        String text = a.length > 2 ? join(a, 2) : "&fNuevo holograma";
        mgr.create(id, creationLocation(pl, p), text);
        pl.msg(s, "&aHolograma &f" + id + "&a creado.");
    }

    private void delete(CommandSender s, String[] a) {
        if (a.length < 2) {
            usage(s, "/dhe delete <id>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        mgr.delete(h);
        pl.msg(s, "&aHolograma &f" + h.id + "&a eliminado.");
    }

    private void list(CommandSender s, String[] a) {
        List<Hologram> all = new ArrayList<>(mgr.all());
        int per = 10;
        int pages = Math.max(1, (all.size() + per - 1) / per);
        int page = a.length > 1 ? Math.max(1, Math.min(pages, Integer.parseInt(a[1]))) : 1;
        pl.msg(s, "&fHologramas (&b" + all.size() + "&f) - pagina &b" + page + "&f/&b" + pages);
        for (int i = (page - 1) * per; i < Math.min(all.size(), page * per); i++) {
            Hologram h = all.get(i);
            s.sendMessage(TextUtil.legacy(String.format(Locale.US,
                    "&8 - &b%s &7%s %.1f %.1f %.1f &8| &7%d lineas",
                    h.id, h.world, h.x, h.y, h.z, h.lines.size())));
        }
    }

    private void setLine(CommandSender s, String[] a) {
        if (a.length < 4) {
            usage(s, "/dhe setline <id> <linea> <texto>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        int i = lineIndex(s, h, a[2]);
        if (i < 0) return;
        Hologram.Line target = h.lines.get(i);
        target.text = join(a, 3);
        target.item = null;
        target.anims.clear();
        mgr.update(h);
        pl.msg(s, "&aLinea &f" + (i + 1) + "&a actualizada.");
    }

    private void addLine(CommandSender s, String[] a) {
        if (a.length < 3) {
            usage(s, "/dhe addline <id> <texto>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        if (h.lines.size() >= mgr.maxLines()) {
            pl.msg(s, "&cMaximo de lineas alcanzado (" + mgr.maxLines() + ").");
            return;
        }
        h.lines.add(new Hologram.Line(join(a, 2)));
        mgr.update(h);
        pl.msg(s, "&aLinea anadida (&f" + h.lines.size() + "&a).");
    }

    private void removeLine(CommandSender s, String[] a) {
        if (a.length < 3) {
            usage(s, "/dhe removeline <id> <linea>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        int i = lineIndex(s, h, a[2]);
        if (i < 0) return;
        if (h.lines.size() <= 1) {
            pl.msg(s, "&cNo puedes quitar la ultima linea. Usa &f/dhe delete&c.");
            return;
        }
        h.lines.remove(i);
        mgr.update(h);
        pl.msg(s, "&aLinea eliminada.");
    }

    private void moveLine(CommandSender s, String[] a) {
        if (a.length < 4) {
            usage(s, "/dhe moveline <id> <de> <a>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        int from = lineIndex(s, h, a[2]);
        if (from < 0) return;
        int to = lineIndex(s, h, a[3]);
        if (to < 0) return;
        Hologram.Line l = h.lines.remove(from);
        h.lines.add(to, l);
        mgr.update(h);
        pl.msg(s, "&aLinea movida de &f" + (from + 1) + "&a a &f" + (to + 1) + "&a.");
    }

    private void move(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return;
        if (a.length < 2) {
            usage(s, "/dhe move <id>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        Location loc = creationLocation(pl, p);
        mgr.move(h, loc, loc.getYaw());
        pl.msg(s, "&aHolograma movido a tu posicion.");
    }

    private void scale(CommandSender s, String[] a) {
        if (a.length < 3) {
            usage(s, "/dhe scale <id> <small|medium|large|huge|numero>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        float v;
        switch (a[2].toLowerCase(Locale.ROOT)) {
            case "small", "pequeno", "pequeño" -> v = 0.5f;
            case "medium", "mediano" -> v = 1f;
            case "large", "grande" -> v = 2f;
            case "huge", "enorme" -> v = 4f;
            default -> v = Float.parseFloat(a[2].replace(',', '.'));
        }
        v = Math.max(0.1f, Math.min(mgr.maxScale(), v));
        h.scale = Math.round(v * 100f) / 100f;
        mgr.update(h);
        pl.msg(s, "&aTamano: &f" + h.scale);
    }

    private void font(CommandSender s, String[] a) {
        if (a.length < 3) {
            usage(s, "/dhe font <id> <default|uniform|alt|illageralt|namespace:clave>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        String f = a[2].toLowerCase(Locale.ROOT);
        if (!f.matches("[a-z0-9_.-]+(:[a-z0-9_./-]+)?")) {
            pl.msg(s, "&cFuente invalida.");
            return;
        }
        h.font = f;
        mgr.update(h);
        pl.msg(s, "&aFuente: &f" + f + "&7 (las fuentes personalizadas requieren resource pack).");
    }

    private void color(CommandSender s, String[] a) {
        if (a.length < 4) {
            usage(s, "/dhe color <id> <all|linea> <color...|reset>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        List<String> cols = new ArrayList<>();
        if (!a[3].equalsIgnoreCase("reset")) {
            for (int i = 3; i < a.length; i++) {
                TextColor tc = TextUtil.parseColor(a[i]);
                if (tc == null) {
                    pl.msg(s, "&cColor invalido: &f" + a[i] + "&c (usa nombre o #RRGGBB).");
                    return;
                }
                cols.add(tc.asHexString().toUpperCase(Locale.ROOT));
            }
        }
        if (a[2].equalsIgnoreCase("all")) {
            mgr.setColors(h, cols);
        } else {
            int i = lineIndex(s, h, a[2]);
            if (i < 0) return;
            h.lines.get(i).colors = new ArrayList<>(cols);
            mgr.update(h);
        }
        pl.msg(s, cols.isEmpty() ? "&aColor quitado." : "&aColor aplicado" + (cols.size() > 1 ? " (degradado)." : "."));
    }

    private void distance(CommandSender s, String[] a) {
        if (a.length < 3) {
            usage(s, "/dhe distance <id> <32|64|128|256|512|numero>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        h.distance = mgr.clampDistance(Integer.parseInt(a[2]));
        mgr.update(h);
        pl.msg(s, "&aDistancia: &f" + h.distance + " bloques.");
        if (h.distance > 128) {
            pl.msg(s, "&7Si no lo ves a esa distancia, sube &fentity-tracking-range.display&7 en spigot.yml "
                    + "y revisa la 'Distancia de entidades' del cliente.");
        }
    }

    private void spacing(CommandSender s, String[] a) {
        if (a.length < 3) {
            usage(s, "/dhe spacing <id> <valor>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        float v = Float.parseFloat(a[2].replace(',', '.'));
        h.spacing = Math.round(Math.max(0.05f, Math.min(3f, v)) * 100f) / 100f;
        mgr.update(h);
        pl.msg(s, "&aEspaciado: &f" + h.spacing);
    }

    private void align(CommandSender s, String[] a) {
        if (a.length < 3 || !ALIGNS.contains(a[2].toLowerCase(Locale.ROOT))) {
            usage(s, "/dhe align <id> <left|center|right>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        h.alignment = HologramManager.parseAlign(a[2]);
        mgr.update(h);
        pl.msg(s, "&aAlineacion: &f" + a[2].toLowerCase(Locale.ROOT));
    }

    private void rotate(CommandSender s, String[] a) {
        if (a.length < 2) {
            usage(s, "/dhe rotate <id> [yaw]");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        float yaw;
        if (a.length > 2) {
            yaw = Float.parseFloat(a[2]);
        } else {
            Player p = player(s);
            if (p == null) return;
            yaw = snapYaw(pl, p.getLocation().getYaw() + 180f);
        }
        h.yaw = yaw;
        mgr.update(h);
        pl.msg(s, "&aOrientacion fija: &f" + yaw + "&a grados.");
    }

    private void tp(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return;
        if (a.length < 2) {
            usage(s, "/dhe tp <id>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        Location loc = mgr.standLocation(h);
        if (loc == null) {
            pl.msg(s, "&cEl mundo &f" + h.world + "&c no esta cargado.");
            return;
        }
        loc.setYaw(p.getLocation().getYaw());
        loc.setPitch(p.getLocation().getPitch());
        p.teleport(loc);
    }

    private void info(CommandSender s, String[] a) {
        if (a.length < 2) {
            usage(s, "/dhe info <id>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        pl.msg(s, "&fHolograma &b" + h.id);
        String[] l = {
                String.format(Locale.US, "Posicion: &f%s %.2f %.2f %.2f &7yaw &f%.1f", h.world, h.x, h.y, h.z, h.yaw),
                "Tamano: &f" + h.scale + " &7Espaciado: &f" + h.spacing + " &7Distancia: &f" + h.distance,
                "Fuente: &f" + h.font + " &7Alineacion: &f" + h.alignment.name().toLowerCase(Locale.ROOT),
                "Color: &f" + (h.colors.isEmpty() ? "ninguno" : String.join(" ", h.colors)),
                "Lineas: &f" + h.lines.size()
        };
        for (String x : l) s.sendMessage(TextUtil.legacy("&8 - &7" + x));
        for (int i = 0; i < h.lines.size(); i++) {
            Hologram.Line ln = h.lines.get(i);
            if (ln.isItem()) {
                s.sendMessage(TextUtil.legacy("&8   " + (i + 1) + ". &bITEM &f" + ln.item.getType().name().toLowerCase(Locale.ROOT)
                        + " &7anim: &f" + (ln.anims.isEmpty() ? "none" : String.join("+", ln.anims))
                        + " &7vel: &f" + ln.speed + " &7amp: &f" + ln.amplitude + " &7escala: &f" + ln.itemScale
                        + " &7modo: &f" + ln.mode.name().toLowerCase(Locale.ROOT)));
            } else {
                s.sendMessage(TextUtil.legacy("&8   " + (i + 1) + ". &r" + TextUtil.strip(ln.text)));
            }
        }
    }

    private ItemStack parseItem(CommandSender s, String arg) {
        if (arg.equalsIgnoreCase("hand") || arg.equalsIgnoreCase("mano")) {
            Player p = player(s);
            if (p == null) return null;
            ItemStack it = p.getInventory().getItemInMainHand();
            if (it.getType().isAir()) {
                pl.msg(s, "&cSostén un item en la mano.");
                return null;
            }
            return it.clone();
        }
        Material m = Material.matchMaterial(arg);
        if (m == null || !m.isItem() || m.isAir()) {
            pl.msg(s, "&cItem invalido: &f" + arg);
            return null;
        }
        return new ItemStack(m);
    }

    private void addItem(CommandSender s, String[] a) {
        if (a.length < 3) {
            usage(s, "/dhe additem <id> <material|hand>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        if (h.lines.size() >= mgr.maxLines()) {
            pl.msg(s, "&cMaximo de lineas alcanzado (" + mgr.maxLines() + ").");
            return;
        }
        ItemStack it = parseItem(s, a[2]);
        if (it == null) return;
        h.lines.add(mgr.itemLine(it));
        mgr.update(h);
        pl.msg(s, "&aItem anadido (linea &f" + h.lines.size() + "&a). Cambia su movimiento con &f/dhe anim&a.");
    }

    private void setItem(CommandSender s, String[] a) {
        if (a.length < 4) {
            usage(s, "/dhe setitem <id> <linea> <material|hand>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        int i = lineIndex(s, h, a[2]);
        if (i < 0) return;
        ItemStack it = parseItem(s, a[3]);
        if (it == null) return;
        Hologram.Line old = h.lines.get(i);
        if (old.isItem()) {
            old.item = it.clone();
            old.item.setAmount(1);
        } else {
            h.lines.set(i, mgr.itemLine(it));
        }
        mgr.update(h);
        pl.msg(s, "&aLinea &f" + (i + 1) + "&a ahora es un item.");
    }

    private Hologram.Line itemLineArg(CommandSender s, Hologram h, String arg) {
        int i = lineIndex(s, h, arg);
        if (i < 0) return null;
        Hologram.Line l = h.lines.get(i);
        if (!l.isItem()) {
            pl.msg(s, "&cLa linea &f" + (i + 1) + "&c no es un item.");
            return null;
        }
        return l;
    }

    private void anim(CommandSender s, String[] a) {
        if (a.length < 4) {
            usage(s, "/dhe anim <id> <linea> <anim+anim|none> [velocidad] [amplitud]");
            pl.msg(s, "&7Animaciones: &f" + String.join(", ", Animations.NAMES));
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        Hologram.Line l = itemLineArg(s, h, a[2]);
        if (l == null) return;
        List<String> list = new ArrayList<>();
        if (!a[3].equalsIgnoreCase("none")) {
            for (String part : a[3].split("[+,]")) {
                String n = part.trim().toLowerCase(Locale.ROOT);
                if (!Animations.valid(n)) {
                    pl.msg(s, "&cAnimacion invalida: &f" + part + "&c. Validas: &f" + String.join(", ", Animations.NAMES));
                    return;
                }
                list.add(n);
            }
        }
        l.anims = list;
        if (a.length > 4) l.speed = Math.max(0.05f, Math.min(20f, Float.parseFloat(a[4].replace(',', '.'))));
        if (a.length > 5) l.amplitude = Math.max(0f, Math.min(20f, Float.parseFloat(a[5].replace(',', '.'))));
        mgr.update(h);
        pl.msg(s, list.isEmpty() ? "&aAnimacion quitada." : "&aAnimacion: &f" + String.join("+", list)
                + "&a (vel &f" + l.speed + "&a, amp &f" + l.amplitude + "&a).");
    }

    private void itemScale(CommandSender s, String[] a) {
        if (a.length < 4) {
            usage(s, "/dhe itemscale <id> <linea> <valor>");
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        Hologram.Line l = itemLineArg(s, h, a[2]);
        if (l == null) return;
        float v = Float.parseFloat(a[3].replace(',', '.'));
        l.itemScale = Math.round(Math.max(0.05f, Math.min(10f, v)) * 100f) / 100f;
        mgr.update(h);
        pl.msg(s, "&aTamano del item: &f" + l.itemScale);
    }

    private void itemMode(CommandSender s, String[] a) {
        if (a.length < 4) {
            usage(s, "/dhe itemmode <id> <linea> <modo>");
            pl.msg(s, "&7Modos: &f" + modeNames().stream().map(x -> x.toLowerCase(Locale.ROOT)).collect(Collectors.joining(", ")));
            return;
        }
        Hologram h = holo(s, a[1]);
        if (h == null) return;
        Hologram.Line l = itemLineArg(s, h, a[2]);
        if (l == null) return;
        try {
            l.mode = ItemDisplay.ItemDisplayTransform.valueOf(a[3].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            pl.msg(s, "&cModo invalido.");
            return;
        }
        mgr.update(h);
        pl.msg(s, "&aModo: &f" + l.mode.name().toLowerCase(Locale.ROOT));
    }

    private static List<String> modeNames() {
        List<String> out = new ArrayList<>();
        for (ItemDisplay.ItemDisplayTransform t : ItemDisplay.ItemDisplayTransform.values()) out.add(t.name());
        return out;
    }

    private void about(CommandSender s) {
        pl.msg(s, "&bDynamicHologramEngine &fv" + pl.getDescription().getVersion() + " &7- Creado por &bDynamicMC");
    }

    private static List<String> itemNames(String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (Material m : Material.values()) {
            if (!m.isItem() || m.isAir() || m.name().startsWith("LEGACY_")) continue;
            String n = m.name().toLowerCase(Locale.ROOT);
            if (n.startsWith(p)) out.add(n);
            if (out.size() >= 60) break;
        }
        if ("hand".startsWith(p)) out.add(0, "hand");
        return out;
    }

    private void gui(CommandSender s) {
        Player p = player(s);
        if (p == null) return;
        if (!s.hasPermission("dynamichologramengine.admin")) {
            pl.msg(s, "&cNo tienes permiso.");
            return;
        }
        pl.gui().openList(p);
    }

    // ------------------------------------------------------------------ tab

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] a) {
        if (!s.hasPermission("dynamichologramengine.use")) return List.of();
        if (a.length == 1) return filter(SUBS, a[0]);
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (a.length == 2 && NEEDS_ID.contains(sub)) {
            return filter(mgr.all().stream().map(h -> h.id).collect(Collectors.toList()), a[1]);
        }
        if (a.length == 3) {
            switch (sub) {
                case "scale": return filter(SIZES, a[2]);
                case "font": return filter(FONTS, a[2]);
                case "distance": return filter(DISTS, a[2]);
                case "align": return filter(ALIGNS, a[2]);
                case "color": return filter(lineChoices(a[1], true), a[2]);
                case "additem": return itemNames(a[2]);
                case "setitem": case "anim": case "itemscale": case "itemmode":
                    return filter(lineChoices(a[1], false), a[2]);
                case "setline": case "removeline": case "moveline": return filter(lineChoices(a[1], false), a[2]);
                default: return List.of();
            }
        }
        if (a.length == 4) {
            switch (sub) {
                case "setitem": return itemNames(a[3]);
                case "anim": return filter(new ArrayList<>(Animations.NAMES), a[3].contains("+")
                        ? a[3].substring(a[3].lastIndexOf('+') + 1) : a[3]);
                case "itemmode": return filter(modeNames().stream().map(x -> x.toLowerCase(Locale.ROOT)).collect(Collectors.toList()), a[3]);
                default: break;
            }
        }
        if (a.length >= 4 && sub.equals("color")) {
            List<String> c = new ArrayList<>(NamedTextColor.NAMES.keys());
            c.add("reset");
            c.add("#FF0000");
            return filter(c, a[a.length - 1]);
        }
        if (a.length == 4 && sub.equals("moveline")) return filter(lineChoices(a[1], false), a[3]);
        return List.of();
    }

    private List<String> lineChoices(String id, boolean withAll) {
        List<String> out = new ArrayList<>();
        if (withAll) out.add("all");
        Hologram h = mgr.get(id);
        if (h != null) for (int i = 1; i <= h.lines.size(); i++) out.add(String.valueOf(i));
        return out;
    }

    private static List<String> filter(List<String> src, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return src.stream().filter(x -> x.toLowerCase(Locale.ROOT).startsWith(p)).collect(Collectors.toList());
    }
}
