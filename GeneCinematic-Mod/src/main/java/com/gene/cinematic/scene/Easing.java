package com.gene.cinematic.scene;

/** 插值曲线：linear / ease_in / ease_out / ease_in_out / step。 */
public enum Easing {
    LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, STEP;

    public static Easing of(String s) {
        if (s == null) return LINEAR;
        return switch (s.trim().toLowerCase()) {
            case "ease_in", "in" -> EASE_IN;
            case "ease_out", "out" -> EASE_OUT;
            case "ease_in_out", "in_out", "smooth" -> EASE_IN_OUT;
            case "step" -> STEP;
            default -> LINEAR;
        };
    }

    public double apply(double t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        return switch (this) {
            case LINEAR -> t;
            case EASE_IN -> t * t;
            case EASE_OUT -> 1 - (1 - t) * (1 - t);
            case EASE_IN_OUT -> t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
            case STEP -> 1;
        };
    }
}
