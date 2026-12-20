package com.dynamicmc.hologramengine;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;

/** Movimientos disponibles para items. Se pueden combinar (ej: spin+bob). */
public final class Animations {

    public static final List<String> NAMES = List.of(
            "spin", "spinx", "spinz", "tumble", "bob", "float", "orbit", "orbitv",
            "pulse", "swing", "bounce", "wobble", "wave", "figure8", "shake");

    private static final float TAU = (float) (Math.PI * 2.0);

    private Animations() {
    }

    public static boolean valid(String s) {
        return s != null && NAMES.contains(s.toLowerCase(Locale.ROOT));
    }

    private static float rad(double deg) {
        return (float) Math.toRadians(deg);
    }

    /**
     * Calcula la transformacion en el instante t (segundos).
     *
     * @param rot       rotacion resultante (entrada: identidad)
     * @param tr        traslacion resultante (entrada: cero)
     * @param scaleMul  scaleMul[0] = multiplicador de escala (entrada: 1)
     */
    public static void compute(List<String> anims, float t, float speed, float amp, float hs,
                               Quaternionf rot, Vector3f tr, float[] scaleMul) {
        for (String a : anims) {
            switch (a) {
                case "spin" -> rot.rotateY(rad(t * 180.0 * speed));
                case "spinx" -> rot.rotateX(rad(t * 180.0 * speed));
                case "spinz" -> rot.rotateZ(rad(t * 180.0 * speed));
                case "tumble" -> {
                    rot.rotateY(rad(t * 120.0 * speed));
                    rot.rotateX(rad(t * 90.0 * speed));
                }
                case "bob" -> tr.y += (float) Math.sin(t * TAU * 0.6f * speed) * 0.12f * amp * hs;
                case "float" -> {
                    tr.y += (float) Math.sin(t * TAU * 0.6f * speed) * 0.12f * amp * hs;
                    rot.rotateY(rad(t * 90.0 * speed));
                }
                case "orbit" -> {
                    float r = 0.35f * amp * hs;
                    tr.x += (float) Math.cos(t * TAU * 0.4f * speed) * r;
                    tr.z += (float) Math.sin(t * TAU * 0.4f * speed) * r;
                }
                case "orbitv" -> {
                    float r = 0.35f * amp * hs;
                    tr.x += (float) Math.cos(t * TAU * 0.4f * speed) * r;
                    tr.y += (float) Math.sin(t * TAU * 0.4f * speed) * r;
                }
                case "pulse" -> scaleMul[0] *= 1f + 0.2f * amp * (float) Math.sin(t * TAU * 0.8f * speed);
                case "swing" -> rot.rotateZ(rad(Math.sin(t * TAU * 0.5f * speed) * 25.0 * amp));
                case "bounce" -> tr.y += (float) Math.abs(Math.sin(t * TAU * 0.5f * speed)) * 0.25f * amp * hs;
                case "wobble" -> {
                    rot.rotateX(rad(Math.sin(t * TAU * 0.7f * speed) * 15.0 * amp));
                    rot.rotateZ(rad(Math.cos(t * TAU * 0.7f * speed) * 15.0 * amp));
                }
                case "wave" -> {
                    tr.x += (float) Math.sin(t * TAU * 0.5f * speed) * 0.2f * amp * hs;
                    tr.y += (float) Math.sin(t * TAU * 1.0f * speed) * 0.06f * amp * hs;
                }
                case "figure8" -> {
                    float r = 0.3f * amp * hs;
                    float w = t * TAU * 0.4f * speed;
                    tr.x += (float) Math.sin(w) * r;
                    tr.y += (float) Math.sin(2.0 * w) * r * 0.5f;
                }
                case "shake" -> tr.x += (float) Math.sin(t * TAU * 6f * speed) * 0.02f * amp * hs;
                default -> { }
            }
        }
    }
}
