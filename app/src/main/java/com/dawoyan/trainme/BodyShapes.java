package com.dawoyan.trainme;

/**
 * Body figure as closed outlines in a 100 x 206 box, x=50 being the middle of the body.
 * Muscles describe the right half and are mirrored when drawn.
 */
final class BodyShapes {
    private BodyShapes() {}
    static final float WIDTH = 100, HEIGHT = 206;

    static final class Muscle {
        final String group; final float[] points;
        Muscle(String group, float... points) { this.group = group; this.points = points; }
    }

    /** Right half of the outline, from the neck down to the crotch. */
    static final float[] HALF_OUTLINE = {
        55, 22, 55.5f, 30, 62, 34, 72, 37, 79, 43, 81, 56, 84, 70, 88, 84, 92, 98, 95, 107, 92, 114, 87, 111,
        84, 101, 79, 90, 75, 78, 71, 64, 69, 74, 67, 87, 69, 98, 72, 112, 72, 128, 69, 144, 70, 156, 69, 170,
        65, 186, 66, 194, 70, 200, 66, 203, 58, 202, 56, 192, 55, 176, 54, 160, 54, 146, 53, 128, 51, 110};

    static final Muscle[] FRONT = {
        new Muscle("shoulders", 67, 37, 74, 39, 79, 46, 79, 56, 74, 53, 69, 46),
        new Muscle("chest", 51, 40, 60, 38, 67, 42, 71, 50, 68, 57, 59, 60, 51, 57),
        new Muscle("arms", 73, 55, 79, 58, 82, 69, 81, 76, 77, 75, 73, 65),
        new Muscle("arms", 78, 78, 84, 78, 88, 89, 91, 100, 88, 101, 82, 90),
        new Muscle("core", 51, 61, 58, 63, 59, 76, 58, 92, 54, 103, 51, 105),
        new Muscle("core", 60, 63, 68, 60, 67, 73, 65, 86, 66, 94, 61, 95, 61, 78),
        new Muscle("legs", 54, 108, 61, 99, 67, 98, 70, 110, 70, 125, 67, 141, 60, 143, 56, 130),
        new Muscle("legs", 57, 151, 63, 149, 68, 153, 68, 164, 64, 180, 60, 181, 57, 166),
    };
    static final Muscle[] BACK = {
        new Muscle("back", 51, 31, 55, 32, 66, 38, 62, 46, 56, 60, 51, 70),
        new Muscle("back", 58, 60, 64, 48, 70, 54, 69, 68, 66, 82, 58, 89, 51, 91, 52, 74),
        new Muscle("shoulders", 68, 38, 74, 39, 79, 46, 79, 56, 74, 53, 68, 48),
        new Muscle("arms", 73, 55, 79, 58, 82, 69, 81, 76, 77, 75, 73, 65),
        new Muscle("arms", 78, 78, 84, 78, 88, 89, 91, 100, 88, 101, 82, 90),
        new Muscle("legs", 51, 95, 60, 92, 67, 95, 70, 106, 66, 115, 57, 117, 51, 113),
        new Muscle("legs", 55, 120, 62, 119, 70, 116, 70, 128, 67, 143, 59, 145, 56, 132),
        new Muscle("legs", 56, 149, 62, 151, 68, 149, 69, 161, 65, 177, 60, 178, 56, 163),
    };

    static float[] mirror(float[] p) {
        float[] out = p.clone();
        for (int i = 0; i < out.length; i += 2) out[i] = WIDTH - out[i];
        return out;
    }
    static float[] outline() {
        int n = HALF_OUTLINE.length;
        float[] out = new float[n * 2];
        System.arraycopy(HALF_OUTLINE, 0, out, 0, n);
        for (int i = 0; i < n; i += 2) { out[n + i] = WIDTH - HALF_OUTLINE[n - 2 - i]; out[n + i + 1] = HALF_OUTLINE[n - 1 - i]; }
        return out;
    }

    /** Group at a point of one figure, allowing a little slack around each muscle; null if none. */
    static String hit(Muscle[] side, float x, float y) {
        float px = x < WIDTH / 2 ? WIDTH - x : x;
        String group = null;
        float best = 7;
        for (Muscle m : side) {
            float d = distance(m.points, px, y);
            if (d < best) { best = d; group = m.group; }
        }
        return group;
    }
    private static float distance(float[] p, float x, float y) {
        boolean inside = false;
        float best = Float.MAX_VALUE;
        for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) {
            float ax = p[j], ay = p[j + 1], bx = p[i], by = p[i + 1];
            if ((ay > y) != (by > y) && x < (bx - ax) * (y - ay) / (by - ay) + ax) inside = !inside;
            float dx = bx - ax, dy = by - ay;
            float t = Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy)));
            best = Math.min(best, (float) Math.hypot(x - ax - t * dx, y - ay - t * dy));
        }
        return inside ? 0 : best;
    }
}
