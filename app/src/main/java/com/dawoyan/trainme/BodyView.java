package com.dawoyan.trainme;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;
import java.util.function.Consumer;

/** Front and back of a human body; touching a muscle selects its group. */
class BodyView extends View {
    private static final float GAP = 8;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Consumer<String> onPick;
    private String pressed;
    private String highlights = null;
    private String exact = null;
    private float scale = 1, left, top;

    BodyView(Context context, Consumer<String> onPick) {
        super(context);
        this.onPick = onPick;
    }

    void highlight(String groups) { highlights = "," + groups + ","; exact=null; invalidate(); }
    void highlightMuscles(String names) { exact = "," + names.replace(", ", ",") + ","; highlights=""; invalidate(); }
    private static String detail(BodyShapes.Muscle[] side,int index) {
        String[] front={"Shoulders","Chest","Biceps","Biceps","Abdominals","Abdominals","Quadriceps","Calves"};
        String[] back={"Back","Back","Shoulders","Triceps","Triceps","Glutes","Hamstrings","Calves"};
        return side==BodyShapes.FRONT?front[index]:back[index];
    }
    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        float density = getResources().getDisplayMetrics().density;
        setMeasuredDimension(w, resolveSize((int) Math.min(w * BodyShapes.HEIGHT / (BodyShapes.WIDTH * 2 + GAP), 420 * density), heightSpec));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float total = BodyShapes.WIDTH * 2 + GAP;
        scale = Math.min(getWidth() / total, getHeight() / BodyShapes.HEIGHT);
        left = (getWidth() - total * scale) / 2;
        top = (getHeight() - BodyShapes.HEIGHT * scale) / 2;
        figure(canvas, BodyShapes.FRONT, left);
        figure(canvas, BodyShapes.BACK, left + (BodyShapes.WIDTH + GAP) * scale);
    }

    private void figure(Canvas canvas, BodyShapes.Muscle[] muscles, float x) {
        canvas.save();
        canvas.translate(x, top);
        canvas.scale(scale, scale);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xffd4d0c5);
        canvas.drawOval(41, 1, 59, 25, paint);
        canvas.drawPath(smooth(BodyShapes.outline()), paint);
        for (int i=0;i<muscles.length;i++) {
            BodyShapes.Muscle m=muscles[i];
            for (float[] points : new float[][]{m.points, BodyShapes.mirror(m.points)}) {
                Path path = smooth(points);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(highlights != null ? ((exact != null ? exact.contains(","+detail(muscles,i)+",") : highlights.contains("," + m.group + ",")) ? 0xffd19d00 : 0xffe9e5db) : (m.group.equals(pressed) ? 0xffd19d00 : 0xff202020));
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(.8f);
                paint.setColor(0xfffffdf6);
                canvas.drawPath(path, paint);
            }
        }
        canvas.restore();
    }

    private static Path smooth(float[] p) {
        Path path = new Path();
        int n = p.length / 2;
        path.moveTo((p[0] + p[2]) / 2, (p[1] + p[3]) / 2);
        for (int i = 1; i <= n; i++) {
            int a = i % n, b = (i + 1) % n;
            path.quadTo(p[2 * a], p[2 * a + 1], (p[2 * a] + p[2 * b]) / 2, (p[2 * a + 1] + p[2 * b + 1]) / 2);
        }
        path.close();
        return path;
    }

    private String groupAt(MotionEvent e) {
        float x = (e.getX() - left) / scale, y = (e.getY() - top) / scale;
        float second = BodyShapes.WIDTH + GAP;
        return x < second - GAP / 2 ? BodyShapes.hit(BodyShapes.FRONT, x, y) : BodyShapes.hit(BodyShapes.BACK, x - second, y);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            pressed = groupAt(e);
            invalidate();
            return pressed != null;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            String picked = pressed;
            pressed = null;
            invalidate();
            if (action == MotionEvent.ACTION_UP && picked != null && picked.equals(groupAt(e))) {
                performClick();
                onPick.accept(picked);
            }
        }
        return true;
    }
    @Override public boolean performClick() { return super.performClick(); }
}
