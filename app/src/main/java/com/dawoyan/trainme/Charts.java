package com.dawoyan.trainme;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Chart drawing shared by the screens and the PNG export. s is pixels per dp. */
final class Charts {
    private Charts() {}
    static final int GREEN = 0xff176d54, ORANGE = 0xffd9541e, INK = 0xff172c27, MUTED = 0xff536860, GRID = 0xffdde6e1, PALE = 0xffa9cdbf;

    private static Paint text(float size, int color, Paint.Align align) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(size); p.setColor(color); p.setTextAlign(align);
        return p;
    }
    static String shortDate(Date d, boolean ru) {
        return d == null ? "" : new SimpleDateFormat("d MMM", ru ? new Locale("ru") : Locale.ENGLISH).format(d);
    }

    /** Working and maximum weight of one exercise over time. */
    static void progress(Canvas c, int w, int h, float s, String title, List<TrainingStats.Day> days, String unit, boolean ru) {
        c.drawColor(Color.WHITE);
        float pad = 14 * s, y = 24 * s;
        if (!title.isEmpty()) {
            Paint head = text(17 * s, INK, Paint.Align.LEFT);
            head.setFakeBoldText(true);
            c.drawText(title, pad, y, head);
            y += 24 * s;
        }
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), label = text(12 * s, MUTED, Paint.Align.LEFT);
        if (days.isEmpty()) { c.drawText(ru ? "Нет данных" : "No data", pad, y, label); return; }
        String working = ru ? "Рабочий вес" : "Working weight", max = ru ? "Максимум" : "Maximum";
        fill.setColor(GREEN); c.drawCircle(pad + 4 * s, y - 4 * s, 4 * s, fill);
        c.drawText(working, pad + 13 * s, y, label);
        float x = pad + 13 * s + label.measureText(working) + 18 * s;
        fill.setColor(ORANGE); c.drawCircle(x + 4 * s, y - 4 * s, 4 * s, fill);
        c.drawText(max, x + 13 * s, y, label);

        double low = Double.MAX_VALUE, high = 0;
        for (TrainingStats.Day d : days) { low = Math.min(low, d.working); high = Math.max(high, d.top); }
        double step = niceStep(Math.max(high - low, 5) / 3);
        low = Math.floor(low / step) * step;
        high = Math.ceil(high / step) * step;
        if (high <= low) high = low + step;

        float l = 46 * s, r = w - 18 * s, t = y + 18 * s, b = h - 30 * s;
        Paint axis = text(12 * s, MUTED, Paint.Align.RIGHT), line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(GRID); line.setStrokeWidth(s);
        for (double v = low; v <= high + step / 100; v += step) {
            float gy = (float) (b - (b - t) * (v - low) / (high - low));
            c.drawLine(l, gy, r, gy, line);
            c.drawText(TrainingStats.format(v), l - 8 * s, gy + 4 * s, axis);
        }
        Date first = TrainingStats.parse(days.get(0).date), last = TrainingStats.parse(days.get(days.size() - 1).date);
        for (int series = 0; series < 2; series++) {
            int color = series == 0 ? ORANGE : GREEN;
            line.setColor(color); line.setStrokeWidth(2 * s); fill.setColor(color);
            float px = 0, py = 0;
            for (int i = 0; i < days.size(); i++) {
                TrainingStats.Day d = days.get(i);
                Date at = TrainingStats.parse(d.date);
                double f = first == null || last == null || at == null || !last.after(first) ? .5
                    : (at.getTime() - first.getTime()) / (double) (last.getTime() - first.getTime());
                float cx = (float) (l + 6 * s + (r - l - 12 * s) * f);
                float cy = (float) (b - (b - t) * ((series == 0 ? d.top : d.working) - low) / (high - low));
                if (i > 0) c.drawLine(px, py, cx, cy, line);
                c.drawCircle(cx, cy, 3.5f * s, fill);
                px = cx; py = cy;
            }
        }
        axis.setTextAlign(Paint.Align.LEFT);
        c.drawText(days.size() == 1 ? unit : shortDate(first, ru) + "  ·  " + unit, l, h - 9 * s, axis);
        axis.setTextAlign(Paint.Align.RIGHT);
        c.drawText(shortDate(last, ru), r, h - 9 * s, axis);
    }

    private static double niceStep(double raw) {
        double power = Math.pow(10, Math.floor(Math.log10(raw))), n = raw / power;
        return (n <= 1 ? 1 : n <= 2 ? 2 : n <= 5 ? 5 : 10) * power;
    }

    /** Weekly bars; the highest week and the current one carry their value. */
    static void weeks(Canvas c, int w, int h, float s, double[] values, long now, boolean ru) {
        double max = 1;
        int peak = 0;
        for (int i = 0; i < values.length; i++) if (values[i] > max) { max = values[i]; peak = i; }
        float l = 14 * s, r = w - 14 * s, t = 30 * s, b = h - 28 * s, slot = (r - l) / values.length;
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), value = text(12 * s, INK, Paint.Align.CENTER), axis = text(12 * s, MUTED, Paint.Align.LEFT);
        int current = values.length - 1;
        for (int i = 0; i < values.length; i++) {
            float x = l + slot * i, y = (float) (b - (b - t) * values[i] / max);
            if (values[i] > 0) {
                fill.setColor(i == current ? GREEN : PALE);
                c.drawRoundRect(x + 2 * s, Math.min(y, b - 2 * s), x + slot - 2 * s, b, 3 * s, 3 * s, fill);
            }
            if (values[i] > 0 && (i == peak || i == current && current - peak > 1))
                c.drawText(compact(values[i]), Math.min(x + slot / 2, r - value.measureText(compact(values[i])) / 2), y - 6 * s, value);
        }
        fill.setColor(GRID); c.drawRect(l, b, r, b + s, fill);
        java.util.Calendar start = TrainingStats.midnight(TrainingStats.monday(now));
        start.add(java.util.Calendar.DAY_OF_MONTH, -7 * current);
        c.drawText(shortDate(start.getTime(), ru), l, h - 9 * s, axis);
        axis.setTextAlign(Paint.Align.RIGHT);
        c.drawText(ru ? "эта неделя" : "this week", r, h - 9 * s, axis);
    }
    static String compact(double v) {
        return v >= 10000 ? Math.round(v / 1000) + "k" : v >= 1000 ? TrainingStats.format(v / 1000) + "k" : String.valueOf(Math.round(v));
    }

    /** One horizontal bar per muscle group. */
    static void groups(Canvas c, int w, int h, float s, int[] sets, boolean ru) {
        int max = 1;
        for (int n : sets) max = Math.max(max, n);
        Paint name = text(14 * s, INK, Paint.Align.LEFT), value = text(13 * s, MUTED, Paint.Align.LEFT), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        float row = h / (float) sets.length, l = 100 * s, r = w - 48 * s;
        for (int i = 0; i < sets.length; i++) {
            float mid = row * i + row / 2, end = l + (r - l) * sets[i] / max;
            c.drawText(ExerciseCatalog.GROUPS[i].title(ru), 14 * s, mid + 5 * s, name);
            fill.setColor(GREEN);
            if (sets[i] > 0) c.drawRoundRect(l, mid - 7 * s, end, mid + 7 * s, 3 * s, 3 * s, fill);
            c.drawText(String.valueOf(sets[i]), end + 8 * s, mid + 5 * s, value);
        }
    }
}
