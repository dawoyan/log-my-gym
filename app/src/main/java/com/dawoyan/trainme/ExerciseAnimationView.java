package com.dawoyan.trainme;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

/** Loops an {@link ExerciseMotion} silhouette back and forth, worked muscles in orange. Tapping pauses it. */
class ExerciseAnimationView extends View {
    private final ExerciseMotion motion;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final ValueAnimator animator = ValueAnimator.ofFloat(0, 1);
    private float t;

    ExerciseAnimationView(Context context, ExerciseMotion motion) {
        super(context);
        this.motion = motion;
        paint.setStrokeCap(Paint.Cap.ROUND);
        animator.setDuration(1400);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
        setOnClickListener(v -> {
            if (animator.isPaused()) animator.resume(); else animator.pause();
        });
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); animator.start(); }
    @Override protected void onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow(); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float[] b = motion.bounds();
        float pad = 14 * getResources().getDisplayMetrics().density;
        float s = Math.min((getWidth() - 2 * pad) / (b[2] - b[0]), (getHeight() - 2 * pad) / (b[3] - b[1]));
        canvas.save();
        canvas.translate(getWidth() / 2f - (b[0] + b[2]) / 2 * s, getHeight() / 2f - (b[1] + b[3]) / 2 * s);
        canvas.scale(s, s);
        for (ExerciseMotion.Shape shape : motion.frame(t)) {
            paint.setColor(color(shape.role));
            if (shape.tapered()) {
                float[] q = shape.band();
                paint.setStyle(Paint.Style.FILL);
                path.rewind();
                path.moveTo(q[0], q[1]); path.lineTo(q[2], q[3]); path.lineTo(q[4], q[5]); path.lineTo(q[6], q[7]); path.close();
                canvas.drawPath(path, paint);
                canvas.drawCircle(shape.x1, shape.y1, shape.size / 2, paint);
                canvas.drawCircle(shape.x2, shape.y2, shape.size2 / 2, paint);
            } else if (shape.circle()) {
                paint.setStyle(shape.fill ? Paint.Style.FILL : Paint.Style.STROKE);
                canvas.drawCircle(shape.x1, shape.y1, shape.size, paint);
            } else {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(shape.size);
                canvas.drawLine(shape.x1, shape.y1, shape.x2, shape.y2, paint);
            }
        }
        canvas.restore();
    }

    private static int color(int role) {
        switch (role) {
            case ExerciseMotion.FLOOR: return Charts.PALE;
            case ExerciseMotion.GEAR: return 0xff8a948f;
            case ExerciseMotion.PLATE: return 0xff4d5753;
            case ExerciseMotion.FAR: return 0xffa9a9a9;
            case ExerciseMotion.OUTLINE: return 0xffffffff;
            case ExerciseMotion.HOT: return 0xffc59400;
            case ExerciseMotion.HOT_FAR: return 0xffedce68;
            case ExerciseMotion.CABLE: return 0xff6d7773;
            case ExerciseMotion.BENCH: return 0xffe5e0d3;
            default: return 0xff1b1b1b;
        }
    }
}
