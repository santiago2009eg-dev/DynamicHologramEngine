package com.dynamicmc.hologramengine;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Datos de un holograma. Cada linea (texto o item) es una entidad Display independiente. */
public final class Hologram {

    public static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9_-]{1,32}");

    public static final class Line {
        public String text;
        public List<String> colors = new ArrayList<>();

        // --- solo para lineas de item ---
        public ItemStack item;                       // != null => linea de item
        public List<String> anims = new ArrayList<>();
        public float speed = 1f;
        public float amplitude = 1f;
        public float itemScale = 0.6f;
        public ItemDisplay.ItemDisplayTransform mode = ItemDisplay.ItemDisplayTransform.FIXED;

        public Line(String text) {
            this.text = text;
        }

        public boolean isItem() {
            return item != null;
        }
    }

    public final String id;
    public String world = "world";
    public double x, y, z;
    public float yaw;
    public float scale = 1f;
    public float spacing = 0.28f;
    public int distance = 128;
    public String font = "default";
    public TextDisplay.TextAlignment alignment = TextDisplay.TextAlignment.CENTER;
    public List<String> colors = new ArrayList<>();
    public final List<Line> lines = new ArrayList<>();

    /** Entidades vivas (una por linea). Solo se usa desde el hilo principal. */
    final List<Display> entities = new ArrayList<>();

    public Hologram(String id) {
        this.id = id;
    }

    public int chunkX() {
        return ((int) Math.floor(x)) >> 4;
    }

    public int chunkZ() {
        return ((int) Math.floor(z)) >> 4;
    }

    public boolean hasAnimation() {
        for (Line l : lines) if (l.isItem() && !l.anims.isEmpty()) return true;
        return false;
    }

    /**
     * Altura (Y) de cada linea. Una linea de texto ocupa 0.25 bloques; una de item ocupa
     * su escala. La primera linea queda arriba, en la posicion del holograma.
     */
    public double[] lineYs() {
        double[] ys = new double[lines.size()];
        double cursor = y;
        double s = scale;
        for (int i = 0; i < ys.length; i++) {
            Line l = lines.get(i);
            if (l.isItem()) {
                ys[i] = cursor + 0.25 * s - l.itemScale * s / 2.0;
                cursor -= (Math.max(l.itemScale, 0.25) + spacing - 0.25) * s;
            } else {
                ys[i] = cursor;
                cursor -= spacing * s;
            }
        }
        return ys;
    }

    public Location lineLocation(World w, int index, double[] ys) {
        return new Location(w, x, ys[index], z, yaw, 0f);
    }
}
