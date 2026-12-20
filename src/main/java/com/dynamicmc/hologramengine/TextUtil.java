package com.dynamicmc.hologramengine;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Convierte texto con codigos a Component.
 * Soporta: &0-&f, &#RRGGBB, &l &o &n &m &k &r, y degradados
 * <gradient:#FF0000:#0000FF>texto</gradient> (2 o mas colores).
 */
public final class TextUtil {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final String CODES = "0123456789abcdef";
    private static final NamedTextColor[] PALETTE = {
            NamedTextColor.BLACK, NamedTextColor.DARK_BLUE, NamedTextColor.DARK_GREEN, NamedTextColor.DARK_AQUA,
            NamedTextColor.DARK_RED, NamedTextColor.DARK_PURPLE, NamedTextColor.GOLD, NamedTextColor.GRAY,
            NamedTextColor.DARK_GRAY, NamedTextColor.BLUE, NamedTextColor.GREEN, NamedTextColor.AQUA,
            NamedTextColor.RED, NamedTextColor.LIGHT_PURPLE, NamedTextColor.YELLOW, NamedTextColor.WHITE
    };
    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("negro", "black"), Map.entry("azul_oscuro", "dark_blue"),
            Map.entry("verde_oscuro", "dark_green"), Map.entry("turquesa", "dark_aqua"),
            Map.entry("rojo_oscuro", "dark_red"), Map.entry("morado", "dark_purple"),
            Map.entry("dorado", "gold"), Map.entry("naranja", "gold"), Map.entry("gris", "gray"),
            Map.entry("gris_oscuro", "dark_gray"), Map.entry("azul", "blue"), Map.entry("verde", "green"),
            Map.entry("celeste", "aqua"), Map.entry("rojo", "red"), Map.entry("rosa", "light_purple"),
            Map.entry("amarillo", "yellow"), Map.entry("blanco", "white"));

    private TextUtil() {
    }

    private static final class Tok {
        char ch;
        TextColor color;
        boolean bold, italic, under, strike, obf;
        int grad = -1;
    }

    /** Texto con & para mensajes y menus (sin hex ni degradados). */
    public static Component legacy(String s) {
        return LEGACY.deserialize(s);
    }

    /** Quita todos los codigos de color/formato. */
    public static String strip(String s) {
        return s.replaceAll("(?i)[&\u00a7]#[0-9a-f]{6}|[&\u00a7][0-9a-fk-or]|</?gradient[^>]*>", "");
    }

    /** Acepta nombres (ingles/espanol), #RRGGBB, RRGGBB y &#RRGGBB. Devuelve null si no es valido. */
    public static TextColor parseColor(String in) {
        if (in == null) return null;
        String s = in.trim();
        if (s.startsWith("&#")) s = s.substring(1);
        if (s.matches("(?i)#?[0-9a-f]{6}")) {
            if (!s.startsWith("#")) s = "#" + s;
            return TextColor.fromHexString(s.toUpperCase(Locale.ROOT));
        }
        String n = s.toLowerCase(Locale.ROOT).replace('-', '_');
        n = ALIASES.getOrDefault(n, n);
        return NamedTextColor.NAMES.value(n);
    }

    private static boolean isHex(String s, int from, int to) {
        for (int i = from; i < to; i++) {
            if (Character.digit(s.charAt(i), 16) < 0) return false;
        }
        return true;
    }

    /**
     * @param raw   texto con codigos
     * @param base  colores base para el texto sin color propio (1 = color, 2+ = degradado); puede ser vacio
     * @param font  fuente (ej. "minecraft:uniform") o null para la por defecto
     */
    public static Component parse(String raw, List<TextColor> base, String font) {
        List<Tok> toks = new ArrayList<>();
        List<List<TextColor>> grads = new ArrayList<>();
        TextColor color = null;
        boolean bold = false, italic = false, under = false, strike = false, obf = false;
        int grad = -1;
        int n = raw.length();

        for (int p = 0; p < n; p++) {
            char c = raw.charAt(p);

            if ((c == '&' || c == '\u00a7') && p + 1 < n) {
                char nx = Character.toLowerCase(raw.charAt(p + 1));
                if (nx == '#' && p + 8 <= n && isHex(raw, p + 2, p + 8)) {
                    color = TextColor.fromHexString("#" + raw.substring(p + 2, p + 8));
                    p += 7;
                    continue;
                }
                int idx = CODES.indexOf(nx);
                if (idx >= 0) {
                    color = PALETTE[idx];
                    bold = italic = under = strike = obf = false;
                    p++;
                    continue;
                }
                boolean handled = true;
                switch (nx) {
                    case 'l' -> bold = true;
                    case 'o' -> italic = true;
                    case 'n' -> under = true;
                    case 'm' -> strike = true;
                    case 'k' -> obf = true;
                    case 'r' -> {
                        color = null;
                        bold = italic = under = strike = obf = false;
                    }
                    default -> handled = false;
                }
                if (handled) {
                    p++;
                    continue;
                }
            }

            if (c == '<') {
                if (raw.startsWith("<gradient:", p)) {
                    int end = raw.indexOf('>', p);
                    if (end > 0) {
                        List<TextColor> cols = new ArrayList<>();
                        for (String part : raw.substring(p + 10, end).split(":")) {
                            TextColor tc = parseColor(part);
                            if (tc != null) cols.add(tc);
                        }
                        if (!cols.isEmpty()) {
                            grads.add(cols);
                            grad = grads.size() - 1;
                            p = end;
                            continue;
                        }
                    }
                } else if (raw.startsWith("</gradient>", p)) {
                    grad = -1;
                    p += 10;
                    continue;
                }
            }

            Tok t = new Tok();
            t.ch = c;
            t.color = color;
            t.bold = bold;
            t.italic = italic;
            t.under = under;
            t.strike = strike;
            t.obf = obf;
            t.grad = grad;
            toks.add(t);
        }

        // Degradados explicitos
        int[] total = new int[grads.size()];
        int[] seen = new int[grads.size()];
        for (Tok t : toks) if (t.grad >= 0) total[t.grad]++;
        for (Tok t : toks) {
            if (t.grad >= 0) {
                int g = t.grad;
                int k = seen[g]++;
                float f = total[g] <= 1 ? 0f : (float) k / (total[g] - 1);
                t.color = sample(grads.get(g), f);
            }
        }

        // Color base de la linea (para lo que no tiene color propio)
        if (base != null && !base.isEmpty()) {
            int eligible = 0;
            for (Tok t : toks) if (t.color == null && t.grad < 0) eligible++;
            int k = 0;
            for (Tok t : toks) {
                if (t.color == null && t.grad < 0) {
                    if (base.size() == 1) {
                        t.color = base.get(0);
                    } else {
                        float f = eligible <= 1 ? 0f : (float) k / (eligible - 1);
                        t.color = sample(base, f);
                    }
                    k++;
                }
            }
        }

        // Agrupar caracteres con el mismo estilo
        List<Component> parts = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        Tok prev = null;
        for (Tok t : toks) {
            if (prev != null && !sameStyle(prev, t)) {
                parts.add(make(sb.toString(), prev));
                sb.setLength(0);
            }
            sb.append(t.ch);
            prev = t;
        }
        if (prev != null) parts.add(make(sb.toString(), prev));

        Style root = Style.empty();
        if (font != null && !font.isBlank()) {
            try {
                root = Style.style().font(Key.key(font.toLowerCase(Locale.ROOT))).build();
            } catch (Exception ignored) {
                // fuente invalida: se usa la por defecto
            }
        }
        return Component.text("", root).children(parts);
    }

    private static boolean sameStyle(Tok a, Tok b) {
        return Objects.equals(a.color, b.color) && a.bold == b.bold && a.italic == b.italic
                && a.under == b.under && a.strike == b.strike && a.obf == b.obf;
    }

    private static Component make(String text, Tok t) {
        Style style = Style.style()
                .color(t.color)
                .decoration(TextDecoration.BOLD, t.bold)
                .decoration(TextDecoration.ITALIC, t.italic)
                .decoration(TextDecoration.UNDERLINED, t.under)
                .decoration(TextDecoration.STRIKETHROUGH, t.strike)
                .decoration(TextDecoration.OBFUSCATED, t.obf)
                .build();
        return Component.text(text, style);
    }

    private static TextColor sample(List<TextColor> cols, float f) {
        if (cols.size() == 1) return cols.get(0);
        float pos = Math.max(0f, Math.min(1f, f)) * (cols.size() - 1);
        int idx = Math.min((int) pos, cols.size() - 2);
        float t = pos - idx;
        TextColor a = cols.get(idx);
        TextColor b = cols.get(idx + 1);
        int r = Math.round(a.red() + (b.red() - a.red()) * t);
        int g = Math.round(a.green() + (b.green() - a.green()) * t);
        int bl = Math.round(a.blue() + (b.blue() - a.blue()) * t);
        return TextColor.color(r, g, bl);
    }
}
