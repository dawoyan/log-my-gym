package com.dawoyan.trainme;

import java.util.ArrayList;
import java.util.List;

/**
 * Two-pose stick-figure animations for the catalogue exercises. Plain Java, no Android dependencies:
 * {@link #frame} returns lines and circles in a figure space that the view scales to fit.
 *
 * Angles are in degrees: 0 points down, 90 forward (the figure faces right), 180 up, -90 back.
 * A pose is {rootX, rootY, torso, thighA, shinA, thighB, shinB, upperArmA, forearmA, upperArmB, forearmB,
 * footA, footB, armScale, legScale, torsoScale}; the last five are optional. Limb A is the near one.
 * A foot angle of 999 means "at right angles to the shin". A negative arm scale points the arm
 * towards the viewer's other side, which is how a front view shows arms coming together.
 */
final class ExerciseMotion {
    static final int FLOOR = 0, GEAR = 1, PLATE = 2, FAR = 3, NEAR = 4, CABLE = 5, BENCH = 6, OUTLINE = 7, HOT = 8, HOT_FAR = 9;
    private static final float TORSO = 30, THIGH = 22, SHIN = 22, UPPER = 16, FORE = 15, FOOT = 6, HEAD = 6.4f, NECK = 8.5f;
    private static final float REL = 999;

    /**
     * A line with round ends, a circle (x2 is NaN, size is the radius), or a body segment (tapered):
     * a filled shape whose width goes from size at the first end to size2 at the second.
     */
    static final class Shape {
        final int role; final float x1, y1, x2, y2, size, size2; final boolean fill;
        Shape(int role, float x1, float y1, float x2, float y2, float size, boolean fill) {
            this(role, x1, y1, x2, y2, size, size, fill);
        }
        Shape(int role, float x1, float y1, float x2, float y2, float size, float size2, boolean fill) {
            this.role = role; this.x1 = x1; this.y1 = y1; this.x2 = x2; this.y2 = y2; this.size = size; this.size2 = size2; this.fill = fill;
        }
        boolean circle() { return Float.isNaN(x2); }
        boolean tapered() { return !circle() && fill; }

        /** Corners of the band between the two end circles of a tapered segment: x, y four times. */
        float[] band() {
            float dx = x2 - x1, dy = y2 - y1, len = (float) Math.hypot(dx, dy);
            if (len < 0.01f) len = 0.01f;
            float nx = -dy / len, ny = dx / len, r1 = size / 2, r2 = size2 / 2;
            return new float[]{x1 + nx * r1, y1 + ny * r1, x2 + nx * r2, y2 + ny * r2, x2 - nx * r2, y2 - ny * r2, x1 - nx * r1, y1 - ny * r1};
        }
    }

    private static final int BAR = 1, DUMBBELL = 2, WEIGHT_PLATE = 3, CABLE_TO = 4, LINE = 5, PAD = 6, SLED = 7, BAR_FIXED = 8;
    private static final class Gear {
        final int kind; final float[] v;
        Gear(int kind, float... v) { this.kind = kind; this.v = v; }
    }

    final boolean front;
    /** Which body parts the exercise works; drawn in the highlight colour. */
    private boolean thighs, calves, glutes, abs, trunk, shoulders, upperArms;
    final char root;            // 'h' hip, 'f' near ankle, 'w' near hand
    final float floor, rotate;  // floor height (NaN: none); front views can be turned to show lying down
    private final float[] a, b;
    private final Gear[] gear;
    private float[] bounds;

    private ExerciseMotion(boolean front, char root, float floor, float rotate, float[] a, float[] b, Gear... gear) {
        this.front = front; this.root = root; this.floor = floor; this.rotate = rotate;
        this.a = full(a); this.b = full(b); this.gear = gear;
    }

    private static float[] full(float[] p) {
        float[] f = new float[16];
        System.arraycopy(p, 0, f, 0, p.length);
        if (p.length < 12) f[11] = 90;
        if (p.length < 13) f[12] = f[11];
        if (p.length < 14) f[13] = 1;
        if (p.length < 15) f[14] = 1;
        if (p.length < 16) f[15] = 1;
        return f;
    }

    // ---- Catalogue ----------------------------------------------------------------------------

    private static float[] p(float... v) { return v; }
    private static ExerciseMotion side(char root, float[] a, float[] b, Gear... g) { return new ExerciseMotion(false, root, 92, 0, a, b, g); }
    private static ExerciseMotion hanging(float[] a, float[] b, Gear... g) { return new ExerciseMotion(false, 'w', Float.NaN, 0, a, b, g); }
    private static ExerciseMotion front(float floor, float[] a, float[] b, Gear... g) { return new ExerciseMotion(true, 'h', floor, 0, a, b, g); }
    private static Gear line(float x1, float y1, float x2, float y2) { return new Gear(LINE, x1, y1, x2, y2, 3.5f); }
    private static Gear line(float x1, float y1, float x2, float y2, float w) { return new Gear(LINE, x1, y1, x2, y2, w); }
    private static Gear cable(float... anchors) { return new Gear(CABLE_TO, anchors); }
    private static final Gear BARBELL = new Gear(BAR), DUMBBELLS = new Gear(DUMBBELL);
    private static final Gear[] FLAT_BENCH = {line(22, 79.5f, 84, 79.5f, 4), line(30, 80, 30, 92), line(76, 80, 76, 92)};

    private static Gear[] with(Gear[] base, Gear... more) {
        Gear[] all = new Gear[base.length + more.length];
        System.arraycopy(base, 0, all, 0, base.length);
        System.arraycopy(more, 0, all, base.length, more.length);
        return all;
    }

    /** The animation for an exercise, by its English or Russian name, or null for one outside the catalogue. */
    static ExerciseMotion of(String name) {
        ExerciseCatalog.Exercise e = ExerciseCatalog.find(name);
        if (e == null) return null;
        ExerciseMotion m = build(e.en);
        if (m != null) m.works(e.muscles);
        return m;
    }

    private void works(String muscles) {
        thighs = muscles.contains("Quadriceps") || muscles.contains("Hamstrings");
        calves = muscles.contains("Calves");
        glutes = muscles.contains("Glutes");
        abs = muscles.contains("Abdominals");
        trunk = muscles.contains("Chest") || muscles.contains("Back");
        shoulders = muscles.contains("Shoulders");
        upperArms = muscles.contains("Biceps") || muscles.contains("Triceps");
    }

    private static ExerciseMotion build(String en) {
        switch (en) {
            // Legs
            case "Squats": return side('f', p(50, 92, 180, 0, 0, 0, 0, -40, 160, -40, 160),
                p(50, 92, 145, 80, -25, 80, -25, -75, 125, -75, 125), BARBELL);
            case "Leg press": return side('h', p(38, 72, 215, 160, 70, 160, 70, 0, 60, 0, 60, REL, REL),
                p(38, 72, 215, 115, 115, 115, 115, 0, 60, 0, 60, REL, REL),
                new Gear(SLED), line(36, 76, 17, 49), line(36, 76, 54, 74), line(42, 76, 42, 92));
            case "Romanian deadlift": return side('f', p(55, 92, 180, 0, 0, 0, 0, 0, 0, 0, 0),
                p(55, 92, 108, 45, -10, 45, -10, -18, -18, -18, -18), BARBELL);
            case "Lunges": return side('f', p(62, 92, 180, 25, -10, -20, -30, 0, 0, 0, 0, 90, 55),
                p(62, 92, 180, 90, 0, -10, -75, 0, 0, 0, 0, 90, 15), DUMBBELLS);
            case "Leg extension": return side('h', p(45, 66, 175, 90, 0, 90, 0, 0, 40, 0, 40, REL, REL),
                p(45, 66, 175, 90, 90, 90, 90, 0, 40, 0, 40, REL, REL),
                line(38, 70, 66, 70), line(39, 70, 35, 38), line(52, 70, 52, 92), new Gear(PAD, 67, 66));
            case "Leg curl": return side('h', p(48, 62, 90, -90, -90, -90, -90, 0, 30, 0, 30, REL, REL),
                p(48, 62, 90, -90, -200, -90, -200, 0, 30, 0, 30, REL, REL),
                line(20, 66.5f, 86, 66.5f, 4), line(28, 67, 28, 92), line(78, 67, 78, 92), new Gear(PAD, 26, 62));
            case "Hip thrust": return side('f', p(70, 92, -113, 135, 0, 135, 0, 47, 87, 47, 87),
                p(70, 92, -90, 90, 0, 90, 0, 70, 110, 70, 110), BARBELL, line(2, 74.5f, 26, 74.5f, 4), line(12, 75, 12, 92));
            case "Calf raise": return side('h', p(50, 48, 180, 0, 0, 0, 0, 0, 0, 0, 0, 90, 90),
                p(50, 43, 180, 0, 0, 0, 0, 0, 0, 0, 0, 45, 45), DUMBBELLS);
            // Chest
            case "Bench press": return side('h', p(40, 75, 90, -107, -5, -107, -5, 180, 180, 180, 180),
                p(40, 75, 90, -107, -5, -107, -5, -15, 175, -15, 175), with(FLAT_BENCH, BARBELL));
            case "Incline dumbbell press": return side('h', p(45, 72, 225, 80, 0, 80, 0, -30, 140, -30, 140),
                p(45, 72, 225, 80, 0, 80, 0, 145, 145, 145, 145),
                DUMBBELLS, line(48, 75.5f, 26, 53, 4), line(46, 76, 64, 76, 4), line(52, 76, 52, 92));
            case "Chest fly": {
                // Seen from above, lying on a bench: arms open wide, then meet over the chest.
                ExerciseMotion m = new ExerciseMotion(true, 'h', Float.NaN, -90,
                    p(50, 55, 180, 3, 0, 3, 0, 90, 100, 90, 100, 90, 90, 1),
                    p(50, 55, 180, 3, 0, 3, 0, 90, 100, 90, 100, 90, 90, -0.24f),
                    line(50, 10, 50, 66, 18), DUMBBELLS);
                return m;
            }
            case "Cable crossover": return front(92, p(50, 48, 180, 3, 0, 3, 0, 115, 120, 115, 120),
                p(50, 48, 180, 3, 0, 3, 0, 150, 150, 150, 150, 90, 90, -0.5f),
                cable(4, 2, 96, 2), line(4, 2, 4, 92, 2.5f), line(96, 2, 96, 92, 2.5f));
            case "Push-ups": return side('w', p(72, 92, 114, -66, -66, -66, -66, 0, 0, 0, 0, 20, 20),
                p(72, 92, 94, -86, -86, -86, -86, -122, 20, -122, 20, 20, 20));
            // Back
            case "Deadlift": return side('f', p(50, 92, 115, 70, -25, 70, -25, 0, 0, 0, 0),
                p(50, 92, 180, 0, 0, 0, 0, 0, 0, 0, 0), BARBELL);
            case "Pull-ups": return hanging(p(55, 12, 180, 30, -40, 30, -40, 180, 180, 180, 180),
                p(55, 12, 175, 60, -20, 60, -20, 40, 170, 40, 170), new Gear(BAR_FIXED, 55, 12));
            case "Lat pulldown": return side('h', p(50, 70, 190, 90, 0, 90, 0, 175, 180, 175, 180),
                p(50, 70, 195, 90, 0, 90, 0, -20, 155, -20, 155),
                cable(52, -12), line(40, 74, 66, 74, 4), line(54, 74, 54, 92), line(66, 60, 74, 60));
            case "Barbell row": return side('f', p(50, 92, 110, 25, -10, 25, -10, 0, 0, 0, 0),
                p(50, 92, 110, 25, -10, 25, -10, -85, 10, -85, 10), BARBELL);
            case "Seated cable row": return side('h', p(35, 80, 160, 85, 95, 85, 95, 90, 90, 90, 90, REL, REL),
                p(35, 80, 185, 85, 95, 85, 95, -40, 90, -40, 90, REL, REL),
                cable(97, 62), line(22, 84, 48, 84, 4), line(35, 84, 35, 92), line(84, 70, 84, 92), line(97, 58, 97, 92, 2.5f));
            // Shoulders
            case "Overhead press": return side('f', p(50, 92, 180, 0, 0, 0, 0, 25, 175, 25, 175),
                p(50, 92, 180, 0, 0, 0, 0, 180, 180, 180, 180), BARBELL);
            case "Lateral raise": return front(92, p(50, 48, 180, 3, 0, 3, 0, 8, 10, 8, 10),
                p(50, 48, 180, 3, 0, 3, 0, 88, 95, 88, 95), DUMBBELLS);
            case "Front raise": return side('f', p(50, 92, 180, 0, 0, 0, 0, 5, 5, 5, 5),
                p(50, 92, 180, 0, 0, 0, 0, 92, 92, 92, 92), DUMBBELLS);
            case "Rear delt fly": return front(92, p(50, 48, 180, 3, 0, 3, 0, 0, 0, 0, 0, 90, 90, 1, 1, 0.55f),
                p(50, 48, 180, 3, 0, 3, 0, 88, 92, 88, 92, 90, 90, 1, 1, 0.55f), DUMBBELLS);
            case "Face pull": return side('f', p(45, 92, 180, 0, 0, 0, 0, 95, 92, 95, 92),
                p(45, 92, 183, 0, 0, 0, 0, 100, 140, 100, 140, 90, 90, 0.35f), cable(94, 16), line(94, 4, 94, 92, 2.5f));
            // Arms
            case "Barbell curl": return side('f', p(50, 92, 180, 0, 0, 0, 0, 3, 3, 3, 3),
                p(50, 92, 180, 0, 0, 0, 0, 3, 160, 3, 160), BARBELL);
            case "Hammer curl": return side('f', p(50, 92, 180, 0, 0, 0, 0, 3, 3, 3, 3),
                p(50, 92, 180, 0, 0, 0, 0, 3, 160, 3, 160), DUMBBELLS);
            case "Preacher curl": return side('h', p(40, 68, 160, 90, 0, 90, 0, 40, 40, 40, 40),
                p(40, 68, 160, 90, 0, 90, 0, 40, 165, 40, 165), BARBELL,
                line(49.5f, 45.5f, 60, 58, 4.5f), line(56, 56, 56, 92), line(30, 71.5f, 50, 71.5f, 4), line(36, 72, 36, 92));
            case "Triceps pushdown": return side('f', p(45, 92, 170, 0, 0, 0, 0, 5, 110, 5, 110),
                p(45, 92, 170, 0, 0, 0, 0, 5, 5, 5, 5), cable(66, 0), line(72, 0, 72, 92, 2.5f));
            case "Skull crusher": return side('h', p(40, 75, 90, -107, -5, -107, -5, 160, 160, 160, 160),
                p(40, 75, 90, -107, -5, -107, -5, 160, 60, 160, 60), with(FLAT_BENCH, BARBELL));
            case "Triceps dips": return side('w', p(50, 45, 180, 10, -60, 10, -60, 0, 0, 0, 0, REL, REL),
                p(50, 45, 165, 10, -70, 10, -70, -100, 10, -100, 10, REL, REL),
                line(34, 46.5f, 72, 46.5f), line(68, 47, 68, 92));
            // Core
            case "Crunches": return new ExerciseMotion(false, 'h', 90, 0, p(45, 86, 90, -140, -15, -140, -15, -120, 60, -120, 60),
                p(45, 86, 120, -140, -15, -140, -15, -90, 90, -90, 90));
            case "Cable crunch": return side('f', p(25, 90, 165, 0, -90, 0, -90, 150, -30, 150, -30, 0, 0),
                p(25, 90, 100, 0, -90, 0, -90, 85, -95, 85, -95, 0, 0), cable(44, -12));
            case "Hanging leg raise": return hanging(p(50, 8, 180, 5, -5, 5, -5, 180, 180, 180, 180),
                p(50, 8, 180, 95, 90, 95, 90, 180, 180, 180, 180, REL, REL), new Gear(BAR_FIXED, 50, 8));
            case "Russian twist": return front(83, p(50, 81, 180, 160, 200, 160, 200, -45, -60, 45, 60, 90, 90, 0.85f, 0.5f, 0.85f),
                p(50, 81, 180, 160, 200, 160, 200, 45, 60, -45, -60, 90, 90, 0.85f, 0.5f, 0.85f), new Gear(WEIGHT_PLATE));
            default: return null;
        }
    }

    // ---- Geometry -----------------------------------------------------------------------------

    /** Lines and circles at time t (0 = first pose, 1 = second), back to front. */
    List<Shape> frame(float t) {
        float[] q = new float[16];
        for (int i = 0; i < 16; i++) q[i] = a[i] + (b[i] - a[i]) * t;
        Skeleton s = new Skeleton(q);
        List<Shape> out = new ArrayList<>();
        if (!Float.isNaN(floor) && rotate == 0) out.add(new Shape(FLOOR, -400, floor + 2.2f, 500, floor + 2.2f, 1.6f, false));
        for (Gear g : gear) if (g.kind == LINE) out.add(rot(new Shape(g.v[4] > 8 ? BENCH : GEAR, g.v[0], g.v[1], g.v[2], g.v[3], g.v[4], false)));
        for (Gear g : gear) if (g.kind == BAR_FIXED) out.add(rot(new Shape(GEAR, g.v[0] - 14, g.v[1], g.v[0] + 14, g.v[1], 3, false)));
        for (Gear g : gear) if (g.kind == CABLE_TO) {
            out.add(rot(new Shape(CABLE, s.handA[0], s.handA[1], g.v[0], g.v[1], 1, false)));
            if (front && g.v.length > 2) out.add(rot(new Shape(CABLE, s.handB[0], s.handB[1], g.v[2], g.v[3], 1, false)));
            out.add(rot(new Shape(GEAR, g.v[0], g.v[1], Float.NaN, 0, 2.6f, true)));
            if (front && g.v.length > 2) out.add(rot(new Shape(GEAR, g.v[2], g.v[3], Float.NaN, 0, 2.6f, true)));
        }
        for (Gear g : gear) if (g.kind == PAD) out.add(rot(new Shape(GEAR, g.v[0], g.v[1], s.ankleA[0], s.ankleA[1], 2.5f, false)));
        // Far side first and paler; in a front view both sides are equally near.
        int far = front ? NEAR : FAR;
        arm(out, far, s.shoulderB, s.elbowB, s.handB);
        leg(out, far, s.hipB, s.kneeB, s.ankleB, s.toeB);
        if (!front) for (Gear g : gear) if (g.kind == DUMBBELL) dumbbell(out, s.handB, FAR);
        torso(out, s, q[15]);
        leg(out, NEAR, s.hipA, s.kneeA, s.ankleA, s.toeA);
        for (Gear g : gear) if (g.kind == SLED) {
            float dx = s.toeA[0] - s.ankleA[0], dy = s.toeA[1] - s.ankleA[1], len = (float) Math.hypot(dx, dy);
            float ux = dx / len, uy = dy / len, cx = s.ankleA[0] + ux * 3 - uy * 3.5f, cy = s.ankleA[1] + uy * 3 + ux * 3.5f;
            out.add(rot(new Shape(GEAR, cx - ux * 12, cy - uy * 12, cx + ux * 12, cy + uy * 12, 4, false)));
        }
        arm(out, NEAR, s.shoulderA, s.elbowA, s.handA);
        for (Gear g : gear) {
            if (g.kind == BAR) out.add(rot(new Shape(PLATE, s.handA[0], s.handA[1], Float.NaN, 0, 7, true)));
            if (g.kind == DUMBBELL) { dumbbell(out, s.handA, NEAR); if (front) dumbbell(out, s.handB, NEAR); }
            if (g.kind == WEIGHT_PLATE) out.add(rot(new Shape(PLATE, (s.handA[0] + s.handB[0]) / 2, (s.handA[1] + s.handB[1]) / 2, Float.NaN, 0, 6, true)));
            if (g.kind == PAD) out.add(rot(new Shape(PLATE, s.ankleA[0], s.ankleA[1], Float.NaN, 0, 3.6f, true)));
        }
        // Glutes and shoulders are round patches on top, so a bar resting on them does not hide them.
        if (glutes) out.add(rot(new Shape(HOT, s.hip[0], s.hip[1], Float.NaN, 0, front ? 7 : 6.2f, true)));
        if (shoulders) {
            out.add(rot(new Shape(HOT, s.shoulderA[0], s.shoulderA[1], Float.NaN, 0, 4.3f, true)));
            if (front) out.add(rot(new Shape(HOT, s.shoulderB[0], s.shoulderB[1], Float.NaN, 0, 4.3f, true)));
        }
        return out;
    }

    private void dumbbell(List<Shape> out, float[] hand, int role) {
        out.add(rot(new Shape(role == NEAR ? PLATE : FAR, hand[0], hand[1], Float.NaN, 0, 3.8f, true)));
    }

    // ---- Silhouette ---------------------------------------------------------------------------
    // Body segments are filled shapes that narrow towards the hands and feet. In a side view the near
    // arm and leg get a thin outline in the background colour, so they stay visible over the body.

    private void segment(List<Shape> out, int role, float[] p1, float[] p2, float w1, float w2) {
        out.add(rot(new Shape(role, p1[0], p1[1], p2[0], p2[1], w1, w2, true)));
    }

    private void outlined(List<Shape> out, int role, float[][] points, float[] widths, boolean... hot) {
        if (role == NEAR && !front)
            for (int i = 0; i + 1 < points.length; i++) segment(out, OUTLINE, points[i], points[i + 1], widths[i] + 2.2f, widths[i + 1] + 2.2f);
        for (int i = 0; i + 1 < points.length; i++) segment(out, i < hot.length ? hot(role, hot[i]) : role, points[i], points[i + 1], widths[i], widths[i + 1]);
    }

    private static int hot(int role, boolean worked) { return !worked ? role : role == FAR ? HOT_FAR : HOT; }

    private void arm(List<Shape> out, int role, float[] shoulder, float[] elbow, float[] hand) {
        float[] hand2 = toward(elbow, hand, 2.2f);
        outlined(out, role, new float[][]{shoulder, elbow, hand, hand2}, front ? new float[]{5.6f, 4.4f, 3.4f, 4.2f} : new float[]{6.4f, 4.8f, 3.6f, 4.4f}, upperArms);
    }

    private void leg(List<Shape> out, int role, float[] hip, float[] knee, float[] ankle, float[] toe) {
        outlined(out, role, new float[][]{hip, knee, ankle, toe}, front ? new float[]{8.5f, 6, 4.2f, 3.4f} : new float[]{10.5f, 7, 4.6f, 3.4f}, thighs, calves);
    }

    private void torso(List<Shape> out, Skeleton s, float scale) {
        float[] chest = toward(s.hip, s.neck, -4 * scale);
        if (front) {
            float[] waist = toward(s.hip, s.neck, -15 * scale);
            segment(out, hot(NEAR, abs), s.hip, waist, 15, 12.5f);
            segment(out, hot(NEAR, trunk), waist, chest, 12.5f, 17);
        } else {
            float[] waist = toward(s.hip, s.neck, -16 * scale);
            segment(out, hot(NEAR, abs), s.hip, waist, 12, 11);
            segment(out, hot(NEAR, trunk), waist, chest, 11, 12.5f);
        }
        segment(out, NEAR, s.neck, s.head, 4.6f, 4.6f);
        out.add(rot(new Shape(NEAR, s.head[0], s.head[1], Float.NaN, 0, HEAD, true)));
    }

    /** The point at distance d past `to` along the line from `from` (negative: back towards `from`). */
    private static float[] toward(float[] from, float[] to, float d) {
        float dx = to[0] - from[0], dy = to[1] - from[1], len = (float) Math.hypot(dx, dy);
        if (len < 0.01f) return to.clone();
        return new float[]{to[0] + dx / len * d, to[1] + dy / len * d};
    }

    private Shape rot(Shape s) {
        if (rotate == 0) return s;
        double r = Math.toRadians(rotate), c = Math.cos(r), n = Math.sin(r);
        float x1 = (float) (50 + (s.x1 - 50) * c - (s.y1 - 50) * n), y1 = (float) (50 + (s.x1 - 50) * n + (s.y1 - 50) * c);
        if (s.circle()) return new Shape(s.role, x1, y1, Float.NaN, 0, s.size, s.fill);
        float x2 = (float) (50 + (s.x2 - 50) * c - (s.y2 - 50) * n), y2 = (float) (50 + (s.x2 - 50) * n + (s.y2 - 50) * c);
        return new Shape(s.role, x1, y1, x2, y2, s.size, s.size2, s.fill);
    }

    /** {left, top, right, bottom} covering the whole movement, used to fit the view. */
    float[] bounds() {
        if (bounds != null) return bounds;
        float l = Float.MAX_VALUE, t = Float.MAX_VALUE, r = -Float.MAX_VALUE, btm = -Float.MAX_VALUE;
        for (int i = 0; i <= 10; i++) for (Shape s : frame(i / 10f)) {
            if (s.role == FLOOR) { btm = Math.max(btm, s.y1 + 1); continue; }
            float pad = s.circle() ? s.size : Math.max(s.size, s.size2) / 2;
            float[] xs = s.circle() ? new float[]{s.x1} : new float[]{s.x1, s.x2}, ys = s.circle() ? new float[]{s.y1} : new float[]{s.y1, s.y2};
            for (float x : xs) { l = Math.min(l, x - pad); r = Math.max(r, x + pad); }
            for (float y : ys) { t = Math.min(t, y - pad); btm = Math.max(btm, y + pad); }
        }
        return bounds = new float[]{l, t, r, btm};
    }

    private final class Skeleton {
        final float[] hip = new float[2], neck = new float[2], head = new float[2], shoulderA, shoulderB, hipA, hipB,
            elbowA, elbowB, handA, handB, kneeA, kneeB, ankleA, ankleB, toeA, toeB;

        Skeleton(float[] q) {
            float arm = q[13], leg = q[14], body = q[15];
            float[] torso = dir(q[2], false, TORSO * body);
            float[] shoulderOffA = front ? new float[]{-7, 2} : new float[]{0, 0}, shoulderOffB = front ? new float[]{7, 2} : new float[]{0, 0};
            float[] hipOffA = front ? new float[]{-5, 0} : new float[]{0, 0}, hipOffB = front ? new float[]{5, 0} : new float[]{0, 0};
            float[] thighA = dir(q[3], front, THIGH * leg), shinA = dir(q[4], front, SHIN * leg);
            float[] upperA = dir(q[7], front, UPPER * arm), foreA = dir(q[8], front, FORE * arm);
            if (root == 'f') {
                ankleA = new float[]{q[0], q[1]};
                kneeA = sub(ankleA, shinA); hipA = sub(kneeA, thighA);
                set(hip, sub(hipA, hipOffA)); set(neck, add(hip, torso));
                shoulderA = add(neck, shoulderOffA);
                elbowA = add(shoulderA, upperA); handA = add(elbowA, foreA);
            } else if (root == 'w') {
                handA = new float[]{q[0], q[1]};
                elbowA = sub(handA, foreA); shoulderA = sub(elbowA, upperA);
                set(neck, sub(shoulderA, shoulderOffA)); set(hip, sub(neck, torso));
                hipA = add(hip, hipOffA);
                kneeA = add(hipA, thighA); ankleA = add(kneeA, shinA);
            } else {
                set(hip, new float[]{q[0], q[1]}); set(neck, add(hip, torso));
                hipA = add(hip, hipOffA); shoulderA = add(neck, shoulderOffA);
                kneeA = add(hipA, thighA); ankleA = add(kneeA, shinA);
                elbowA = add(shoulderA, upperA); handA = add(elbowA, foreA);
            }
            hipB = add(hip, hipOffB); shoulderB = add(neck, shoulderOffB);
            kneeB = add(hipB, dir(q[5], false, THIGH * leg)); ankleB = add(kneeB, dir(q[6], false, SHIN * leg));
            elbowB = add(shoulderB, dir(q[9], false, UPPER * arm)); handB = add(elbowB, dir(q[10], false, FORE * arm));
            set(head, add(neck, dir(q[2], false, NECK * (front ? body : 1))));
            if (front) {
                toeA = new float[]{ankleA[0] - 4, ankleA[1] + 1};
                toeB = new float[]{ankleB[0] + 4, ankleB[1] + 1};
            } else {
                toeA = add(ankleA, dir(q[11] == REL ? q[4] + 90 : q[11], false, FOOT));
                toeB = add(ankleB, dir(q[12] == REL ? q[6] + 90 : q[12], false, FOOT));
            }
        }
    }

    private static float[] dir(float degrees, boolean mirror, float length) {
        double r = Math.toRadians(degrees);
        return new float[]{(float) (Math.sin(r) * length * (mirror ? -1 : 1)), (float) (Math.cos(r) * length)};
    }
    private static float[] add(float[] p, float[] v) { return new float[]{p[0] + v[0], p[1] + v[1]}; }
    private static float[] sub(float[] p, float[] v) { return new float[]{p[0] - v[0], p[1] - v[1]}; }
    private static void set(float[] p, float[] v) { p[0] = v[0]; p[1] = v[1]; }
}
